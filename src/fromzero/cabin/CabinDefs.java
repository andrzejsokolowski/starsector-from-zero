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
 * <p>Every effect has a scope: the fleet, every ship, the leader ship, the month's end, docking or a won battle. An
 * occasion ({@code when}) limits a piece's effects to the fleet's situation (fleet and ship effects) or a moment in
 * battle (leader ship effects).
 */
public final class CabinDefs {

    public static final String CSV = "data/config/from_zero/cabin.csv";
    public static final String JSON = "data/config/from_zero/cabin.json";

    public enum Scope { FLEET, SHIP, LEADER, MONTH, DOCK, BATTLE }

    /** Effect kinds and their scope. */
    public static final Map<String, Scope> KINDS = new LinkedHashMap<>();
    /** Occasions a fleet or ship effect may have. */
    public static final Set<String> FLEET_WHEN = new HashSet<>(Arrays.asList(
            "hyperspace", "dark", "slow", "burn", "no_market", "low_supplies", "docked"));
    /** Occasions a leader ship effect may have. */
    public static final Set<String> BATTLE_WHEN = new HashSet<>(Arrays.asList(
            "opening", "outnumbered", "peak_out", "vented"));

    static {
        for (String k : new String[] {"sensor", "stealth", "salvage", "battle_salvage", "ground", "marines", "crew_safety"}) {
            KINDS.put(k, Scope.FLEET);
        }
        for (String k : new String[] {"supplies", "fuel", "recovery", "repair"}) KINDS.put(k, Scope.SHIP);
        for (String k : new String[] {"speed", "range", "dissipation", "flux", "shield", "armor", "max_cr", "peak",
                "handling", "overload", "emp", "time"}) {
            KINDS.put(k, Scope.LEADER);
        }
        for (String k : new String[] {"yield", "officer_xp", "player_xp"}) KINDS.put(k, Scope.MONTH);
        for (String k : new String[] {"contacts", "faction"}) KINDS.put(k, Scope.DOCK);
        KINDS.put("cr_back", Scope.BATTLE);
    }

    /** One effect of a piece. */
    public static final class Effect {
        public final String kind;
        public final float amount;
        /** The commodity of a yield; blank otherwise. */
        public final String arg;

        Effect(String kind, float amount, String arg) {
            this.kind = kind;
            this.amount = amount;
            this.arg = arg == null ? "" : arg;
        }

        public Scope scope() {
            return KINDS.get(kind);
        }
    }

    /** What one piece does in the cabin. */
    public static final class Def {
        public final String id;
        /** common, uncommon or rare for From Zero's own pieces, which it drops; blank for other mods' pieces. */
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
    public final Map<String, String> kindNames = new LinkedHashMap<>();
    public int marketDays, marketMinSize, contactDays, factionDays;
    public float marketChance, marketChancePerSize, salvageChance, battleChance;
    public float dockedDays, lowSupplyDays, openingSeconds, ventedSeconds;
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

    /** Reads both files. A broken row throws with the reason, so the game stops at startup and says why. */
    public static CabinDefs parse(JSONObject json, JSONArray rows) throws JSONException {
        CabinDefs d = new CabinDefs();
        JSONArray slots = json.getJSONArray("slots");
        for (int i = 0; i < slots.length(); i++) d.slots.add(slots.getInt(i));
        if (d.slots.isEmpty()) throw new IllegalArgumentException("cabin.json: slots is empty");
        JSONObject kinds = json.getJSONObject("kinds");
        for (String k : JSONObject.getNames(kinds)) d.kindNames.put(k, kinds.getString(k));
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
        d.contactDays = json.getInt("contactDays");
        d.factionDays = json.getInt("factionDays");
        d.dockedDays = (float) json.getDouble("dockedDays");
        d.lowSupplyDays = (float) json.getDouble("lowSupplyDays");
        d.openingSeconds = (float) json.getDouble("openingSeconds");
        d.ventedSeconds = (float) json.getDouble("ventedSeconds");

        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            String id = str(row, "id");
            if (id.isEmpty() || id.startsWith("#")) continue;
            String rarity = str(row, "rarity");
            if (!rarity.isEmpty() && !Arrays.asList("common", "uncommon", "rare").contains(rarity)) {
                throw new IllegalArgumentException("cabin.csv " + id + ": rarity " + rarity);
            }
            String when = str(row, "when");
            List<Effect> effects = new ArrayList<>();
            for (String n : new String[] {"", "2"}) {
                String kind = str(row, "effect" + n);
                if (kind.isEmpty()) continue;
                Scope scope = KINDS.get(kind);
                if (scope == null) throw new IllegalArgumentException("cabin.csv " + id + ": no effect " + kind);
                String amount = str(row, "amount" + n);
                float a;
                try {
                    a = Float.parseFloat(amount);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("cabin.csv " + id + ": amount " + amount);
                }
                if (!(a > 0f)) throw new IllegalArgumentException("cabin.csv " + id + ": amount " + amount);
                String arg = str(row, "arg" + n);
                if ("yield".equals(kind) && arg.isEmpty()) {
                    throw new IllegalArgumentException("cabin.csv " + id + ": a yield needs a commodity in arg");
                }
                if (!when.isEmpty()) {
                    boolean fits = (scope == Scope.FLEET || scope == Scope.SHIP) ? FLEET_WHEN.contains(when)
                            : scope == Scope.LEADER && BATTLE_WHEN.contains(when);
                    if (!fits) throw new IllegalArgumentException("cabin.csv " + id + ": " + kind + " can't be " + when);
                }
                effects.add(new Effect(kind, a, arg));
            }
            if (effects.isEmpty()) throw new IllegalArgumentException("cabin.csv " + id + ": no effect");
            d.defs.put(id, new Def(id, rarity, when, effects));
        }
        return d;
    }

