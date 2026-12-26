package fromzero.leader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import fromzero.req.Requirements;

/**
 * 0.21.0 (FZ-40, FZ-41): the leader ship's upgrade line, read from data/config/from_zero/leader.json. The author's onion:
 * every research tier past low tech wraps a new shell around the ship before it, two steps a tier (low tech one), from
 * the Zero to Alpha Omega. A broken file stops the game at startup with the reason.
 */
public final class Ladder {

    public static final String PATH = "data/config/from_zero/leader.json";
    public static final List<String> ERAS = Collections.unmodifiableList(java.util.Arrays.asList(
            "low", "mid", "high", "remnant", "threat", "shrouded", "omega"));

    /** One hull on the line. */
    public static final class Step {
        public final String hullId;
        public final String era;
        /** What the step to this hull costs; NONE for the first hull. */
        public final Requirements cost;
        /** The ship's own name after this step, or null to keep it. */
        public final String rename;

        Step(String hullId, String era, Requirements cost, String rename) {
            this.hullId = hullId;
            this.era = era;
            this.cost = cost;
            this.rename = rename;
        }

        /** 1.10.0 (FZ-140): what it costs now, with the rules of Rule Book - Renewed on its credits and goods. */
        public Requirements cost() {
            return fromzero.RuleHooks.upgrade(cost);
        }
    }

    private static Ladder current;

    public final List<Step> steps;

    private Ladder(List<Step> steps) {
        this.steps = Collections.unmodifiableList(steps);
    }

    public static Ladder get() {
        return current;
    }

    /** 0.22.0: Triad Shields' hull mod (mod niko_triadShields), built into the Omega hulls when that mod is on. */
    public static final String TRIAD_SHIELDS = "TS_triadShieldsHullmod";
    public static final String TRIAD_MOD = "niko_triadShields";

    /**
     * 0.22.0 (the author: "Dump the hex shields. Replace them with Triad shields hullmod. If you dont have it installed, oh
     * well. You dont get it."): with Triad Shields on, its hull mod becomes built in on every Omega step's hull. Called once
     * at application load, after the hull specs exist.
     */
    public static void addTriadShields() {
        com.fs.starfarer.api.SettingsAPI s = com.fs.starfarer.api.Global.getSettings();
        if (!s.getModManager().isModEnabled(TRIAD_MOD)) return;
        try {
            if (s.getHullModSpec(TRIAD_SHIELDS) == null) return;
        } catch (RuntimeException e) {
            return;
        }
        if (current == null) return;
        for (Step step : current.steps) {
            if (!"omega".equals(step.era)) continue;
            com.fs.starfarer.api.combat.ShipHullSpecAPI h = s.getHullSpec(step.hullId);
            if (h != null && !h.isBuiltInMod(TRIAD_SHIELDS)) h.addBuiltInMod(TRIAD_SHIELDS);
        }
    }

    public static void set(Ladder l) {
        current = l;
    }

    public static Ladder parse(JSONObject o) throws JSONException {
        JSONArray a = o.getJSONArray("hulls");
        List<Step> steps = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject h = a.getJSONObject(i);
            String where = "leader.json hulls[" + i + "]";
            String id = h.getString("id");
            String era = h.getString("era");
            if (!ERAS.contains(era)) throw new JSONException(where + ": unknown era \"" + era + "\"");
            if (!id.startsWith(fromzero.Leader.HULL_PREFIX)) {
                throw new JSONException(where + ": a leader hull id starts with " + fromzero.Leader.HULL_PREFIX);
            }
            for (Step s : steps) if (s.hullId.equals(id)) throw new JSONException(where + ": " + id + " twice");
            if (i > 0 && !h.has("cost")) throw new JSONException(where + ": every step past the first has a cost");
            Requirements cost = i == 0 ? Requirements.NONE : Requirements.parse(h.getJSONArray("cost"), where + ".cost");
            String rename = h.has("rename") && !h.isNull("rename") ? h.getString("rename") : null;
            steps.add(new Step(id, era, cost, rename));
        }
        if (steps.isEmpty()) throw new JSONException("leader.json: no hulls");
        return new Ladder(steps);
    }

    /** Where a hull sits on the line (0 for the first), or -1 if it is not on it. */
    public int index(String hullId) {
        if (hullId == null) return -1;
        for (int i = 0; i < steps.size(); i++) if (steps.get(i).hullId.equals(hullId)) return i;
        return -1;
    }

    /** The step after this hull, or null at the top (or for a hull that is not on the line). */
    public Step next(String hullId) {
        int i = index(hullId);
        return i < 0 || i + 1 >= steps.size() ? null : steps.get(i + 1);
    }

    public Step step(String hullId) {
        int i = index(hullId);
        return i < 0 ? null : steps.get(i);
    }

    /** "Midline I", "Midline II", "Low tech" (low tech has one step, the Zero is "Start"). */
    public String stepName(String hullId) {
        int i = index(hullId);
        if (i <= 0) return "Start";
        Step s = steps.get(i);
        int nth = 0, inEra = 0;
        for (int k = 1; k < steps.size(); k++) {
            if (!steps.get(k).era.equals(s.era)) continue;
            inEra++;
            if (k <= i) nth = inEra;
        }
        String era = eraName(s.era);
        return inEra <= 1 ? era : era + " " + (nth == 1 ? "I" : nth == 2 ? "II" : String.valueOf(nth));
    }

    public static String eraName(String era) {
        switch (era) {
            case "low": return "Low tech";
            case "mid": return "Midline";
            case "high": return "High tech";
            case "remnant": return "Remnant";
            case "threat": return "Threat";
            case "shrouded": return "Shrouded";
            case "omega": return "Omega";
            default: return era;
        }
    }
}
