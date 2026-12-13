package fromzero.flotilla;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import fromzero.frames.Catalog;
import fromzero.frames.Frame;

/**
 * The frames' numbers as plain math over frames and their modules: housing, staffing, strength, synergies, weight,
 * fuel use, sensor profile, supplies, drive bubble push and what the modules add to the fleet. No game calls here, so
 * the runtime check can run it. (The class keeps its 0.3.0 name; players see "fleet".)
 */
public final class Flotilla {

    private Flotilla() {
    }

    /** What every frame and module together adds right now. */
    public static final class Totals {
        public float cargo;
        public float fuel;
        public float crew;
        /** Embarked crew units the frames and quarters can house. */
        public int housing;
        /** Embarked crew units working in modules. */
        public int working;
        /** 0.4.0 (FZ-45): frames and the modules on them. */
        public float weight;
        /** Fuel per light-year. */
        public float fuelUse;
        public float profile;
        /** 0.5.0: supplies per month. */
        public float supplies;
        /** 0.5.0 (FZ-30): the frames' push in the drive bubble. */
        public float thrust;
        /** Crew places in modules: what the modules need. */
        public int needed;
    }

    /** Embarked crew units a frame houses by itself, before quarters: one per few cells. */
    public static int frameHousing(Frame f) {
        return (int) Math.floor(Grid.cells(f) / Modules.get().cellsPerHousing);
    }

    /** The frame's own weight, by its Weight grade. */
    public static float frameWeight(Frame f) {
        Catalog.Model m = f.model();
        return m == null ? 0f : Frame.weight(m, f.grade(Catalog.WEIGHT));
    }

    /** The frame and every module on it. */
    public static float weight(Frame f) {
        float w = frameWeight(f);
        for (Module m : f.modules()) if (m.type() != null) w += m.type().weight;
        return w;
    }

    public static float fuelUse(Frame f) {
        return Frame.fuelUse(weight(f), f.grade(Catalog.FUEL));
    }

    public static float profile(Frame f) {
        return Frame.profile(weight(f), f.grade(Catalog.STEALTH));
    }

    public static float supplies(Frame f) {
        return Frame.supplies(weight(f), f.grade(Catalog.MAINTENANCE));
    }

    /** The frame's own engines: its tier's weight times frameThrust, whatever its grade and modules. */
    public static float thrust(Frame f) {
        Catalog.Model m = f.model();
        Catalog.Tier t = m == null ? null : Catalog.get().tier(m.tier);
        return t == null ? 0f : t.weight * Catalog.get().frameThrust;
    }

    /**
     * Drive bubble burn (0.5.0, FZ-30): the total push over the total mass, never above {@code cap} (the fastest ship).
     */
    public static float bubble(float push, float mass, float cap) {
        if (mass <= 0f) return cap;
        return Math.min(cap, push / mass);
    }

    /** 0 to 1: the share of its crew the module has. Modules that need nobody always work fully. */
    public static float strength(Module m) {
        Modules.Type t = m.type();
        if (t == null) return 0f;
        if (t.crew <= 0) return 1f;
        return Math.max(0f, Math.min(1f, m.assigned / (float) t.crew));
    }

    private static Set<String> families(Frame f) {
        Set<String> out = new HashSet<>();
        for (Module m : f.modules()) if (m.type() != null) out.add(m.type().family);
        return out;
    }

    private static String family(Module m) {
        return m.type() == null ? null : m.type().family;
    }

    /** The synergies that lift this module, on this frame, in this flotilla. */
    public static List<Modules.Synergy> synergies(Frame f, Module m, List<Frame> all) {
        List<Modules.Synergy> out = new ArrayList<>();
        Modules.Type t = m.type();
        if (t == null) return out;
        Set<String> here = families(f);
        for (Modules.Synergy y : Modules.get().synergies) {
            if (Modules.SET.equals(y.scope)) {
                if (f.modules().size() >= y.minModules && here.size() == 1) out.add(y);
            } else if (Modules.TOUCH.equals(y.scope)) {
                if (!t.family.equals(y.family)) continue;
                int n = 0;
                for (Module o : Grid.neighbours(f, m)) if (y.touching.equals(family(o))) n++;
                if (n >= y.atLeast) out.add(y);
            } else if (Modules.FLEET.equals(y.scope)) {
                if (!t.family.equals(y.family)) continue;
                int frames = 0;
                for (Frame g : all) if (families(g).contains(y.family)) frames++;
                if (frames >= y.minFrames) out.add(y);
            }
        }
        return out;
    }

