package fromzero.flotilla;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import fromzero.frames.Catalog;
import fromzero.frames.Frame;

/**
 * The flotilla's numbers as plain math over frames and their modules: housing, staffing, strength, synergies and what
 * the modules add to the fleet. No game calls here, so the runtime check can run it.
 */
public final class Flotilla {

    private Flotilla() {
    }

    /** What every module together adds right now. */
    public static final class Totals {
        public float cargo;
        public float fuel;
        public float crew;
        /** Embarked crew units the frames and quarters can house. */
        public int housing;
        /** Embarked crew units working in modules. */
        public int working;
    }

    public static int capacity(Frame f) {
        Catalog.Model m = f.model();
        return m == null ? 0 : Math.round(Frame.value(m, Catalog.CAPACITY, f.grade(Catalog.CAPACITY)));
    }

    /** Module weight built in plus queued for the frame. */
    public static int usedWeight(Frame f, List<Build> builds) {
        int w = 0;
        for (Module m : f.modules()) {
            Modules.Type t = m.type();
            if (t != null) w += t.weight;
        }
        if (builds != null) {
            for (Build b : builds) {
                if (f.id.equals(b.frameId) && b.type() != null) w += b.type().weight;
            }
        }
        return w;
    }

    /** Embarked crew units a frame houses by itself, before quarters. */
    public static int frameHousing(Frame f) {
        return (int) Math.floor(capacity(f) / Modules.get().housingPerCapacity);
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

    /** The synergies that lift this module, on this frame, in this flotilla. */
    public static List<Modules.Synergy> synergies(Frame f, Module m, List<Frame> all) {
        List<Modules.Synergy> out = new ArrayList<>();
        Modules.Type t = m.type();
        if (t == null) return out;
        Set<String> here = families(f);
        for (Modules.Synergy y : Modules.get().synergies) {
            if ("set".equals(y.scope)) {
                if (f.modules().size() >= y.minModules && here.size() == 1) out.add(y);
            } else if ("frame".equals(y.scope)) {
                if (y.boosts.contains(t.family) && here.containsAll(y.needs)) out.add(y);
            } else if ("fleet".equals(y.scope)) {
                if (!y.boosts.contains(t.family)) continue;
                int frames = 0;
                for (Frame g : all) if (families(g).contains(y.family)) frames++;
                if (frames >= y.minFrames) out.add(y);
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
            for (Module m : f.modules()) {
                Modules.Type type = m.type();
                if (type == null) continue;
                t.working += m.assigned;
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

    /** Embarked crew units not working in a module: they build. */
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

    /** Days a build still needs with this many spare units working on it. */
    public static float daysLeft(Build b, int spare) {
        Modules.Type t = b.type();
        if (t == null) return 0f;
        float left = Math.max(0f, t.work - b.done);
        return spare <= 0 ? Float.POSITIVE_INFINITY : left / spare;
    }
}
