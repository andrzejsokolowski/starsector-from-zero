package fromzero.flotilla;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;

import fromzero.Leader;
import fromzero.captains.Captain;
import fromzero.captains.Captains;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.req.GamePlayer;
import fromzero.req.Requirements;

/**
 * 0.13.0: what a frame carries besides its modules. Fittings (FZ-46, fittings.json) are upgrades outside the grid named
 * and pictured after the base game hull mods, fitted while docked. Decisions (FZ-64, decisions.json) are trades the
 * frame's captain holds: one, and one more with Officer school (1.14.0, FZ-150). Both change the frame's numbers through one kind of
 * {@link Effect}. The first part is plain math (it reads only the frame's captain), so the runtime check can run it.
 */
public final class Upgrades {

    public static final String FITTINGS_PATH = "data/config/from_zero/fittings.json";
    public static final String DECISIONS_PATH = "data/config/from_zero/decisions.json";

    /** Frame numbers an effect can change by a share. */
    public static final String WEIGHT = "weight";
    public static final String FUEL_USE = "fuelUse";
    public static final String PROFILE = "profile";
    public static final String SUPPLIES = "supplies";
    public static final String THRUST = "thrust";
    static final Set<String> STATS = new HashSet<>(Arrays.asList(WEIGHT, FUEL_USE, PROFILE, SUPPLIES, THRUST));

    /** The hidden base game hull mod cargo scans read as shielded cargo (Misc.getShieldedCargoFraction). */
    public static final String SHIELDED_HOLDS = "shielded_holds";

    /** What a fitting or a decision does to its frame (and, for stability and goods, to the fleet). */
    public static final class Effect {
        /** A share more or less of a frame number, by {@link #STATS} key. */
        public final Map<String, Float> stats = new LinkedHashMap<>();
        /** A share on the frame's modules of these families. */
        public final Map<String, Float> families = new LinkedHashMap<>();
        /** A share on every module on the frame. */
        public float modules;
        /** A share on the frame's modules worked by crew (fabricators, labs, production). */
        public float worked;
        /** Added to the fleet's stability. */
        public float stability;
        /** Used from the stores a month, like people's needs. */
        public final Map<String, Float> goods = new LinkedHashMap<>();
        /** Fuel space, as a share of the frame tier's weight. */
        public float fuel;
        /** The frame's haulers count as shielded cargo in cargo scans. */
        public boolean shielded;
        /** 0.18.1 (FZ-35): the fleet's ships can fit and remove the hull mods that need a dock, anywhere. */
        public boolean dock;
        /** 1.14.0 (FZ-152): cargo space, as a share of the frame tier's weight. */
        public float cargo;
        /** Embarked crew it makes room for and sensor range it adds, for each tier of the frame. */
        public int housing;
        public float sensors;
        /** The share less CR the fleet's ships lose to coronas and the like; the shares of several frames are added up. */
        public float solar;
        /** The frame can have two specializations at once. */
        public boolean twoSpecs;
        /** A share on the frame's Module Fabs, labs and production modules. */
        public float fast;
    }

    public static final class Fitting {
        public String id;
        public String name;
        /** The base game hull mod whose icon it shows. */
        public String hullmod;
        public String desc;
        /** At tier 1. */
        public Requirements cost;
        public Effect effect;
    }

    public static final class Decision {
        public String id;
        public String name;
        public Effect effect;
    }

    public final Map<String, Fitting> fittings = new LinkedHashMap<>();
    public final Map<String, Decision> decisions = new LinkedHashMap<>();
    /** Fitting slots by frame tier (tier 1 first). */
    public int[] fittingSlots = {1};
    public float costGrowth = 1f;
    public float removeRefund;
    public float lockDays;

    private static Upgrades current;

    public static Upgrades get() {
        if (current == null) throw new IllegalStateException("From Zero: fittings and decisions are not loaded");
        return current;
    }

    public static void set(Upgrades u) {
        current = u;
    }

    // ---- The files ----

