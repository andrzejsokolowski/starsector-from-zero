package fromzero.flotilla;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.fs.starfarer.api.Global;

import fromzero.frames.Frame;
import fromzero.req.GamePlayer;
import fromzero.research.Research;
import fromzero.research.ResearchDefs;

/**
 * 0.12.0 (FZ-67, the author: AI cores go into labs and production modules "the same way vanilla industries work in
 * colonies"; put in from cargo and given back when taken out). One core per module. A core can be used once a research
 * node names it: Gamma in high tech, Beta in Remnant, Alpha in Threat, Omega in Omega (only with Omega Core Everywhere).
 * 1.4.0 (FZ-126, the author: "I want research labs to accept AI cores at the start, but these cores are "eaten" after
 * some time ... All burn out after 3 months of research"): labs take every core without research. The core burns out after
 * {@code labCoreDays} days on which research was done, and once it has worked it can't go back to the cargo (it would be
 * as good as new there).
 */
public final class Cores {

    private Cores() {
    }

    /** Cores research allows now, in the file's order (weakest first). */
    public static List<Modules.Core> allowed() {
        List<Modules.Core> out = new ArrayList<>();
        for (Modules.Core c : Modules.get().cores) if (Research.coreAllowed(c.id)) out.add(c);
        return out;
    }

    /**
     * 0.17.0 (FZ-80): the cores this module may take: for a storage module, every core with a storage effect once
     * Spatial quantum compression is done (Beta or better); 1.4.0 (FZ-126): for a lab, every core; otherwise
     * {@link #allowed()}.
     */
    public static List<Modules.Core> allowed(Module m) {
        if (m != null && Modules.get().isLab(m.type())) {
            return fromzero.RuleHooks.noLabCores() ? new ArrayList<>() : new ArrayList<>(Modules.get().cores);
        }
        if (m == null || !Modules.get().isStorage(m.type())) return allowed();
        List<Modules.Core> out = new ArrayList<>();
        if (!Modules.storageCoresOn()) return out;
        for (Modules.Core c : Modules.get().cores) if (c.storage > 0f) out.add(c);
        return out;
    }

    /** In the cargo, and in storage where the fleet is docked (1.12.0, FZ-144). */
    public static int have(String id) {
        return (int) Math.floor(GamePlayer.INSTANCE.held(id));
    }

    public static String name(String id) {
        try {
            return Global.getSettings().getCommoditySpec(id).getName();
        } catch (RuntimeException e) {
            return id;
        }
    }

    /** Why the core button does nothing for this module, or null when it can change its core. */
    public static String cannotChange(Module m) {
        if (!Modules.get().takesCore(m.type())) {
            return Modules.get().isStorage(m.type()) ? "You need to research Spatial quantum compression before you can put an AI core in a storage module."
                    : "You can only put AI cores in labs, production modules and storage modules.";
        }
        if (m.core != null) return null;
        if (fromzero.RuleHooks.noLabCores() && Modules.get().isLab(m.type())) return "Your rules don't let labs use AI cores.";
        List<Modules.Core> ok = allowed(m);
        if (ok.isEmpty()) {
            Modules.Core first = Modules.get().cores.isEmpty() ? null : Modules.get().cores.get(0);
            ResearchDefs.Node n = first == null ? null : Research.coreNode(first.id);
            return n == null ? "You can't use AI cores yet." : "You have to research " + n.name + " first.";
        }
        for (Modules.Core c : ok) if (have(c.id) > 0) return null;
        return "You don't have an AI core you can use " + GamePlayer.where() + ".";
    }

    /**
     * The next choice after the module's core: no core, then each allowed core you have, weakest first. The old core goes
     * back where {@link #set} says. Returns the new core's id, or null for none.
     */
    public static String cycle(Module m) {
        if (cannotChange(m) != null) return m.core;
        List<String> choices = new ArrayList<>();
        choices.add(null);
        for (Modules.Core c : allowed(m)) {
            if (c.id.equals(m.core) || have(c.id) > 0) choices.add(c.id);
        }
        int at = choices.indexOf(m.core);
        String next = choices.get((at + 1) % choices.size());
        set(m, next);
        return next;
    }

    /**
     * Puts {@code id} in (null takes the core out). The old core, unless it was {@link #used}, goes back to the cargo, or to
     * the storage it just came from.
     */
    public static void set(Module m, String id) {
        GamePlayer p = GamePlayer.INSTANCE;
        if (m.core != null && !used(m)) {
            String old = m.core;
            p.giveBack(GamePlayer.here(m.coreFrom), () -> p.addCommodity(old, 1));
        }
        m.coreFrom = id == null ? null : p.pay(() -> {
            p.addCommodity(id, -1);
            return true;
        });
        m.core = id;
        m.coreDays = 0;
    }

