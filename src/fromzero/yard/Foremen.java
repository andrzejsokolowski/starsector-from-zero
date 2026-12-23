package fromzero.yard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.apache.log4j.Logger;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CommDirectoryAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.PersonImportance;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.characters.FullName;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.impl.campaign.ids.Voices;
import com.fs.starfarer.api.util.Misc;

import fromzero.State;

/**
 * Frame-wright foremen (0.6.0, FZ-54; the author: "unique foremen like Landlordsector's headhunters ... each with a
 * custom portrait, pre-placed on set colonies, with their own bonus"). The same pattern as Landlordsector's headhunters:
 * one person each from data/config/from_zero/foremen.json, waiting in the comm directory of their own market until the
 * player hires them there. A hired foreman builds one frame at a time at any colony of the player's with Heavy
 * Industry, with their bonus ({@link Yards}).
 */
public final class Foremen {

    public static final String PATH = "data/config/from_zero/foremen.json";
    public static final String FLAG = "$fz_foremanId";
    public static final String IS_FOREMAN = "$fz_isForeman";
    public static final String POST = "fz_foreman";
    /** settings.json graphics category with each foreman's painted portrait, keyed by their id. */
    public static final String PORTRAITS = "fz_foreman_portraits";
    /** saves/common: the foremen who carry into later games with New Game Plus - Renewed. */
    public static final String CARRY_FILE = "from_zero/foremen_carry.json";
    public static final String NGP_ID = "ngp_renewed";
    private static final Logger LOG = Global.getLogger(Foremen.class);

    /** One foreman as foremen.json describes them. */
    public static final class Def {
        public String id;
        public String first;
        public String last;
        /** How they are called, such as "Old Ione"; empty for first and last name. */
        public String title;
        public String gender;
        public final List<String> markets = new ArrayList<>();
        public final List<String> names = new ArrayList<>();
        public float hire;
        public String perk;
        public String pitch;
        // The bonus
        public final Map<String, Integer> grades = new HashMap<>();
        public float days = 1f;
        /** 0: the days multiplier counts for every tier. */
        public int daysMaxTier;
        public float credits = 1f;
        public float metals = 1f;
        public boolean noRareMetals;
        public int badTraits;
        public boolean coinTrait;
        public String module;
        public boolean ngpCarry;
        /** 0.27.0 (FZ-113): what they do while they run a Module Fab. */
        public Fab fab = new Fab();

        public String name() {
            if (title != null && !title.isEmpty()) return title;
            return (first + " " + (last == null ? "" : last)).trim();
        }

        /** The order days multiplier for a model of this tier. */
        public float daysMult(int tier) {
            return daysMaxTier > 0 && tier > daysMaxTier ? 1f : days;
        }
    }

    /**
     * 0.27.0 (FZ-113, the author: "the foremen idea is very cool"): a foreman without a frame order runs a Module Fab; this
     * is their bonus to the modules it builds.
     */
    public static final class Fab {
        public String perk = "";
        /** Build time times this, for modules up to {@code maxRank} in size. */
        public float days = 1f;
        public int maxRank = 9;
        /** Shares of what was paid, given back when a module is done. */
        public float credits;
        public float metals;
        public boolean rareMetals;
        /** The share more or less a module weighs, and does (by module family). */
        public float weight;
        public final Map<String, Float> amounts = new HashMap<>();
        /** This share better, or {@code coinBad} worse, even odds. */
        public float coin;
        public float coinBad;
        /** With every so many modules, a free {@code module}. */
        public int every;
        public String module;

        /** How many times faster a module of this type is built. */
        public float speed(fromzero.flotilla.Modules.Type t) {
            return t == null || fromzero.flotilla.Modules.sizeRank(t.size) > maxRank ? 1f : 1f / days;
        }