    public static Upgrades parse(JSONObject fittings, JSONObject decisions, Set<String> families)
            throws JSONException {
        Upgrades u = new Upgrades();
        u.fittingSlots = ints(fittings.getJSONArray("slots"), "fittings.json slots");
        u.costGrowth = (float) fittings.optDouble("costGrowth", 1.0);
        u.removeRefund = (float) fittings.optDouble("removeRefund", 0.0);
        JSONArray fa = fittings.getJSONArray("fittings");
        for (int i = 0; i < fa.length(); i++) {
            JSONObject o = fa.getJSONObject(i);
            Fitting f = new Fitting();
            f.id = o.getString("id");
            String where = "fittings.json " + f.id;
            if (u.fittings.containsKey(f.id)) throw new JSONException(where + ": listed twice");
            f.name = o.getString("name");
            f.hullmod = o.isNull("hullmod") ? null : o.optString("hullmod", null);
            f.desc = o.optString("desc", "");
            f.cost = Requirements.parse(o.getJSONArray("cost"), where + " cost");
            f.effect = effect(o.getJSONObject("effect"), families, where);
            u.fittings.put(f.id, f);
        }
        u.lockDays = (float) decisions.optDouble("lockDays", 0.0);
        JSONArray da = decisions.getJSONArray("decisions");
        for (int i = 0; i < da.length(); i++) {
            JSONObject o = da.getJSONObject(i);
            Decision d = new Decision();
            d.id = o.getString("id");
            String where = "decisions.json " + d.id;
            if (u.decisions.containsKey(d.id)) throw new JSONException(where + ": listed twice");
            d.name = o.getString("name");
            d.effect = effect(o.getJSONObject("effect"), families, where);
            u.decisions.put(d.id, d);
        }
        return u;
    }

    private static int[] ints(JSONArray a, String where) throws JSONException {
        if (a.length() == 0) throw new JSONException(where + ": empty");
        int[] out = new int[a.length()];
        for (int i = 0; i < a.length(); i++) out[i] = a.getInt(i);
        return out;
    }

    static Effect effect(JSONObject o, Set<String> families, String where) throws JSONException {
        Effect e = new Effect();
        JSONObject s = o.optJSONObject("stats");
        if (s != null) {
            for (java.util.Iterator<?> it = s.keys(); it.hasNext(); ) {
                String k = (String) it.next();
                if (!STATS.contains(k)) throw new JSONException(where + ": no frame number " + k);
                e.stats.put(k, (float) s.getDouble(k));
            }
        }
        JSONObject fm = o.optJSONObject("families");
        if (fm != null) {
            for (java.util.Iterator<?> it = fm.keys(); it.hasNext(); ) {
                String k = (String) it.next();
                if (families != null && !families.contains(k)) throw new JSONException(where + ": no module family " + k);
                e.families.put(k, (float) fm.getDouble(k));
            }
        }
        JSONObject g = o.optJSONObject("goods");
        if (g != null) {
            for (java.util.Iterator<?> it = g.keys(); it.hasNext(); ) {
                String k = (String) it.next();
                e.goods.put(k, (float) g.getDouble(k));
            }
        }
        e.modules = (float) o.optDouble("modules", 0.0);
        e.worked = (float) o.optDouble("worked", 0.0);
        e.stability = (float) o.optDouble("stability", 0.0);
        e.fuel = (float) o.optDouble("fuel", 0.0);
        e.shielded = o.optBoolean("shielded", false);
        e.dock = o.optBoolean("dock", false);
        e.cargo = (float) o.optDouble("cargo", 0.0);
        e.housing = o.optInt("housing", 0);
        e.sensors = (float) o.optDouble("sensors", 0.0);
        e.solar = (float) o.optDouble("solar", 0.0);
        e.twoSpecs = o.optBoolean("twoSpecializations", false);
        e.fast = (float) o.optDouble("fast", 0.0);
        if (e.stats.isEmpty() && e.families.isEmpty() && e.goods.isEmpty() && e.modules == 0f && e.worked == 0f
                && e.stability == 0f && e.fuel == 0f && !e.shielded && !e.dock && e.cargo == 0f && e.housing == 0
                && e.sensors == 0f && e.solar == 0f && !e.twoSpecs && e.fast == 0f) {
            throw new JSONException(where + ": its effect does nothing");
        }
        return e;
    }

    // ---- On a frame (plain math) ----

    /** Fitting slots for the frame's tier, and one more with Scrapjaw Nyx (1.14.0). */
    public int fittingSlots(Frame f) {
        Catalog.Model m = f.model();
        int tier = m == null ? 1 : m.tier;
        return fittingSlots[Math.max(0, Math.min(fittingSlots.length - 1, tier - 1))] + Captains.fittingSlots();
    }

    /** Decisions the frame's captain holds: one, and one more with Officer school; 0 with no captain. */
    public int decisionSlots(Frame f) {
        if (Captains.of(f) == null) return 0;
        return fromzero.research.Perks.on("officerSchool") ? 2 : 1;
    }