    /**
     * The modules next to {@code m} that share a touch synergy with it, either way: the ones it lifts and the ones that
     * lift it. For the green outline on hover.
     */
    public static List<Module> partners(Frame f, Module m) {
        List<Module> out = new ArrayList<>();
        String mine = family(m);
        if (mine == null) return out;
        for (Module o : Grid.neighbours(f, m)) {
            String theirs = family(o);
            for (Modules.Synergy y : Modules.get().synergies) {
                if (!Modules.TOUCH.equals(y.scope)) continue;
                boolean lifts = mine.equals(y.family) && y.touching.equals(theirs);
                boolean lifted = mine.equals(y.touching) && y.family.equals(theirs);
                if (lifts || lifted) {
                    out.add(o);
                    break;
                }
            }
        }
        return out;
    }

    public static float bonus(Frame f, Module m, List<Frame> all) {
        float b = 0f;
        for (Modules.Synergy y : synergies(f, m, all)) b += y.bonus;
        return b;
    }

    /** What the module adds now: its amount times its strength times its synergies. */
    public static float effect(Frame f, Module m, List<Frame> all) {
        Modules.Type t = m.type();
        if (t == null) return 0f;
        return t.amount * strength(m) * (1f + bonus(f, m, all));
    }

    public static Totals totals(List<Frame> frames) {
        Totals t = new Totals();
        for (Frame f : frames) {
            t.housing += frameHousing(f);
            t.weight += weight(f);
            t.fuelUse += fuelUse(f);
            t.profile += profile(f);
            t.supplies += supplies(f);
            t.thrust += thrust(f);
            for (Module m : f.modules()) {
                Modules.Type type = m.type();
                if (type == null) continue;
                t.working += m.assigned;
                t.needed += Math.max(0, type.crew);
                Modules.Family fam = Modules.get().family(type.family);
                float e = effect(f, m, frames);
                if (fam == null) continue;
                if (Modules.CARGO.equals(fam.effect)) t.cargo += e;
                else if (Modules.FUEL.equals(fam.effect)) t.fuel += e;
                else if (Modules.CREW.equals(fam.effect)) t.crew += e;
                else if (Modules.HOUSING.equals(fam.effect)) t.housing += (int) Math.floor(e);
            }
        }
        t.cargo = Math.round(t.cargo);
        t.fuel = Math.round(t.fuel);
        t.crew = Math.round(t.crew);
        return t;
    }

    /** Embarked crew units not working in a module. */
    public static int spare(int embarked, List<Frame> frames) {
        return Math.max(0, embarked - totals(frames).working);
    }

    /**
     * Puts spare units into modules that lack crew, in order. Returns how many were placed.
     */
    public static int fill(int spare, List<Frame> frames) {
        int placed = 0;
        for (Frame f : frames) {
            for (Module m : f.modules()) {
                Modules.Type t = m.type();
                if (t == null || t.crew <= 0) continue;
                int want = t.crew - m.assigned;
                int give = Math.min(want, spare - placed);
                if (give > 0) {
                    m.assigned += give;
                    placed += give;
                }
            }
        }
        return placed;
    }

    /** Days a build still needs with this many crew units working on it. */
    public static float daysLeft(Build b, int crew) {
        Modules.Type t = b.type();
        if (t == null) return 0f;
        float left = Math.max(0f, t.work - b.done);
        return crew <= 0 ? Float.POSITIVE_INFINITY : left / crew;
    }
}
