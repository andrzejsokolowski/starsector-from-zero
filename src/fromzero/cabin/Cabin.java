package fromzero.cabin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.econ.CommoditySpecAPI;

import fromzero.Leader;
import fromzero.State;
import fromzero.flotilla.Workshop;
import oddiszcommons.furniture.Furniture;

/**
 * 0.9.0 (FZ-47, the author: "the quarters and upgrades for the quarters will be part of the leading captainship"): the
 * captain's cabin on the leader ship. Its slots come from the leader ship's tier; each holds one piece of furniture
 * from the shared furniture storage (OddiszCommons), one of each piece at most. Its effects work while the leader ship
 * is in the fleet.
 */
public final class Cabin {

    private Cabin() {
    }

    /**
     * 0.9.2: 3 at leader tier 0, one more per leader tier, plus what research adds. 0.25.1 (FZ-103): by the highest design
     * reached, so flying a smaller one again does not hide the pieces in the last slots.
     */
    public static int slots() {
        int tier = Math.max(Leader.tier(), fromzero.leader.Upgrade.top());
        return CabinDefs.get().slots(tier) + State.get().cabinExtraSlots();
    }

    /** The cabin's slots, "" for an empty one, sized to the slots there are now. */
    private static List<String> list() {
        List<String> c = State.get().cabin();
        int n = slots();
        while (c.size() < n) c.add("");
        return c;
    }

    /** The piece in a slot, or "" for an empty one. */
    public static String at(int slot) {
        List<String> c = list();
        if (slot < 0 || slot >= slots()) return "";
        String id = c.get(slot);
        return id == null ? "" : id;
    }

    /** Every piece in the cabin, in slot order. */
    public static List<String> placed() {
        List<String> out = new ArrayList<>();
        int n = slots();
        List<String> c = State.get().cabin();
        for (int i = 0; i < Math.min(n, c.size()); i++) {
            String id = c.get(i);
            if (id != null && !id.isEmpty()) out.add(id);
        }
        return out;
    }

    public static boolean has(String id) {
        return id != null && placed().contains(id);
    }

    /**
     * True while the leader ship is in the player's fleet: only then does the cabin do anything. 0.21.0 (FZ-96): never
     * while the leader ship is turned off in LunaLib.
     */
    public static boolean working() {
        return fromzero.Settings.shipHalf() && fromzero.RuleHooks.furniture() > 0f && Leader.inFleet() != null;
    }

    /** A piece can go in the cabin: it is shared furniture and does something here. */
    public static boolean fits(String id) {
        return Furniture.isPiece(id) && CabinDefs.get().def(id) != null;
    }

    /** Pieces in the storage that can go in the cabin, with their counts, in the shared list's order. */
    public static Map<String, Integer> storage() {
        Map<String, Integer> all = Furniture.storage();
        all.keySet().removeIf(id -> !fits(id));
        return all;
    }

    /**
     * Puts a piece in a slot: from the storage, or moved from another slot (the two swap). A piece already in the slot
     * goes back to the storage. False when it can't be done.
     */
    public static boolean place(String id, int slot) {
        if (!fits(id) || slot < 0 || slot >= slots()) return false;
        List<String> c = list();
        int from = c.subList(0, slots()).indexOf(id);
        if (from == slot) return false;
        if (from >= 0) {
            c.set(from, at(slot));
            c.set(slot, id);
        } else {
            if (!Furniture.take(id)) return false;
            String old = at(slot);
            c.set(slot, id);
            if (!old.isEmpty()) Furniture.store(old, 1);
        }
        changed();
        return true;
    }

    /** Takes the piece in a slot back to the storage. */
    public static boolean remove(int slot) {
        String id = at(slot);
        if (id.isEmpty()) return false;
        list().set(slot, "");
        Furniture.store(id, 1);
        changed();
        return true;
    }

    /** The first empty slot, or -1. */
    public static int firstEmpty() {
        for (int i = 0; i < slots(); i++) if (at(i).isEmpty()) return i;
        return -1;
    }

    /** On load: a piece past the last slot, or one no mod lists any more, goes back to the storage. */
    public static void tidy() {
        List<String> c = State.get().cabin();
        int n = slots();
        for (int i = 0; i < c.size(); i++) {
            String id = c.get(i);
            if (id == null || id.isEmpty()) continue;
            if (i >= n || !fits(id)) {
                c.set(i, "");
                Furniture.store(id, 1);
            }
        }
        while (c.size() > n && "".equals(c.get(c.size() - 1))) c.remove(c.size() - 1);
    }

    /** After a change: the fleet syncs (ship and leader effects) and the fleet effects are set again. */
    static void changed() {
        Workshop.refreshFleet();
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet != null) CabinEffects.applyFleet(fleet, CabinEffects.now(fleet));
    }

    // ---- Text ----

    /** Commodity and faction names from the game. */
    static final CabinDefs.Names NAMES = new CabinDefs.Names() {
        @Override
        public String commodity(String id) {
            try {
                CommoditySpecAPI spec = Global.getSettings().getCommoditySpec(id);
                if (spec != null) return spec.getName();
            } catch (RuntimeException ignored) {
                // Not a commodity: the id is shown.
            }
            return id;
        }

        @Override
        public String faction(String id) {
            try {
                com.fs.starfarer.api.campaign.FactionAPI f = Global.getSector().getFaction(id);
                if (f != null) return f.getDisplayName();
            } catch (RuntimeException ignored) {
                // No such faction: the id is shown.
            }
            return id;
        }
    };

    /** 0.9.1: the furniture tier (research raises it) and how strong furniture is at it (tier 1 is 1.0). */
    public static int tier() {
        try {
            return State.get().cabinTier();
        } catch (RuntimeException e) {
            return 1;
        }
    }

    /**
     * 0.17.0 (FZ-79, the author: "Instead of "your stuff works at X power", do "Your stuff works at +X% power""): the
     * first tier's power (100% since 1.6.0) plus every finished node's cabinPower (+50%, +50%, +100%, +100%, +200%), so
     * no node needs another first. (cabinTier from older research still counts when it is higher.)
     */
    public static float power() {
        float added = 0f;
        try {
            added = fromzero.research.Research.bonus("cabinPower");
        } catch (RuntimeException e) {
            added = 0f;
        }
        return Math.max(CabinDefs.get().power(tier()), CabinDefs.get().power(1) + added);
    }

    /** What a piece does in the cabin, one line per effect at today's power; empty when it does nothing here. */
    public static List<String> lines(String id) {
        List<String> out = new ArrayList<>();
        CabinDefs.Def d = CabinDefs.get().def(id);
        if (d == null) return out;
        float p = power();
        for (CabinDefs.Effect e : d.effects) out.add(CabinDefs.line(e, d.when, p, NAMES));
        return out;
    }

    /** The piece's kind as a word (Bed, Wall...), or "". */
    public static String kindName(String id) {
        Furniture.Piece p = Furniture.get(id);
        if (p == null) return "";
        String name = CabinDefs.get().kindNames.get(p.kind);
        return name == null ? "" : name;
    }
}
