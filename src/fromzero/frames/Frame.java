package fromzero.frames;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One frame the player owns. This class is in the save: keep field names, and give new fields a value that works when
 * an older save loads them as 0, false or null.
 */
public class Frame {

    public String id;
    /** Model id in frames.json. */
    public String model;
    public String name;
    /** Trait ids, rolled when it was listed for sale. Built frames have none. */
    public List<String> traits;
    /** Grade steps added by frame-wright improvements, by property id. */
    public Map<String, Integer> steps;
    /** What the player paid in credits, for the record. */
    public float paid;
    /** Where it came from, such as "Bought at Jangala" or "Built at Corvus IIIa". */
    public String origin;
    /** 0.3.0: the modules built into it. */
    public List<fromzero.flotilla.Module> modules;

    public List<fromzero.flotilla.Module> modules() {
        if (modules == null) modules = new ArrayList<>();
        return modules;
    }

    public List<String> traits() {
        if (traits == null) traits = new ArrayList<>();
        return traits;
    }

    public Map<String, Integer> steps() {
        if (steps == null) steps = new HashMap<>();
        return steps;
    }

    public Catalog.Model model() {
        return Catalog.get().model(model);
    }

    /** The grade index (0 F to 7 S+) of a property: the model's, the traits' shifts and the improvements. */
    public int grade(String property) {
        return grade(model(), traits(), steps(), property);
    }

    public static int grade(Catalog.Model m, List<String> traits, Map<String, Integer> steps, String property) {
        int g = m == null ? 3 : m.grade(property);
        Catalog c = Catalog.get();
        if (traits != null) for (String id : traits) {
            Catalog.Trait t = c.trait(id);
            Integer s = t == null ? null : t.shifts.get(property);
            if (s != null) g += s;
        }
        Integer s = steps == null ? null : steps.get(property);
        if (s != null) g += s;
        return Math.max(0, Math.min(Catalog.MAX_GRADE, g));
    }

    /** The frame's own weight, from its tier and its Weight grade. */
    public static float weight(Catalog.Model m, int weightGrade) {
        Catalog c = Catalog.get();
        Catalog.Tier t = c.tier(m.tier);
        return t == null ? 0f : Math.round(t.weight * c.weightMult[clamp(weightGrade)]);
    }

    /** Fuel per light-year for this much weight at a Fuel efficiency grade (0.4.0, FZ-45). */
    public static float fuelUse(float weight, int fuelGrade) {
        Catalog c = Catalog.get();
        return weight * c.fuelPerWeight * c.useMult[clamp(fuelGrade)];
    }

    /** Sensor profile for this much weight at a Stealth grade (0.4.0, FZ-45). */
    public static float profile(float weight, int stealthGrade) {
        Catalog c = Catalog.get();
        return weight * c.profilePerWeight * c.useMult[clamp(stealthGrade)];
    }

    private static int clamp(int g) {
        return Math.max(0, Math.min(Catalog.MAX_GRADE, g));
    }

    /** What improvements cost on this frame: the traits' multipliers together. */
    public float improveMult() {
        float mult = 1f;
        for (String id : traits()) {
            Catalog.Trait t = Catalog.get().trait(id);
            if (t != null) mult *= t.improveMult;
        }
        return mult;
    }
}