    /** The frame's fittings this version knows, those without a slot now too. */
    public List<Fitting> fittingsOn(Frame f) {
        List<Fitting> out = new ArrayList<>();
        for (String id : f.fittings()) {
            Fitting ft = fittings.get(id);
            if (ft != null) out.add(ft);
        }
        return out;
    }

    /** The fittings that work now: the first as many as the frame has slots. */
    public List<Fitting> activeFittings(Frame f) {
        List<Fitting> all = fittingsOn(f);
        return all.isEmpty() ? all : new ArrayList<>(all.subList(0, Math.min(all.size(), fittingSlots(f))));
    }

    /** The frame's decisions this version knows, in the order taken. */
    public List<Decision> decisionsOn(Frame f) {
        List<Decision> out = new ArrayList<>();
        for (String id : f.decisions()) {
            Decision d = decisions.get(id);
            if (d != null) out.add(d);
        }
        return out;
    }

    /** The decisions that work now: the first as many as the captain holds. */
    public List<Decision> activeDecisions(Frame f) {
        List<Decision> all = decisionsOn(f);
        int n = Math.min(all.size(), decisionSlots(f));
        return new ArrayList<>(all.subList(0, n));
    }

    private List<Effect> effects(Frame f) {
        List<Effect> out = new ArrayList<>();
        for (Fitting ft : activeFittings(f)) out.add(ft.effect);
        for (Decision d : activeDecisions(f)) out.add(d.effect);
        return out;
    }

    /** The share more or less of a frame number ({@link #STATS}) its fittings and decisions give. */
    public float share(Frame f, String stat) {
        float s = 0f;
        for (Effect e : effects(f)) {
            Float v = e.stats.get(stat);
            if (v != null) s += v;
        }
        return s;
    }

    /** The share more or less a module gets from its frame's fittings and decisions. */
    public float moduleBonus(Frame f, Module m) {
        Modules.Type t = m.type();
        if (t == null) return 0f;
        float b = 0f;
        for (Effect e : effects(f)) {
            b += e.modules;
            if (t.crew > 0) b += e.worked;
            if (e.fast != 0f && Captains.works(t)) b += e.fast;
            Float v = e.families.get(t.family);
            if (v != null) b += v;
        }
        return b;
    }

    /** Fuel space the frame's fittings add, from its tier's weight. */
    public float fuelSpace(Frame f) {
        Catalog.Model m = f.model();
        Catalog.Tier tier = m == null ? null : Catalog.get().tier(m.tier);
        if (tier == null) return 0f;
        float s = 0f;
        for (Effect e : effects(f)) s += e.fuel;
        return s * tier.weight;
    }

    /** 1.14.0 (FZ-152): cargo space the frame's fittings add, from its tier's weight. */
    public float cargoSpace(Frame f) {
        Catalog.Model m = f.model();
        Catalog.Tier tier = m == null ? null : Catalog.get().tier(m.tier);
        if (tier == null) return 0f;
        float s = 0f;
        for (Effect e : effects(f)) s += e.cargo;
        return Math.round(s * tier.weight);
    }

    /** Embarked crew the frame's fittings make room for. */
    public int housing(Frame f) {
        int s = 0;
        for (Effect e : effects(f)) s += e.housing;
        return f.model() == null ? 0 : s * f.model().tier;
    }

    /** Sensor range the frame's fittings add. */
    public float sensors(Frame f) {
        float s = 0f;
        for (Effect e : effects(f)) s += e.sensors;
        return f.model() == null ? 0f : s * f.model().tier;
    }

    /** What the CR the fleet's ships lose to coronas and the like is multiplied by: 30% off for each frame is 0 at four. */
    public float solar(List<Frame> frames) {
        float s = 0f;
        for (Frame f : frames) for (Effect e : effects(f)) s += e.solar;
        return Math.max(0f, 1f - s);
    }

    public boolean twoSpecializations(Frame f) {
        for (Effect e : effects(f)) if (e.twoSpecs) return true;
        return false;
    }

    public boolean shielded(Frame f) {
        for (Effect e : effects(f)) if (e.shielded) return true;
        return false;
    }

    /** 0.18.1 (FZ-35): a frame with a Dock Hangar lets the fleet fit dock-only hull mods anywhere. */
    public boolean dock(List<Frame> frames) {
        for (Frame f : frames) for (Effect e : effects(f)) if (e.dock) return true;
        return false;
    }