    /** A CSV cell as text: blank for a missing cell or a JSON null (optString would give "null"). */
    private static String str(JSONObject row, String key) {
        if (!row.has(key) || row.isNull(key)) return "";
        return row.optString(key, "").trim();
    }

    // ---- Text ----

    /** Names commodities for yield lines; the runtime check has no game, so it gives a stand-in. */
    public interface Names {
        String commodity(String id);
    }

    /** One plain line per effect, the occasion at its end, such as "+15% sensor range in hyperspace". */
    public static String line(Effect e, String when, Names names) {
        String n = number(e.amount);
        String text;
        switch (e.kind) {
            case "sensor": text = "+" + n + "% sensor range"; break;
            case "stealth": text = "-" + n + "% detected-at range"; break;
            case "salvage": text = "+" + n + "% resources from salvage"; break;
            case "battle_salvage": text = "+" + n + "% post-battle salvage"; break;
            case "ground": text = "+" + n + "% ground forces strength"; break;
            case "marines": text = "-" + n + "% marine losses in ground battles"; break;
            case "crew_safety": text = "-" + n + "% crew lost outside of combat"; break;
            case "supplies": text = "-" + n + "% supply use for every ship"; break;
            case "fuel": text = "-" + n + "% fuel use for every ship"; break;
            case "recovery": text = "+" + n + "% combat readiness recovery for every ship"; break;
            case "repair": text = "+" + n + "% repair rate for every ship"; break;
            case "speed": text = "+" + n + "% top speed for the leader ship"; break;
            case "range": text = "+" + n + "% weapon range for the leader ship"; break;
            case "dissipation": text = "+" + n + "% flux dissipation for the leader ship"; break;
            case "flux": text = "+" + n + "% flux capacity for the leader ship"; break;
            case "shield": text = "-" + n + "% shield damage taken by the leader ship"; break;
            case "armor": text = "-" + n + "% armor damage taken by the leader ship"; break;
            case "max_cr": text = "+" + n + "% maximum combat readiness for the leader ship"; break;
            case "peak": text = "+" + n + "% peak performance time for the leader ship"; break;
            case "handling": text = "+" + n + "% maneuverability for the leader ship"; break;
            case "overload": text = "-" + n + "% overload time for the leader ship"; break;
            case "emp": text = "-" + n + "% EMP damage taken by the leader ship"; break;
            case "time": text = "+" + n + "% time flow for the leader ship"; break;
            case "yield": text = "+" + n + " " + names.commodity(e.arg) + " each month"; break;
            case "officer_xp": text = "+" + n + " experience for each officer each month"; break;
            case "player_xp": text = "+" + n + " experience each month"; break;
            case "contacts": text = "+" + n + " relationship with your contacts at markets you dock at, once every "
                    + get().contactDays + " days"; break;
            case "faction": text = "+" + n + " relationship with the faction of markets you dock at, once every "
                    + get().factionDays + " days"; break;
            case "cr_back": text = "+" + n + "% combat readiness for the leader ship after a battle you win"; break;
            default: text = e.kind;
        }
        return text + occasion(when);
    }

    public static String occasion(String when) {
        if (when == null) return "";
        CabinDefs d = get();
        switch (when) {
            case "hyperspace": return " in hyperspace";
            case "dark": return " while the transponder is off";
            case "slow": return " while moving slowly";
            case "burn": return " while Sustained Burn is on";
            case "no_market": return " in star systems with no market";
            case "low_supplies": return " with less than " + number(d.lowSupplyDays) + " days of supplies";
            case "docked": return " for " + number(d.dockedDays) + " days after leaving a market";
            case "opening": return " for the first " + number(d.openingSeconds) + " seconds of a battle";
            case "outnumbered": return " while outnumbered";
            case "peak_out": return " after peak performance time runs out";
            case "vented": return " for " + number(d.ventedSeconds) + " seconds after an overload or venting";
            default: return "";
        }
    }

    /** 5 for 5.0, 2.5 for 2.5, with thousands separated (1,500). */
    static String number(float v) {
        if (Math.abs(v - Math.round(v)) < 0.001f) return String.format(Locale.US, "%,d", Math.round(v));
        return String.format(Locale.US, "%.1f", v);
    }
}
