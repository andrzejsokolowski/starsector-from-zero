package fromzero.flotilla;

import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoAPI;

import fromzero.research.Research;
import fromzero.research.ResearchDefs;

/**
 * 0.12.0 (FZ-67, the author: AI cores go into labs and production modules "the same way vanilla industries work in
 * colonies"; put in from cargo and given back when taken out). One core per module. A core can be used once a research
 * node names it: Gamma in high tech, Beta in Remnant, Alpha in Threat, Omega in Omega (only with Omega Core Everywhere).
 */
public final class Cores {

    private Cores() {
    }

    private static CargoAPI cargo() {
        return Global.getSector().getPlayerFleet().getCargo();
    }

    /** Cores research allows now, in the file's order (weakest first). */
    public static List<Modules.Core> allowed() {
        List<Modules.Core> out = new ArrayList<>();
        for (Modules.Core c : Modules.get().cores) if (Research.coreAllowed(c.id)) out.add(c);
        return out;
    }

    public static int inCargo(String id) {
        return (int) Math.floor(cargo().getCommodityQuantity(id));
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
        if (!Modules.get().takesCore(m.type())) return "Only labs and production modules take an AI core.";
        if (m.core != null) return null;
        List<Modules.Core> ok = allowed();
        if (ok.isEmpty()) {
            Modules.Core first = Modules.get().cores.isEmpty() ? null : Modules.get().cores.get(0);
            ResearchDefs.Node n = first == null ? null : Research.coreNode(first.id);
            return n == null ? "No AI core can be used yet." : "Research " + n.name + " first.";
        }
        for (Modules.Core c : ok) if (inCargo(c.id) > 0) return null;
        return "No AI core you can use is in your cargo.";
    }

    /**
     * The next choice after the module's core: no core, then each allowed core in your cargo, weakest first. The old core
     * goes back to the cargo. Returns the new core's id, or null for none.
     */
    public static String cycle(Module m) {
        if (cannotChange(m) != null) return m.core;
        List<String> choices = new ArrayList<>();
        choices.add(null);
        for (Modules.Core c : allowed()) {
            if (c.id.equals(m.core) || inCargo(c.id) > 0) choices.add(c.id);
        }
        int at = choices.indexOf(m.core);
        String next = choices.get((at + 1) % choices.size());
        set(m, next);
        return next;
    }

    /** Puts {@code id} in (null takes the core out); the old core goes back to the cargo. */
    public static void set(Module m, String id) {
        if (m.core != null) cargo().addCommodity(m.core, 1);
        if (id != null) cargo().removeCommodity(id, 1);
        m.core = id;
    }

    /** "uses 15% less, makes 25% more" or "+35% research", for a module's core line. */
    public static String effectText(Modules.Type t, String id) {
        Modules.Core c = Modules.get().core(id);
        if (c == null || t == null) return "";
        Modules.Family f = Modules.get().family(t.family);
        if (f != null && Modules.RESEARCH.equals(f.effect)) return "+" + pct(c.research - 1f) + " research";
        List<String> parts = new ArrayList<>();
        if (c.uses < 1f) parts.add(c.uses <= 0.5f ? "uses half" : "uses " + pct(1f - c.uses) + " less");
        if (c.makes > 1f) parts.add(c.makes >= 2f ? "makes twice as much" : "makes " + pct(c.makes - 1f) + " more");
        return String.join(", ", parts);
    }

    private static String pct(float share) {
        return Math.round(share * 100f) + "%";
    }
}