    /** What the frames' decisions add to the fleet's stability. */
    public float stability(List<Frame> frames) {
        float s = 0f;
        for (Frame f : frames) for (Decision d : activeDecisions(f)) s += d.effect.stability;
        return s;
    }

    /** Goods the frames' decisions use a month, by commodity id. */
    public Map<String, Float> goods(List<Frame> frames) {
        Map<String, Float> out = new LinkedHashMap<>();
        for (Frame f : frames) {
            for (Decision d : activeDecisions(f)) {
                for (Map.Entry<String, Float> e : d.effect.goods.entrySet()) out.merge(e.getKey(), e.getValue(), Float::sum);
            }
        }
        return out;
    }

    /** A fitting's cost on this frame: the tier 1 cost times costGrowth for each tier above 1. */
    public Requirements cost(Fitting ft, Frame f) {
        Catalog.Model m = f.model();
        int tier = m == null ? 1 : m.tier;
        float k = (float) Math.pow(costGrowth, Math.max(0, tier - 1));
        return k == 1f ? ft.cost : ft.cost.scaled(k);
    }

    // ---- Lines for the pages ----

    /** One line of what an effect does: its text and whether it helps. */
    public static final class Line {
        public final String text;
        public final boolean good;

        Line(String text, boolean good) {
            this.text = text;
            this.good = good;
        }
    }

    /** What an effect does, one plain line each, for a frame ({@code f} may be null for the tier 1 numbers). */
    public static List<Line> lines(Effect e, Frame f) {
        List<Line> out = new ArrayList<>();
        Modules mods = Modules.get();
        if (e.fuel != 0f) {
            Catalog.Model m = f == null ? null : f.model();
            Catalog.Tier tier = Catalog.get().tier(m == null ? 1 : m.tier);
            float amount = tier == null ? 0f : e.fuel * tier.weight;
            out.add(new Line((amount > 0f ? "+" : "") + fromzero.req.Requirement.num(amount) + " fuel space", amount > 0f));
        }
        int tierNo = f == null || f.model() == null ? 1 : f.model().tier;
        if (e.cargo != 0f) {
            Catalog.Tier tier = Catalog.get().tier(tierNo);
            float amount = tier == null ? 0f : Math.round(e.cargo * tier.weight);
            out.add(new Line("+" + fromzero.req.Requirement.num(amount) + " cargo space", true));
        }
        if (e.housing != 0) out.add(new Line("Room for " + e.housing * tierNo + " more embarked crew", true));
        if (e.sensors != 0f) {
            out.add(new Line("+" + fromzero.req.Requirement.num(e.sensors * tierNo) + " sensor range for your fleet", true));
        }
        if (e.solar != 0f) {
            out.add(new Line("Your ships lose " + Math.round(e.solar * 100f) + "% less CR in solar coronas and hyperspace storms", true));
            out.add(new Line("Adds up with other frames", true));
        }
        if (e.twoSpecs) out.add(new Line("This frame can have 2 specialization bonuses at once", true));
        if (e.fast != 0f) {
            out.add(new Line("Module Fabs, labs and production modules on this frame " + pct(e.fast), e.fast > 0f));
        }
        // A fixed order: the file's order is not kept when it is read.
        for (String stat : STAT_ORDER) {
            Float v = e.stats.get(stat);
            if (v == null || v == 0f) continue;
            // More thrust helps; more of anything else costs.
            boolean good = THRUST.equals(stat) ? v > 0f : v < 0f;
            out.add(new Line(statName(stat) + " " + pct(v), good));
        }
        if (e.worked != 0f) out.add(new Line("Every module with crew on this frame " + pct(e.worked), e.worked > 0f));
        if (e.modules != 0f) out.add(new Line("Every module on this frame " + pct(e.modules), e.modules > 0f));
        if (!e.families.isEmpty()) {
            List<String> names = new ArrayList<>();
            float v = 0f;
            for (Map.Entry<String, Float> fm : e.families.entrySet()) {
                Modules.Family fam = mods.family(fm.getKey());
                names.add(fam == null ? fm.getKey() : fam.name);
                v = fm.getValue();
            }
            out.add(new Line("Every " + String.join(" and ", names) + " on this frame " + pct(v), v > 0f));
        }
        if (e.stability != 0f) out.add(new Line("Stability " + sign(e.stability) + one(e.stability), e.stability > 0f));
        for (Map.Entry<String, Float> g : e.goods.entrySet()) {
            out.add(new Line("Uses " + one(g.getValue()) + " " + Stores.name(g.getKey()) + " a month from your stores",
                    false));
        }
        if (e.shielded) out.add(new Line("Contraband in the frame's haulers is harder to find during cargo scans", true));
        if (e.dock) out.add(new Line("You can change hull mods that normally require a dock anywhere", true));
        // What it gives first, then what it costs (a stable sort keeps the rest in order).
        out.sort((a, b) -> Boolean.compare(b.good, a.good));
        return out;
    }

