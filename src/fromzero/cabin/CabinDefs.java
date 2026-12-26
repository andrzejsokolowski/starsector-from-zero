package fromzero.cabin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * 0.9.0 (FZ-47): what each piece of furniture does in the captain's cabin (data/config/from_zero/cabin.csv) and the
 * cabin's numbers (cabin.json). Plain data and text, so the runtime check can read the real files without a game.
 *
 * <p>0.9.1 (the author: "I like'd captains' quarters effects. But you can also make them weaker first, and with research
 * from From zero, they can become stronger. Match captains quarter's power level as tier 3."): each kind of piece has
 * Captain's Quarters' effects. 1.6.0 (FZ-130): cabin.csv has whole numbers for 100% power, which a new game starts with;
 * research raises it and every amount stays whole. Caps (credits, crew) are not scaled.
 *
 * <p>Every effect has a scope. An occasion ({@code when}) limits a piece's effects to the fleet's situation (fleet, ship,
 * captain and leader ship effects) or a moment in battle (leader ship effects).
 */
public final class CabinDefs {

    public static final String CSV = "data/config/from_zero/cabin.csv";
    public static final String JSON = "data/config/from_zero/cabin.json";

    /**
     * FLEET: the fleet's stats. CAPTAIN: the player's character stats (contacts, command points). SHIP: every ship.
     * LEADER: the leader ship. MONTH: month end. DOCK: docking at a market. MARKET: trading (tariffs). BATTLE: after a
     * battle. RAID: after a raid. RECOVERY: recovering a ship.
     */
    public enum Scope { FLEET, CAPTAIN, SHIP, LEADER, MONTH, DOCK, MARKET, BATTLE, RAID, RECOVERY }

    /** Effect kinds and their scope. */
    public static final Map<String, Scope> KINDS = new LinkedHashMap<>();
    /** Occasions a fleet, captain, ship or leader ship effect may have. */
    public static final Set<String> FLEET_WHEN = new HashSet<>(Arrays.asList(
            "hyperspace", "dark", "go_dark", "slow", "burn", "no_market", "docked"));
    /** Occasions a leader ship effect may have in battle. */
    public static final Set<String> BATTLE_WHEN = new HashSet<>(Arrays.asList("opening", "outnumbered", "peak_out"));
    /** Kinds that take a share away (or give a share of a loss back), so 100% would be all of it. */
    public static final Set<String> CUTS = new HashSet<>(Arrays.asList("supplies", "fuel", "corona", "stealth", "shield", "armor",
            "overload", "crew_safety", "tariff", "crew_returned", "marines_returned", "cr_regained"));
    /** Recovered ship groups. */
    public static final Set<String> GROUPS = new HashSet<>(Arrays.asList("frigate", "destroyer", "cruiser", "capital",
            "civilian", "low_tech", "midline", "high_tech", "pirate", "derelict"));
    /** Who gains experience. */
    public static final Set<String> XP_WHO = new HashSet<>(Arrays.asList("player", "officers", "officer_highest",
            "officer_lowest", "officers_below_3", "marines"));
    /** Whose relationship rises when docking. */
    public static final Set<String> REL_WHO = new HashSet<>(Arrays.asList("contacts", "trade", "military",
            "underworld", "faction"));

    static {
        for (String k : new String[] {"sensor", "stealth", "rare_salvage", "battle_salvage", "crew_safety"}) {
            KINDS.put(k, Scope.FLEET);
        }
        for (String k : new String[] {"max_contacts", "command_points"}) KINDS.put(k, Scope.CAPTAIN);
        for (String k : new String[] {"supplies", "fuel", "recovery", "repair", "corona"}) KINDS.put(k, Scope.SHIP);
        for (String k : new String[] {"speed", "range", "dissipation", "shield", "armor", "handling", "overload", "time"}) {
            KINDS.put(k, Scope.LEADER);
        }
        for (String k : new String[] {"yield", "xp"}) KINDS.put(k, Scope.MONTH);
        KINDS.put("relationship", Scope.DOCK);
        KINDS.put("tariff", Scope.MARKET);
        for (String k : new String[] {"crew_returned", "cr_regained"}) KINDS.put(k, Scope.BATTLE);
        KINDS.put("marines_returned", Scope.RAID);
        for (String k : new String[] {"recovery_dmods", "recovery_cargo"}) KINDS.put(k, Scope.RECOVERY);
    }

    /** One effect of a piece. */
    public static final class Effect {
        public final String kind;
        /** At 100% power, a whole number; see {@link #powered}. */
        public final float amount;
        /** Credits a month (tariffs), crew or marines a battle or raid; 0 for none. Never scaled. */
        public final float cap;
        /** The commodity of a yield, who gains experience, the market group, and so on; blank otherwise. */
        public final String arg;

        Effect(String kind, float amount, float cap, String arg) {
            this.kind = kind;
            this.amount = amount;
            this.cap = cap;
            this.arg = arg == null ? "" : arg;
        }

        public Scope scope() {
            return KINDS.get(kind);
        }

        /**
         * The amount at a power level, always a whole number (1.6.0, FZ-130). Kinds in cabin.json growth take only that
         * share of what research adds. 0.28.0 (FZ-116): a cut counts in full up to cabin.json cutFull percent, then less
         * and less, so it never reaches 100%.
         */
        public float powered(float power) {
            CabinDefs d = get();
            Float growth = d.growth.get(kind);
            float a = amount * (1f + (power - 1f) * (growth == null ? 1f : growth));
            // 1.10.0 (FZ-140): a rule for stronger or weaker furniture.
            a *= fromzero.RuleHooks.furniture();
            if (CUTS.contains(kind) && a > d.cutFull) a = fromzero.flotilla.Modules.diminish(true, d.cutFull, a);
            return Math.max(1f, Math.round(a));
        }

        /** The part of arg before ':' ("trade" of "trade:15"). */
        public String argHead() {
            int c = arg.indexOf(':');
            return c < 0 ? arg : arg.substring(0, c);
        }

        /** The number after ':' in arg ("15" of "trade:15"), or the fallback. */
        public int argDays(int fallback) {
            int c = arg.indexOf(':');
            if (c < 0) return fallback;
            try {
                return Integer.parseInt(arg.substring(c + 1).trim());
            } catch (NumberFormatException e) {
                return fallback;
            }
        }

        /** The part of arg after ':' ("supplies" of "low_tech:supplies"), or "". */
        public String argTail() {
            int c = arg.indexOf(':');
            return c < 0 ? "" : arg.substring(c + 1).trim();
        }
    }

    /** What one piece does in the cabin. */
    public static final class Def {
        public final String id;
        /** common, uncommon, rare or exceptional for From Zero's own pieces, which it drops; blank for others'. */
        public final String rarity;
        /** Blank, or the occasion all its effects need. */
        public final String when;
        public final List<Effect> effects;

        Def(String id, String rarity, String when, List<Effect> effects) {
            this.id = id;
            this.rarity = rarity;
            this.when = when;
            this.effects = Collections.unmodifiableList(effects);
        }

        public boolean drops() {
            return !rarity.isEmpty();
        }
    }

    public final Map<String, Def> defs = new LinkedHashMap<>();
    public final List<Integer> slots = new ArrayList<>();
    public final List<Float> power = new ArrayList<>();
    public final Map<String, String> kindNames = new LinkedHashMap<>();
    /** 0.9.2: where each kind shows in the cabin picture: {x, y, height} as shares of the picture, first spot first. */
    public final Map<String, List<float[]>> spots = new LinkedHashMap<>();
    public int marketDays, marketMinSize, recoveryCargoDays;
    public float marketChance, marketChancePerSize, salvageChance, battleChance;
    public float dockedDays, openingSeconds;
    /** 1.6.0 (FZ-130): the share of research's power an effect kind takes; 1 for a kind that is not here. */
    public final Map<String, Float> growth = new HashMap<>();
    /** 0.28.0 (FZ-116): up to where a piece's cut counts in full, in percent. */
    public float cutFull = Float.MAX_VALUE;
    public final Map<String, Map<String, Float>> weights = new HashMap<>();

    private static CabinDefs current = new CabinDefs();

    public static CabinDefs get() {
        return current;
    }

    public static void set(CabinDefs defs) {
        current = defs;
    }

    public Def def(String id) {
        return id == null ? null : defs.get(id);
    }

    /** Cabin slots at a leader ship tier (the last listed tier for any higher one). */
    public int slots(int tier) {
        if (slots.isEmpty()) return 0;
        return slots.get(Math.max(0, Math.min(tier, slots.size() - 1)));
    }

    /** How strong furniture is at a furniture tier (1, 2, ...): 1.0 at tier 1. */
    public float power(int tier) {
        if (power.isEmpty()) return 1f;
        return power.get(Math.max(0, Math.min(tier - 1, power.size() - 1)));
    }

    /** Reads both files. A broken row throws with the reason, so the game stops at startup and says why. */
    public static CabinDefs parse(JSONObject json, JSONArray rows) throws JSONException {
        CabinDefs d = new CabinDefs();
        JSONArray slots = json.getJSONArray("slots");
        for (int i = 0; i < slots.length(); i++) d.slots.add(slots.getInt(i));
        if (d.slots.isEmpty()) throw new IllegalArgumentException("cabin.json: slots is empty");
        JSONArray power = json.getJSONArray("power");
        for (int i = 0; i < power.length(); i++) d.power.add((float) power.getDouble(i));
        if (d.power.isEmpty()) throw new IllegalArgumentException("cabin.json: power is empty");
        JSONObject growth = json.getJSONObject("growth");
        for (String k : JSONObject.getNames(growth)) {
            if (!KINDS.containsKey(k)) throw new IllegalArgumentException("cabin.json: growth of an unknown effect " + k);
            d.growth.put(k, (float) growth.getDouble(k));
        }
        JSONObject kinds = json.getJSONObject("kinds");
        for (String k : JSONObject.getNames(kinds)) d.kindNames.put(k, kinds.getString(k));
        JSONObject spots = json.getJSONObject("spots");
        for (String k : JSONObject.getNames(spots)) {
            JSONArray list = spots.getJSONArray(k);
            List<float[]> out = new ArrayList<>();
            for (int i = 0; i < list.length(); i++) {
                JSONArray s = list.getJSONArray(i);
                out.add(new float[] {(float) s.getDouble(0), (float) s.getDouble(1), (float) s.getDouble(2)});
            }
            d.spots.put(k, out);
        }
        JSONObject f = json.getJSONObject("finds");
        d.marketDays = f.getInt("marketDays");
        d.marketMinSize = f.getInt("marketMinSize");
        d.marketChance = (float) f.getDouble("marketChance");
        d.marketChancePerSize = (float) f.getDouble("marketChancePerSize");
        d.salvageChance = (float) f.getDouble("salvageChance");
        d.battleChance = (float) f.getDouble("battleChance");
        for (String source : new String[] {"market", "salvage", "battle"}) {
            JSONObject w = f.getJSONObject(source);
            Map<String, Float> m = new HashMap<>();
            for (String r : JSONObject.getNames(w)) m.put(r, (float) w.getDouble(r));
            d.weights.put(source, m);
        }
        d.dockedDays = (float) json.getDouble("dockedDays");
        d.openingSeconds = (float) json.getDouble("openingSeconds");
        d.cutFull = (float) json.getDouble("cutFull");
        if (d.cutFull <= 0f || d.cutFull >= 100f) throw new IllegalArgumentException("cabin.json: cutFull is above 0 and below 100");
        d.recoveryCargoDays = json.getInt("recoveryCargoDays");

        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            String id = str(row, "id");
            if (id.isEmpty() || id.startsWith("#")) continue;
            String rarity = str(row, "rarity");
            if (!rarity.isEmpty() && !Arrays.asList("common", "uncommon", "rare", "exceptional").contains(rarity)) {
                throw new IllegalArgumentException("cabin.csv " + id + ": rarity " + rarity);
            }
            String when = str(row, "when");
            List<Effect> effects = new ArrayList<>();
            for (String n : new String[] {"", "2"}) {
                String kind = str(row, "effect" + n);
                if (kind.isEmpty()) continue;
                Scope scope = KINDS.get(kind);
                if (scope == null) throw new IllegalArgumentException("cabin.csv " + id + ": no effect " + kind);
                float a = number(id, str(row, "amount" + n), false);
                String capText = str(row, "cap" + n);
                float cap = capText.isEmpty() ? 0f : number(id, capText, true);
                String arg = str(row, "arg" + n);
                Effect e = new Effect(kind, a, cap, arg);
                check(id, e);
                if (!when.isEmpty()) {
                    boolean fits = (scope == Scope.FLEET || scope == Scope.SHIP || scope == Scope.CAPTAIN)
                            ? FLEET_WHEN.contains(when)
                            : scope == Scope.LEADER && (FLEET_WHEN.contains(when) || BATTLE_WHEN.contains(when));
                    if (!fits) throw new IllegalArgumentException("cabin.csv " + id + ": " + kind + " can't be " + when);
                }
                effects.add(e);
            }
            if (effects.isEmpty()) throw new IllegalArgumentException("cabin.csv " + id + ": no effect");
            d.defs.put(id, new Def(id, rarity, when, effects));
        }
        return d;
    }

    private static float number(String id, String text, boolean cap) {
        float a;
        try {
            a = Float.parseFloat(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("cabin.csv " + id + ": " + (cap ? "cap " : "amount ") + text);
        }
        if (!(a > 0f) || a != Math.round(a)) {
            throw new IllegalArgumentException("cabin.csv " + id + ": " + (cap ? "cap " : "amount ") + text + " is no whole number above 0");
        }
        return a;
    }

    /** The arg and cap each kind needs. */
    private static void check(String id, Effect e) {
        String where = "cabin.csv " + id + ": " + e.kind;
        switch (e.kind) {
            case "yield":
                if (e.arg.isEmpty()) throw new IllegalArgumentException(where + " needs a commodity in arg");
                break;
            case "xp":
                if (!XP_WHO.contains(e.arg)) throw new IllegalArgumentException(where + " needs who in arg, not " + e.arg);
                break;
            case "relationship":
                if (!REL_WHO.contains(e.argHead())) throw new IllegalArgumentException(where + " arg " + e.arg);
                break;
            case "tariff":
                if (e.arg.isEmpty() || e.cap <= 0f) throw new IllegalArgumentException(where + " needs a market group and a cap");
                break;
            case "crew_returned":
                if (e.cap <= 0f) throw new IllegalArgumentException(where + " needs a cap");
                if (!e.arg.isEmpty() && !e.arg.equals("hyperspace") && !e.arg.equals("no_ship_destroyed")) {
                    throw new IllegalArgumentException(where + " arg " + e.arg);
                }
                break;
            case "marines_returned":
                if (e.cap <= 0f) throw new IllegalArgumentException(where + " needs a cap");
                break;
            case "recovery_dmods":
                if (!GROUPS.contains(e.arg)) throw new IllegalArgumentException(where + " arg " + e.arg);
                break;
            case "recovery_cargo":
                if (!GROUPS.contains(e.argHead()) || e.argTail().isEmpty()) {
                    throw new IllegalArgumentException(where + " needs group:commodity, not " + e.arg);
                }
                break;
            default:
                break;
        }
    }

    /** A CSV cell as text: blank for a missing cell or a JSON null (optString would give "null"). */
    private static String str(JSONObject row, String key) {
        if (!row.has(key) || row.isNull(key)) return "";
        return row.optString(key, "").trim();
    }

    // ---- Text ----

    /** Names commodities and factions for the lines; the runtime check has no game, so it gives stand-ins. */
    public interface Names {
        String commodity(String id);

        default String faction(String id) {
            return id;
        }
    }

    /** One plain line per effect at a power level, the occasion at its end, such as "+6% sensor range in hyperspace". */
    public static String line(Effect e, String when, float power, Names names) {
        float a = e.powered(power);
        String n = number(a);
        String text;
        switch (e.kind) {
            case "sensor": text = "+" + n + "% sensor range"; break;
            case "stealth": text = "-" + n + "% detected-at range"; break;
            case "rare_salvage": text = "+" + n + "% resources from salvage, rare items too"; break;
            case "battle_salvage": text = "+" + n + "% post-battle salvage"; break;
            case "crew_safety": text = "-" + n + "% crew lost outside of combat"; break;
            case "max_contacts": text = "+" + n + " to your contact limit"; break;
            case "command_points": text = "+" + n + " command point" + (a == 1f ? "" : "s") + " in battle"; break;
            case "supplies": text = "-" + n + "% supply use for every ship"; break;
            case "fuel": text = "-" + n + "% fuel use for every ship"; break;
            case "recovery": text = "+" + n + "% combat readiness recovery for every ship"; break;
            case "repair": text = "+" + n + "% repair rate for every ship"; break;
            case "corona": text = "-" + n + "% damage from coronas and storms for every ship"; break;
            case "speed": text = "+" + n + "% top speed for the leader ship"; break;
            case "range": text = "+" + n + "% weapon range for the leader ship"; break;
            case "dissipation": text = "+" + n + "% flux dissipation for the leader ship"; break;
            case "shield": text = "-" + n + "% shield damage taken by the leader ship"; break;
            case "armor": text = "-" + n + "% armor damage taken by the leader ship"; break;
            case "handling": text = "+" + n + "% maneuverability for the leader ship"; break;
            case "overload": text = "-" + n + "% overload time for the leader ship"; break;
            case "time": text = "+" + n + "% time flow for the leader ship"; break;
            case "yield": text = "+" + n + " " + names.commodity(e.arg) + " each month"; break;
            case "xp": text = xpLine(e.arg, n); break;
            case "relationship": text = relationshipLine(e, n); break;
            case "tariff":
                text = "Refunds " + n + "% of tariffs at " + group(e.arg, names)
                        + ", up to " + number(e.cap)
                        + " credits a month";
                break;
            case "crew_returned":
                text = n + "% of crew lost in " + ("hyperspace".equals(e.arg) ? "hyperspace battles" : "a battle")
                        + " come back, up to " + number(e.cap)
                        + ("no_ship_destroyed".equals(e.arg) ? ", if none of your ships are destroyed" : "");
                break;
            case "marines_returned":
                text = n + "% of marines lost in a raid come back, up to " + number(e.cap);
                break;
            case "cr_regained": text = "The leader ship recovers " + n + "% of the combat readiness it loses in battle"; break;
            case "recovery_dmods":
                text = "Recovered " + groupShips(e.arg) + " have " + n + " less d-mod" + (a > 1f ? "s" : "");
                break;
            case "recovery_cargo":
                text = "Recovered " + groupShips(e.argHead()) + " come with " + n + " " + names.commodity(e.argTail())
                        + ", once every " + get().recoveryCargoDays + " days";
                break;
            default: text = e.kind;
        }
        return text + occasion(when);
    }

    private static String xpLine(String who, String n) {
        switch (who) {
            case "player": return "+" + n + " experience each month";
            case "officers": return "+" + n + " experience for each officer each month";
            case "officer_highest": return "+" + n + " experience each month for your 2 highest-level officers who aren't at max level yet";
            case "officer_lowest": return "+" + n + " experience each month for your 2 lowest-level officers";
            case "officers_below_3": return "+" + n + " experience each month for each officer below level 3";
            case "marines": return "+" + n + "% marine experience each month";
            default: return "+" + n + " experience each month";
        }
    }

    private static String relationshipLine(Effect e, String n) {
        String head = e.argHead();
        int days = e.argDays("faction".equals(head) ? 90 : 30);
        String who = "faction".equals(head) ? "the faction of markets you dock at"
                : "contacts".equals(head) ? "your contacts at markets you dock at"
                : "your " + head + " contacts at markets you dock at";
        return "+" + n + " relationship with " + who + ", once every " + days + " days";
    }

    /** The markets of a group: "independent markets", "markets with a military base". */
    static String group(String g, Names names) {
        switch (g) {
            case "independent": return "independent markets";
            case "luddic_majority": return "markets with a Luddic majority";
            case "military_base": return "markets with a military base";
            case "commission": return "markets of the faction you have a commission with";
            case "heavy_industry": return "markets with heavy industry";
            default: return names.faction(g) + " markets";
        }
    }

    static String groupShips(String g) {
        switch (g) {
            case "frigate": return "frigates";
            case "destroyer": return "destroyers";
            case "cruiser": return "cruisers";
            case "capital": return "capital ships";
            case "civilian": return "civilian ships";
            case "low_tech": return "low tech ships";
            case "midline": return "midline ships";
            case "high_tech": return "high tech ships";
            case "pirate": return "pirate ships";
            case "derelict": return "derelict ships";
            default: return g;
        }
    }

    public static String occasion(String when) {
        if (when == null) return "";
        CabinDefs d = get();
        switch (when) {
            case "hyperspace": return " in hyperspace";
            case "dark": return " while the transponder is off";
            case "go_dark": return " while Go Dark is on";
            case "slow": return " while moving slowly";
            case "burn": return " while Sustained Burn is on";
            case "no_market": return " in star systems with no market";
            case "docked": return " for " + number(d.dockedDays) + " days after leaving a market";
            case "opening": return " for the first " + number(d.openingSeconds) + " seconds of a battle";
            case "outnumbered": return " while outnumbered";
            case "peak_out": return " after peak performance time runs out";
            default: return "";
        }
    }

    /** 5 for 5.0, 3.5 for 3.5, with thousands separated (1,500). */
    static String number(float v) {
        if (Math.abs(v - Math.round(v)) < 0.01f) return String.format(Locale.US, "%,d", Math.round(v));
        String s = String.format(Locale.US, "%.2f", v);
        while (s.endsWith("0")) s = s.substring(0, s.length() - 1);
        return s;
    }
}