        /** Sets what a module built by them weighs and does; {@code luck} is 0 to 1. */
        public void shape(fromzero.flotilla.Module m, float luck) {
            fromzero.flotilla.Modules.Type t = m.type();
            if (t == null) return;
            m.weightShare = weight;
            Float a = amounts.get(t.family);
            m.amountShare = a == null ? 0f : a;
            fromzero.flotilla.Modules.Family f = fromzero.flotilla.Modules.get().family(t.family);
            // Quarters hold whole crews: 30% less would cost a small one half of its room.
            if (coin > 0f && (f == null || !fromzero.flotilla.Modules.HOUSING.equals(f.effect))) {
                m.amountShare += luck < 0.5f ? coin : -coinBad;
            }
        }
    }

    /** One foreman in this save. In the save: keep field names. */
    public static class Foreman {
        public String id;
        public PersonAPI person;
        public String marketId;
        public boolean hired;
        /** 0.27.0 (FZ-113): the Module Fab they run (a module id), or null; and how many modules they built. */
        public String fab;
        public int made;

        public Def def() {
            return Foremen.def(id);
        }
    }

    private static final Map<String, Def> DEFS = new LinkedHashMap<>();

    private Foremen() {
    }

    // ---- foremen.json ----

    public static void parse(JSONObject o) throws JSONException {
        Map<String, Def> out = new LinkedHashMap<>();
        JSONArray list = o.getJSONArray("foremen");
        for (int i = 0; i < list.length(); i++) {
            JSONObject f = list.getJSONObject(i);
            String where = "foremen[" + i + "]";
            Def d = new Def();
            d.id = f.getString("id");
            d.first = f.getString("first");
            d.last = f.optString("last", "");
            d.title = f.has("title") && !f.isNull("title") ? f.getString("title") : "";
            d.gender = f.optString("gender", "any");
            JSONArray m = f.getJSONArray("markets");
            for (int k = 0; k < m.length(); k++) d.markets.add(m.getString(k));
            JSONArray n = f.optJSONArray("names");
            if (n != null) for (int k = 0; k < n.length(); k++) d.names.add(n.getString(k));
            d.hire = (float) f.getDouble("hire");
            d.perk = f.getString("perk");
            d.pitch = f.getString("pitch");
            JSONObject b = f.getJSONObject("bonus");
            JSONObject g = b.optJSONObject("grades");
            if (g != null) {
                for (java.util.Iterator<?> it = g.keys(); it.hasNext(); ) {
                    String p = (String) it.next();
                    d.grades.put(p, g.getInt(p));
                }
            }
            d.days = (float) b.optDouble("days", 1.0);
            d.daysMaxTier = b.optInt("daysMaxTier", 0);
            d.credits = (float) b.optDouble("credits", 1.0);
            d.metals = (float) b.optDouble("metals", 1.0);
            d.noRareMetals = b.optBoolean("noRareMetals", false);
            d.badTraits = b.optInt("badTraits", 0);
            d.coinTrait = b.optBoolean("coinTrait", false);
            d.module = b.has("module") && !b.isNull("module") ? b.getString("module") : null;
            d.ngpCarry = b.optBoolean("ngpCarry", false);
            JSONObject fo = f.getJSONObject("fab");
            d.fab.perk = fo.getString("perk");
            d.fab.days = (float) fo.optDouble("days", 1.0);
            if (fo.has("maxSize")) d.fab.maxRank = fromzero.flotilla.Modules.sizeRank(fo.getString("maxSize"));
            d.fab.credits = (float) fo.optDouble("credits", 0.0);
            d.fab.metals = (float) fo.optDouble("metals", 0.0);
            d.fab.rareMetals = fo.optBoolean("rareMetals", false);
            d.fab.weight = (float) fo.optDouble("weight", 0.0);
            JSONObject am = fo.optJSONObject("amounts");
            if (am != null) {
                for (java.util.Iterator<?> it = am.keys(); it.hasNext(); ) {
                    String p = (String) it.next();
                    d.fab.amounts.put(p, (float) am.getDouble(p));
                }
            }
            d.fab.coin = (float) fo.optDouble("coin", 0.0);
            d.fab.coinBad = (float) fo.optDouble("coinBad", d.fab.coin);
            d.fab.every = fo.optInt("every", 0);
            d.fab.module = fo.has("module") ? fo.getString("module") : null;
            if (d.fab.days <= 0f || d.fab.maxRank < 0) throw new JSONException(where + ": fab: bad days or maxSize");
            if (d.days <= 0f || d.credits < 0f || d.metals < 0f) throw new JSONException(where + ": multipliers must be above 0");
            if (out.put(d.id, d) != null) throw new JSONException(where + ": foreman id " + d.id + " twice");
        }
        DEFS.clear();
        DEFS.putAll(out);
    }