    private static final String[] STAT_ORDER = {THRUST, FUEL_USE, PROFILE, SUPPLIES, WEIGHT};

    static String statName(String stat) {
        switch (stat) {
            case WEIGHT: return "Weight";
            case FUEL_USE: return "Fuel use";
            case PROFILE: return "Sensor profile";
            case SUPPLIES: return "Supplies";
            case THRUST: return "Engines";
            default: return stat;
        }
    }

    static String pct(float share) {
        return sign(share) + Math.round(Math.abs(share) * 100f) + "%";
    }

    static String sign(float v) {
        return v < 0f ? "-" : "+";
    }

    /** 0.5 or 1, without a trailing .0. */
    static String one(float v) {
        float a = Math.abs(v);
        return Math.abs(a - Math.round(a)) < 0.001f ? String.valueOf(Math.round(a))
                : String.format(java.util.Locale.ROOT, "%.1f", a);
    }

    // ---- In the game ----

    /** True when research allows it: no node names it, or a finished one does. */
    public static boolean known(Fitting ft) {
        return fromzero.research.Research.fittingAllowed(ft.id);
    }

    /** Why the fitting can't go on this frame now, or null when it can. */
    public static String cannotFit(Frame f, Fitting ft) {
        Upgrades u = get();
        if (!known(ft)) {
            fromzero.research.ResearchDefs.Node n = fromzero.research.Research.fittingNode(ft.id);
            return n == null ? "You don't know this fitting yet." : "You have to research " + n.name + " first.";
        }
        if (f.fittings().contains(ft.id)) return "This frame already has it.";
        if (u.fittingsOn(f).size() >= u.fittingSlots(f)) return "This frame doesn't have a free slot for it.";
        // 0.25.0 (FZ-101, Field refits): fittings go on anywhere.
        if (Leader.dock() == null && !fromzero.research.Perks.on("fieldRefits")) return "Requires dock.";
        if (!u.cost(ft, f).met(GamePlayer.INSTANCE)) return "You don't have everything on the list.";
        return null;
    }

    public static boolean fit(Frame f, Fitting ft) {
        if (cannotFit(f, ft) != null) return false;
        if (!get().cost(ft, f).pay(GamePlayer.INSTANCE)) return false;
        f.fittings().add(ft.id);
        Workshop.refreshFleet();
        return true;
    }

    /** Credits back for taking the fitting off this frame. */
    public static float refund(Frame f, Fitting ft) {
        return get().cost(ft, f).credits() * get().removeRefund;
    }

    public static String cannotRemove(Frame f, Fitting ft) {
        if (!f.fittings().contains(ft.id)) return "This frame doesn't have this fitting.";
        if (Leader.dock() == null && !fromzero.research.Perks.on("fieldRefits")) return "Requires dock.";
        return null;
    }

    public static boolean remove(Frame f, Fitting ft) {
        if (cannotRemove(f, ft) != null) return false;
        f.fittings().remove(ft.id);
        float back = refund(f, ft);
        if (back > 0f) Global.getSector().getPlayerFleet().getCargo().getCredits().add(back);
        Workshop.refreshFleet();
        return true;
    }

    /** Why the frame can't take this decision now, or null when it can. */
    public static String cannotTake(Frame f, Decision d) {
        Upgrades u = get();
        Captain c = Captains.of(f);
        if (c == null) return "This frame needs a captain to make decisions.";
        if (f.decisions().contains(d.id)) return "This decision is already active.";
        int slots = u.decisionSlots(f);
        if (u.decisionsOn(f).size() >= slots) {
            return "A captain can only make " + (slots == 1 ? "one decision." : slots + " decisions.");
        }
        return null;
    }

    public static boolean take(Frame f, Decision d) {
        if (cannotTake(f, d) != null) return false;
        f.decisions().add(d.id);
        f.decisionTaken().put(d.id, Global.getSector().getClock().getTimestamp());
        Workshop.refreshFleet();
        return true;
    }

