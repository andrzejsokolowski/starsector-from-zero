package fromzero.flotilla;

import java.util.ArrayList;
import java.util.List;

import fromzero.frames.Frame;
import fromzero.req.GamePlayer;

/**
 * 0.27.0 (FZ-110, the author: "make it stronger ... the upgrades like AI cores, colony items"): a production or gathering
 * module can hold the colony item the base game's industry of its kind takes (a Refinery the Catalytic Core), once a node
 * with the {@code colonyItems} bonus is done. A frame is to it what a colony is there: the item works for every module of
 * its kind on the frame, and two of them no more than the better one. Kinds and amounts: modules.json "colonyItems".
 */
public final class ColonyItems {

    private ColonyItems() {
    }

    public static boolean on() {
        return fromzero.research.Research.bonus("colonyItems") > 0f;
    }

    /** The items a module of this type can hold, weakest first. */
    public static List<Modules.ColonyItem> choices(Modules.Type t) {
        List<Modules.ColonyItem> out = new ArrayList<>();
        if (t != null) for (Modules.ColonyItem c : Modules.get().colonyItems) if (c.families.contains(t.family)) out.add(c);
        return out;
    }

    public static boolean takes(Modules.Type t) {
        return !choices(t).isEmpty();
    }

    /** The item that works for this module: the best one of its kind on its frame, or null. */
    public static Modules.ColonyItem working(Frame f, Module m) {
        if (f == null || m == null || m.type() == null) return null;
        Modules.ColonyItem best = null;
        for (Module o : f.modules()) {
            Modules.ColonyItem c = Modules.get().colonyItem(o.item);
            if (c != null && c.families.contains(m.type().family) && (best == null || c.makes > best.makes)) best = c;
        }
        return best;
    }

    /** What the working item multiplies the module's output by (1 with none). */
    public static float makes(Frame f, Module m) {
        Modules.ColonyItem c = working(f, m);
        return c == null ? 1f : c.makes;
    }

    public static String name(String id) {
        return GamePlayer.INSTANCE.itemName(id);
    }

    /** Why the item button does nothing for this module, or null when it can change its item. */
    public static String cannotChange(Module m) {
        if (m.item != null) return null;
        for (Modules.ColonyItem c : choices(m.type())) if (GamePlayer.INSTANCE.items(c.id) > 0) return null;
        return "You don't have one " + GamePlayer.where() + ".";
    }

    /** The next choice after the module's item: none, then each one you have. Returns the new item's id, or null. */
    public static String cycle(Module m) {
        if (cannotChange(m) != null) return m.item;
        List<String> ids = new ArrayList<>();
        ids.add(null);
        for (Modules.ColonyItem c : choices(m.type())) {
            if (c.id.equals(m.item) || GamePlayer.INSTANCE.items(c.id) > 0) ids.add(c.id);
        }
        String next = ids.get((ids.indexOf(m.item) + 1) % ids.size());
        set(m, next);
        return next;
    }

    /** Puts {@code id} in (null takes the item out); the old one goes back to the cargo, or to the storage it just came from. */
    public static void set(Module m, String id) {
        GamePlayer p = GamePlayer.INSTANCE;
        if (m.item != null) {
            String old = m.item;
            p.giveBack(GamePlayer.here(m.itemFrom), () -> p.addItems(old, 1));
        }
        m.itemFrom = id == null ? null : p.pay(() -> {
            p.addItems(id, -1);
            return true;
        });
        m.item = id;
    }

    /** "+10% for every Refinery on this frame". */
    public static String effectText(Modules.ColonyItem c, Modules.Type t) {
        Modules.Family f = t == null ? null : Modules.get().family(t.family);
        return "+" + percent(c) + "% for every " + (f == null ? "module" : f.name) + " on this frame";
    }

    /** "Hydroponics and Organics Farm +10%: Soil Nanites": which module takes the item and what it gives (1.6.0, FZ-131). */
    public static String line(Modules.ColonyItem c, String name) {
        List<String> kinds = new ArrayList<>();
        for (String id : c.families) kinds.add(Modules.get().family(id).name);
        return String.join(" and ", kinds) + " +" + percent(c) + "%: " + name;
    }

    private static int percent(Modules.ColonyItem c) {
        return Math.round((c.makes - 1f) * 100f);
    }
}