    public static Def def(String id) {
        return id == null ? null : DEFS.get(id);
    }

    public static List<Def> all() {
        return Collections.unmodifiableList(new ArrayList<>(DEFS.values()));
    }

    // ---- Placing them ----

    private static Map<String, Foreman> states() {
        return State.get().foremanStates();
    }

    public static Foreman get(String id) {
        return id == null ? null : states().get(id);
    }

    public static boolean isHired(String id) {
        Foreman f = get(id);
        return f != null && f.hired;
    }

    /** Every foreman with a card: the hired ones, then those whose market is in this game. */
    public static List<Def> shown() {
        List<Def> out = new ArrayList<>();
        for (Def d : DEFS.values()) if (isHired(d.id) || homeMarket(d) != null) out.add(d);
        out.sort((a, b) -> Boolean.compare(!isHired(a.id), !isHired(b.id)));
        return out;
    }

    public static List<Def> hired() {
        List<Def> out = new ArrayList<>();
        for (Def d : DEFS.values()) if (isHired(d.id)) out.add(d);
        return out;
    }

    /**
     * On load and every day: every foreman not hired waits in the comm directory of their own market; one whose market is
     * not in this game (another mod's station without that mod) does not appear.
     */
    public static void place(Random random) {
        Map<String, Foreman> states = states();
        for (Def d : DEFS.values()) {
            Foreman s = states.get(d.id);
            if (s != null && s.person != null) portrait(d, s.person);
            if (s != null && s.hired) continue;
            MarketAPI m = homeMarket(d);
            if (s != null && m != null && m.getId().equals(s.marketId) && s.person != null) continue;
            if (s != null) {
                leave(s);
                states.remove(d.id);
            }
            if (m == null) continue;
            Foreman n = arrive(d, m, random);
            if (n != null) states.put(d.id, n);
        }
    }

    /** 0.21.0 (FZ-96): foremen not hired leave the comm directories while frames and logistics are off, as merchants do. */
    public static void setHidden(boolean hidden) {
        for (Foreman s : states().values()) {
            if (s.hired || s.marketId == null) continue;
            fromzero.shop.Merchants.hide(s.person, Global.getSector().getEconomy().getMarket(s.marketId), hidden);
        }
    }

    /** The painted portrait's path, or null. */
    public static String portraitPath(Def d) {
        try {
            String path = Global.getSettings().getSpriteName(PORTRAITS, d.id);
            return path == null || path.isEmpty() ? null : path;
        } catch (Throwable ignored) {
            return null;
        }
    }

    static void portrait(Def d, PersonAPI p) {
        String path = portraitPath(d);
        if (path != null) p.setPortraitSprite(path);
    }

    /** Their market: by id first, then by name. Null when it is not in this game. */
    public static MarketAPI homeMarket(Def d) {
        for (String id : d.markets) {
            MarketAPI m = Global.getSector().getEconomy().getMarket(id);
            if (usable(m)) return m;
        }
        for (MarketAPI m : Global.getSector().getEconomy().getMarketsCopy()) {
            if (!usable(m) || m.getName() == null) continue;
            for (String name : d.names) if (name.equalsIgnoreCase(m.getName())) return m;
        }
        return null;
    }