    /** Whole days until the decision can be lifted (0 when it can). */
    public static int daysLeft(Frame f, Decision d) {
        Long at = f.decisionTaken().get(d.id);
        if (at == null || at == 0L) return 0;
        float gone = Global.getSector().getClock().getElapsedDaysSince(at);
        return (int) Math.max(0, Math.ceil(get().lockDays - gone - 1e-3f));
    }

    public static String cannotLift(Frame f, Decision d) {
        if (!f.decisions().contains(d.id)) return "This decision isn't active.";
        int days = daysLeft(f, d);
        if (days > 0) return "You can undo it in " + days + (days == 1 ? " day." : " days.");
        return null;
    }

    public static boolean lift(Frame f, Decision d) {
        if (cannotLift(f, d) != null) return false;
        f.decisions().remove(d.id);
        f.decisionTaken().remove(d.id);
        Workshop.refreshFleet();
        return true;
    }

    /** 0.21.0 (FZ-96): marks a variant From Zero gave Shielded Cargo Holds, so only those lose it again. */
    static final String SHIELD_TAG = "fz_shielded_holds";

    /**
     * Twice a second: the frames' carrier holds the shielded frames' cargo ({@code FleetRules}), so it carries the base
     * game's hidden Shielded Cargo Holds hull mod while there is such cargo on it, and loses it when there is none.
     * 0.21.0 (FZ-96): the carrier is the leader ship, else the flagship or another combat ship (the leader ship turned
     * off, sold or lost), the same ship {@code FleetRules} picks; any other ship of the fleet that From Zero gave the
     * hull mod (or the leader ship) loses it.
     */
    public static void watchShield() {
        com.fs.starfarer.api.campaign.CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet == null) return;
        String want = fromzero.hullmods.FleetRules.shieldShipId;
        boolean copied = false;
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            ShipVariantAPI v = m.getVariant();
            if (m.isFighterWing() || v == null) continue;
            if (v.getHullSpec() != null && v.getHullSpec().getBuiltInMods().contains(SHIELDED_HOLDS)) continue;
            boolean has = v.getHullMods().contains(SHIELDED_HOLDS);
            boolean on = m.getId() != null && m.getId().equals(want);
            if (on && !has) {
                // A ship still on its stock variant shares it with others: it gets its own copy first.
                if (v.isStockVariant() || v.getSource() != com.fs.starfarer.api.loading.VariantSource.REFIT) {
                    v = v.clone();
                    v.setSource(com.fs.starfarer.api.loading.VariantSource.REFIT);
                    m.setVariant(v, false, true);
                    copied = true;
                }
                v.addMod(SHIELDED_HOLDS);
                v.addTag(SHIELD_TAG);
            } else if (!on && has && (v.hasTag(SHIELD_TAG) || Leader.isLeader(m))) {
                v.removeMod(SHIELDED_HOLDS);
                v.removeTag(SHIELD_TAG);
            }
        }
        // A new variant rebuilt that ship's stats without the fleet rules: the fleet syncs again.
        if (copied) Workshop.refreshFleet();
    }

    /** The tag the base game's hull mods carry when they can only be fitted or removed at a dock. */
    static final String REQ_SPACEPORT = "req_spaceport";
    /** Hull mods whose dock tag a Dock Hangar lifted, to give back (not in the save: the specs are not either). */
    private static final Set<String> lifted = new HashSet<>();

    /**
     * 0.18.1 (FZ-35, the author: "Dock hangar can be a frame fitting"): twice a second. The refit screen asks each hull
     * mod whether it can be fitted now, and the base game's answer is "only at a dock" when its spec has the
     * req_spaceport tag. While a frame carries a Dock Hangar the tag is taken off; without one it goes back on.
     */
    public static void watchDock() {
        boolean want;
        try {
            // 0.21.0 (FZ-96): no Dock Hangar while frames and logistics are off.
            want = fromzero.Settings.logisticsHalf() && get().dock(fromzero.frames.Frames.owned());
        } catch (RuntimeException e) {
            want = false;
        }
        if (want == !lifted.isEmpty()) return;
        for (com.fs.starfarer.api.loading.HullModSpecAPI s : Global.getSettings().getAllHullModSpecs()) {
            try {
                if (want && s.hasTag(REQ_SPACEPORT)) {
                    s.getTags().remove(REQ_SPACEPORT);
                    lifted.add(s.getId());
                } else if (!want && lifted.contains(s.getId())) {
                    s.addTag(REQ_SPACEPORT);
                }
            } catch (RuntimeException e) {
                // A spec whose tags cannot change keeps needing a dock.
            }
        }
        if (!want) lifted.clear();
    }
}
