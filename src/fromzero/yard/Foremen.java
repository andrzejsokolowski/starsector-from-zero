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

        public String name() {
            if (title != null && !title.isEmpty()) return title;
            return (first + " " + (last == null ? "" : last)).trim();
        }

        /** The order days multiplier for a model of this tier. */
        public float daysMult(int tier) {
            return daysMaxTier > 0 && tier > daysMaxTier ? 1f : days;
        }
    }

    /** One foreman in this save. In the save: keep field names. */
    public static class Foreman {
        public String id;
        public PersonAPI person;
        public String marketId;
        public boolean hired;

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
        if (d == null || s == null) return "Nobody to hire.";
        if (s.hired) return d.name() + " already works for you.";
        float credits = Global.getSector().getPlayerFleet().getCargo().getCredits().get();
        if (credits < d.hire) return "Not enough credits.";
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