    // ---- 1.4.0 (FZ-126): cores in labs burn out ----

    /** Its core has worked in a lab, so it can only be thrown out. */
    public static boolean used(Module m) {
        return m.core != null && m.coreDays > 0;
    }

    /** Whether the core in this module burns out: a lab's does, and a Nexus Relay's next to a lab. */
    public static boolean burns(Frame f, Module m) {
        if (m == null || m.type() == null || last()) return false;
        if (Modules.get().isLab(m.type()) || used(m)) return true;
        if (f == null || !Rares.SHARE_CORE.equals(m.type().rule)) return false;
        for (Module o : f.modules()) if (Modules.get().isLab(o.type()) && Grid.touching(f, m, o)) return true;
        return false;
    }

    /** Days of research a core lasts in a lab, with research (1.14.0, FZ-155) and the rules on it. */
    public static int labCoreDays() {
        return fromzero.RuleHooks.labCoreDays(Modules.get().labCoreDays
                + Math.round(fromzero.research.Research.bonus("labCoreDays")));
    }

    /** 1.14.0 (FZ-155): cores in labs never burn out: the last research of that line, or a rule. */
    public static boolean last() {
        return fromzero.RuleHooks.labCoresLast() || fromzero.research.Research.bonus("labCoresLast") > 0f;
    }

    /** Days of research until the core in this module burns out. */
    public static int daysLeft(Module m) {
        return Math.max(1, labCoreDays() - m.coreDays);
    }

    /** "62 days". */
    public static String days(int n) {
        return n + (n == 1 ? " day" : " days");
    }

    /**
     * One day of research: each core that worked in a lab is a day older, and leaves the module when it burns out. Returns
     * the ids of the cores that burned out, for {@link #burnedTexts}.
     */
    public static List<String> burn(List<Frame> frames) {
        List<String> out = new ArrayList<>();
        if (last() || fromzero.RuleHooks.noLabCores()) return out;
        for (Frame f : frames) {
            Set<Module> worked = new LinkedHashSet<>();
            for (Module m : f.modules()) {
                if (!Modules.get().isLab(m.type()) || Flotilla.effect(f, m, frames) <= 0f) continue;
                Module holder = Rares.coreHolder(f, m);
                if (holder != null) worked.add(holder);
            }
            for (Module m : worked) {
                m.coreDays++;
                if (m.coreDays < labCoreDays()) continue;
                out.add(m.core);
                m.core = null;
                m.coreDays = 0;
            }
        }
        return out;
    }

    /**
     * 1.4.1 (the author: "Just a notification "{} ai core has burned out" and it's auto-removed"): one line for each kind of
     * core, "Alpha AI core has burned out." or "3 Alpha AI cores have burned out."
     */
    public static List<String> burnedTexts(List<String> burned) {
        List<String> out = new ArrayList<>();
        for (String id : new LinkedHashSet<>(burned)) {
            int n = java.util.Collections.frequency(burned, id);
            String kind = name(id).replaceFirst(" Core$", "");
            out.add(n == 1 ? kind + " AI core has burned out." : n + " " + kind + " AI cores have burned out.");
        }
        return out;
    }

    /** "uses 15% less, makes 25% more" or "+100% research, up to +8 a day", for a module's core line. */
    public static String effectText(Modules.Type t, String id) {
        Modules.Core c = Modules.get().core(id);
        if (c == null || t == null) return "";
        // 0.26.0 (FZ-104): the Nexus Relay.
        if (Rares.SHARE_CORE.equals(t.rule)) return "works in every module next to it";
        Modules.Family f = Modules.get().family(t.family);
        if (f != null && Modules.RESEARCH.equals(f.effect)) {
            if (fromzero.RuleHooks.noLabCores()) return "doesn't do anything in a lab under your rules";
            return "+" + pct(c.research - 1f) + " research"
                    + (c.researchMax < Float.MAX_VALUE ? ", up to +" + Math.round(c.researchMax * fromzero.RuleHooks.research()) + " a day" : "");
        }
        // 0.17.0 (FZ-80): storage modules.
        if (Modules.get().isStorage(t)) {
            if (c.storage <= 0f) return "doesn't do anything here";
            String flat = c.storageFlat > 0f ? "+" + Math.round(c.storageFlat) + " room, then " : "";
            return flat + (c.storage >= 2f && c.storageFlat > 0f ? "doubles it" : "+" + pct(c.storage - 1f) + " room");
        }
        List<String> parts = new ArrayList<>();
        if (c.uses < 1f) parts.add(c.uses <= 0.5f ? "uses half the goods" : "uses " + pct(1f - c.uses) + " less goods");
        if (c.makes > 1f) parts.add("makes " + pct(c.makes - 1f) + " more");
        return String.join(", ", parts);
    }

    private static String pct(float share) {
        return Math.round(share * 100f) + "%";
    }
}