    private static boolean usable(MarketAPI m) {
        return m != null && m.isInEconomy() && !m.isPlanetConditionMarketOnly();
    }

    private static Foreman arrive(Def d, MarketAPI m, Random random) {
        try {
            FactionAPI faction = m.getFaction();
            if (faction == null) return null;
            FullName.Gender g = "male".equals(d.gender) ? FullName.Gender.MALE
                    : "female".equals(d.gender) ? FullName.Gender.FEMALE : FullName.Gender.ANY;
            PersonAPI p = g == FullName.Gender.ANY ? faction.createRandomPerson(random)
                    : faction.createRandomPerson(g, random);
            if (p == null) return null;
            p.setName(new FullName(d.title != null && !d.title.isEmpty() ? d.title : d.first, d.title != null
                    && !d.title.isEmpty() ? "" : d.last, p.getGender()));
            portrait(d, p);
            p.setRankId(POST);
            p.setPostId(POST);
            p.setVoice(Voices.BUSINESS);
            p.setImportance(PersonImportance.HIGH);
            p.getMemoryWithoutUpdate().set(FLAG, d.id);
            p.getMemoryWithoutUpdate().set(IS_FOREMAN, true);
            p.getMemoryWithoutUpdate().set("$fz_foremanPitch", d.pitch);
            p.setMarket(m);
            m.addPerson(p);
            CommDirectoryAPI dir = m.getCommDirectory();
            if (dir != null) dir.addPerson(p);
            Foreman s = new Foreman();
            s.id = d.id;
            s.person = p;
            s.marketId = m.getId();
            return s;
        } catch (Throwable t) {
            LOG.warn("From Zero: foreman " + d.id + " could not be placed on " + m.getId(), t);
            return null;
        }
    }

    private static void leave(Foreman s) {
        MarketAPI m = s.marketId == null ? null : Global.getSector().getEconomy().getMarket(s.marketId);
        if (m == null || s.person == null) return;
        try {
            CommDirectoryAPI dir = m.getCommDirectory();
            if (dir != null) dir.removePerson(s.person);
            m.removePerson(s.person);
        } catch (Throwable t) {
            LOG.warn("From Zero: foreman " + s.id + " could not be removed", t);
        }
    }

    // ---- Hiring ----

    /** Null when hired, or the reason not. */
    public static String hire(String id) {
        Def d = def(id);
        Foreman s = get(id);
        if (d == null || s == null) return "There's nobody to hire here.";
        if (s.hired) return d.name() + " already works for you.";
        float credits = Global.getSector().getPlayerFleet().getCargo().getCredits().get();
        if (credits < d.hire) return "You don't have enough credits.";
        Global.getSector().getPlayerFleet().getCargo().getCredits().subtract(d.hire);
        s.hired = true;
        leave(s);
        if (d.ngpCarry) rememberCarry(d.id);
        return null;
    }

    /** For the console command: hired at once, free, wherever they are. */
    public static boolean hireFree(String id) {
        Def d = def(id);
        if (d == null) return false;
        Foreman s = get(id);
        if (s == null) {
            s = new Foreman();
            s.id = id;
            states().put(id, s);
        }
        if (s.hired) return false;
        s.hired = true;
        leave(s);
        if (d.ngpCarry) rememberCarry(d.id);
        return true;
    }

    /** The order a hired foreman works on now, or null when they are free. */
    public static Job workingOn(String id) {
        for (Job j : Yards.working()) if (id.equals(j.foreman)) return j;
        return null;
    }

    public static int queued(String id) {
        int n = 0;
        for (Job j : State.get().jobs()) if (id.equals(j.foreman)) n++;
        return n;
    }

    // ---- 0.27.0 (FZ-113): running a Module Fab ----

    /** For the runtime check: Module Fab id to foreman id. */
    public static Map<String, String> testRuns;

