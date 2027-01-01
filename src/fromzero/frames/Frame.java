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
    /** Grade steps by property id: 0.5.0, the bonus of the colony that built it (Orbital Works and better). */
    public Map<String, Integer> steps;
    /** What the player paid in credits, for the record. */
    public float paid;
    /** Where it came from, such as "Bought at Jangala" or "Built at Corvus IIIa". */
    public String origin;
    /** 0.3.0: the modules built into it. */
    public List<fromzero.flotilla.Module> modules;

    /** 0.13.0 (FZ-46): fitting ids (fittings.json), outside the grid. */
    public List<String> fittings;
    /** 0.13.0 (FZ-64): decision ids (decisions.json) in the order taken, and when each was taken (clock timestamp). */
    public List<String> decisions;
    public Map<String, Long> decisionTaken;

    /** 0.26.0 (FZ-105): grades lost by property id, on a derelict frame that is not repaired. */
    public Map<String, Integer> damage;

    /** 0.28.0 (FZ-106): cells a growing frame has opened past its first ones. */
    public int grown;

    public Map<String, Integer> damage() {
        if (damage == null) damage = new HashMap<>();
        return damage;
    }

    public boolean damaged() {
        return damage != null && !damage.isEmpty();
    }

    public List<fromzero.flotilla.Module> modules() {
        if (modules == null) modules = new ArrayList<>();
        return modules;
    }

    public List<String> fittings() {
        if (fittings == null) fittings = new ArrayList<>();
        return fittings;
    }

    public List<String> decisions() {
        if (decisions == null) decisions = new ArrayList<>();
        return decisions;
    }

    public Map<String, Long> decisionTaken() {
        if (decisionTaken == null) decisionTaken = new HashMap<>();
        return decisionTaken;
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

    /** The grade index (0 F to 7 S+) of a property: the model's, the traits' shifts and the steps. */
    public int grade(String property) {
        // The other grades only matter to Old Ione's years.
        if (fromzero.captains.Captains.years(this) <= 0) return base(property);
        int[] all = allGrades();
        int i = 0;
        for (String p : Catalog.get().properties.keySet()) {
            if (p.equals(property)) return all[i];
            i++;
        }
        return base(property);
    }

    /** 1.14.0 (FZ-150): every grade as it counts now, in the catalog's order: Old Ione raises the worst one each year. */
    public int[] allGrades() {
        int[] out = new int[Catalog.get().properties.size()];
        int i = 0;
        for (String p : Catalog.get().properties.keySet()) out[i++] = base(p);
        int years = fromzero.captains.Captains.years(this);
        return years <= 0 ? out : fromzero.captains.Captains.aged(out, years);
    }

    /** A grade without the years of Old Ione. */
    private int base(String property) {
        Map<String, Integer> s = steps();
        // 1.14.0 (FZ-153): research that needs a captain on the frame.
        int shift = fromzero.captains.Captains.of(this) == null ? 0
                : fromzero.research.Research.captainSteps(model(), property);
        // 1.14.0 (FZ-150): what Old Ione makes of its traits, on top of the traits themselves.
        float[] ione = traits().isEmpty() ? null : fromzero.captains.Captains.traits();
        if (ione != null) for (String id : traits()) {
            Catalog.Trait t = Catalog.get().trait(id);
            Integer own = t == null ? null : t.shifts.get(property);
            if (own != null) shift += Math.round(own * ione[t.good ? 0 : 1]) - own;
        }
        if (shift != 0) {
            s = new HashMap<>(s);
            s.merge(property, shift, Integer::sum);
        }
        int g = grade(model(), traits(), s, property);
        // 0.26.0 (FZ-105): a derelict's damage comes off the grade the frame would show, so it always counts in full.
        return Math.max(0, g - (damaged() ? damage.getOrDefault(property, 0) : 0));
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
        // 0.19.3 (FZ-94): research that improves every frame up to a tier (Threat camouflage), on frames for sale too.
        g += fromzero.research.Research.gradeSteps(m, property);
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

    /**
     * Sensor profile: the tier's profile at a Stealth grade. 0.19.2 (FZ-93, the author: "frames that have 4000 weight have
     * an insane amount of sensor detectability?"): weight and modules no longer count.
     */
    public static float profile(Catalog.Model m, int stealthGrade) {
        Catalog c = Catalog.get();
        Catalog.Tier t = m == null ? null : c.tier(m.tier);
        return t == null ? 0f : t.profile * c.useMult[clamp(stealthGrade)];
    }

    /** 0.7.0: the frame's own supplies per month, from its tier at a Maintenance grade; modules add none. */
    public static float supplies(Catalog.Model m, int maintenanceGrade) {
        Catalog c = Catalog.get();
        Catalog.Tier t = m == null ? null : c.tier(m.tier);
        return t == null ? 0f : t.supplies * c.useMult[clamp(maintenanceGrade)];
    }

    /** 0.7.0: the frame's push in the drive bubble, from its tier's weight at an Engines grade. */
    public static float thrust(Catalog.Model m, int enginesGrade) {
        Catalog c = Catalog.get();
        Catalog.Tier t = m == null ? null : c.tier(m.tier);
        return t == null ? 0f : t.weight * c.frameThrust * c.engineMult[clamp(enginesGrade)];
    }

    /** Fuel per light-year per point of weight at a grade, for the badges. */
    public static float fuelPerWeight(int fuelGrade) {
        return fuelUse(1f, fuelGrade);
    }

    private static int clamp(int g) {
        return Math.max(0, Math.min(Catalog.MAX_GRADE, g));
    }
}
