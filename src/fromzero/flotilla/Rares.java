package fromzero.flotilla;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import fromzero.frames.Frame;

/**
 * 0.26.0 (FZ-104, the author: "I really like rare modules"): what the rare modules' own rules do, as plain math. A rare
 * module is found, never built ({@link Modules.Type#rare}); most rules work on the modules touching it.
 */
public final class Rares {

    /** The crew it houses use no food, domestic or luxury goods. */
    public static final String NO_NEEDS = "noNeeds";
    /** Modules touching it weigh nothing. */
    public static final String WEIGHTLESS = "weightless";
    /** Its AI core also works in every module touching it. */
    public static final String SHARE_CORE = "shareCore";
    /** Modules touching it need no crew. */
    public static final String CREWLESS = "crewless";
    /** Its frame has no sensor profile. */
    public static final String UNSEEN = "unseen";
    /** The biggest module touching it works twice as well. */
    public static final String MIRROR = "mirror";

    public static final Set<String> RULES = new HashSet<>(Arrays.asList(NO_NEEDS, WEIGHTLESS, SHARE_CORE, CREWLESS,
            UNSEEN, MIRROR));

    private Rares() {
    }

    static boolean is(Module m, String rule) {
        return m != null && m.type() != null && rule.equals(m.type().rule);
    }

    /** A module with this rule sits on the frame. */
    public static boolean has(Frame f, String rule) {
        if (f == null) return false;
        for (Module m : f.modules()) if (is(m, rule)) return true;
        return false;
    }

    /** 1.1.0 (FZ-123): the player has the unique module with this rule, on a frame or in Your modules. */
    public static boolean owned(String rule) {
        for (Frame f : fromzero.frames.Frames.owned()) if (has(f, rule)) return true;
        for (Module m : fromzero.State.get().stock()) if (is(m, rule)) return true;
        return false;
    }

    /** The module touches one with this rule. */
    public static boolean touches(Frame f, Module m, String rule) {
        if (f == null || m == null) return false;
        for (Module o : f.modules()) if (is(o, rule) && Grid.touching(f, o, m)) return true;
        return false;
    }

    /** Embarked crew units that use no goods: the ones Cryo Quarters house. */
    public static int fed(List<Frame> frames) {
        int n = 0;
        for (Frame f : frames) {
            for (Module m : f.modules()) {
                if (is(m, NO_NEEDS)) n += (int) Math.floor(Flotilla.effect(f, m, frames));
            }
        }
        return n;
    }

    /** The module a Fractal Mirror doubles: the biggest one touching it (the first of equals), never another rule module. */
    public static Module mirrorOf(Frame f, Module mirror) {
        Module best = null;
        for (Module o : f.modules()) {
            Modules.Type t = o.type();
            if (t == null || isRule(t) || !Grid.touching(f, mirror, o)) continue;
            if (best == null || t.size() > best.type().size()) best = o;
        }
        return best;
    }

    /** True when a Fractal Mirror doubles this module (a second mirror adds nothing). */
    public static boolean mirrored(Frame f, Module m) {
        if (f == null || m == null) return false;
        for (Module o : f.modules()) if (is(o, MIRROR) && mirrorOf(f, o) == m) return true;
        return false;
    }

    /** A module that does nothing but its rule (its family's effect is {@link Modules#RULE}). */
    public static boolean isRule(Modules.Type t) {
        Modules.Family f = t == null ? null : Modules.get().family(t.family);
        return f != null && Modules.RULE.equals(f.effect);
    }

    /**
     * The AI core that works in the module: its own, or a better one from a Nexus Relay touching it. Null for none. A
     * storage module takes the relay's only once it could hold a core of its own.
     */
    public static String core(Frame f, Module m) {
        String captain = captainCore(f, m);
        if (captain != null) return captain;
        Module holder = coreHolder(f, m);
        return holder == null ? null : holder.core;
    }

    /**
     * 1.16.0 (FZ-156): the core Isaura Venn stands in for, when the module has no better one. Null otherwise.
     * 1.16.1: also when its own is as good, so that an Alpha Core in a lab doesn't wear down for nothing.
     */
    public static String captainCore(Frame f, Module m) {
        String id = fromzero.captains.Captains.core(f, m);
        if (id == null) return null;
        Module own = realHolder(f, m);
        Modules mods = Modules.get();
        return rank(mods, id) >= (own == null ? -1 : rank(mods, own.core)) ? id : null;
    }

    /**
     * 1.4.0 (FZ-126): the module whose AI core works in {@code m}: itself or a Nexus Relay. Null for no core, and while
     * Isaura Venn does better, so that a core doesn't wear down without working.
     */
    public static Module coreHolder(Frame f, Module m) {
        return captainCore(f, m) != null ? null : realHolder(f, m);
    }

    private static Module realHolder(Frame f, Module m) {
        if (m == null) return null;
        Module best = m.core == null ? null : m;
        if (f == null || m.type() == null) return best;
        Modules mods = Modules.get();
        if (is(m, SHARE_CORE) || !mods.takesCore(m.type())) return best;
        for (Module o : f.modules()) {
            if (o == m || o.core == null || !is(o, SHARE_CORE) || !Grid.touching(f, o, m)) continue;
            if (rank(mods, o.core) > (best == null ? -1 : rank(mods, best.core))) best = o;
        }
        return best;
    }

    private static int rank(Modules mods, String core) {
        return mods.cores.indexOf(mods.core(core));
    }
}