    /** The foreman running this Module Fab now, or null. One with a frame order builds frames instead. */
    public static Def runner(fromzero.flotilla.Module fab) {
        if (fab == null || fab.type() == null || !fab.type().isFabricator()) return null;
        if (testRuns != null) return def(testRuns.get(fab.id));
        Foreman s = Global.getSector() == null ? null : chosenFor(fab.id);
        return s == null || queued(s.id) > 0 ? null : s.def();
    }

    /** The hired foreman picked for this Module Fab, busy with a frame or not; or null. */
    private static Foreman chosenFor(String fab) {
        for (Foreman s : states().values()) if (s.hired && fab.equals(s.fab)) return s;
        return null;
    }

    /** The Module Fab picked for this foreman, or null when none is or it is on no frame. */
    public static fromzero.flotilla.Module fabOf(String id) {
        Foreman s = get(id);
        if (s == null || s.fab == null) return null;
        for (fromzero.flotilla.Module fab : fromzero.flotilla.Workshop.fabricators()) if (s.fab.equals(fab.id)) return fab;
        return null;
    }

    /** The Module Fabs this foreman can pick: every one on your frames no other foreman runs. */
    public static List<fromzero.flotilla.Module> fabsFor(String id) {
        List<fromzero.flotilla.Module> out = new ArrayList<>();
        for (fromzero.flotilla.Module fab : fromzero.flotilla.Workshop.fabricators()) {
            Foreman s = chosenFor(fab.id);
            if (s == null || s.id.equals(id)) out.add(fab);
        }
        return out;
    }

    /** The next choice: none, then each Module Fab they can run. Returns it, or null for none. */
    public static fromzero.flotilla.Module nextFab(String id) {
        Foreman s = get(id);
        if (s == null || !s.hired) return null;
        List<fromzero.flotilla.Module> list = fabsFor(id);
        int i = list.indexOf(fabOf(id)) + 1;
        fromzero.flotilla.Module next = i < list.size() ? list.get(i) : null;
        s.fab = next == null ? null : next.id;
        fromzero.flotilla.Workshop.crewChanged();
        return next;
    }

    /** They finished a module: true when a free one comes with it. */
    public static boolean built(Def d) {
        Foreman s = get(d.id);
        if (s == null) return false;
        s.made++;
        return d.fab.every > 0 && d.fab.module != null && s.made % d.fab.every == 0;
    }

    // ---- New Game Plus - Renewed (Old Ione) ----

    private static void rememberCarry(String id) {
        try {
            JSONObject o = Global.getSettings().fileExistsInCommon(CARRY_FILE)
                    ? new JSONObject(Global.getSettings().readTextFileFromCommon(CARRY_FILE)) : new JSONObject();
            o.put(id, true);
            Global.getSettings().writeTextFileToCommon(CARRY_FILE, o.toString(2));
        } catch (Exception e) {
            LOG.warn("From Zero: could not write " + CARRY_FILE, e);
        }
    }

    /**
     * On the first load of a new game: with New Game Plus - Renewed on, every foreman with ngpCarry hired in an earlier
     * game works for the player from the start.
     */
    public static void carryIn() {
        if (!Global.getSettings().getModManager().isModEnabled(NGP_ID)) return;
        try {
            if (!Global.getSettings().fileExistsInCommon(CARRY_FILE)) return;
            JSONObject o = new JSONObject(Global.getSettings().readTextFileFromCommon(CARRY_FILE));
            for (Def d : DEFS.values()) {
                if (d.ngpCarry && o.optBoolean(d.id, false) && hireFree(d.id)) {
                    Global.getSector().getCampaignUI().addMessage(d.name() + " works for you again.",
                            Misc.getTextColor(), d.name(), "", Misc.getHighlightColor(), Misc.getHighlightColor());
                }
            }
        } catch (Exception e) {
            LOG.warn("From Zero: could not read " + CARRY_FILE, e);
        }
    }
}
