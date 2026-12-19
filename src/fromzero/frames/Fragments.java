package fromzero.frames;

import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;

/**
 * 0.19.0 (FZ-91, the author: "we can make a new "Fratcal fragment" commodity for omega ships"): Fractal Fragments, what a
 * tier VII frame is ordered with. Every Omega ship destroyed or disabled in a battle adds its hull size's count (frames.json
 * fragments); they go into the next loot screen, research or not, so a Tesseract killed early still counts. Kept for the
 * battle only: a new game load starts from none.
 */
public final class Fragments {

    private static int pending;

    private Fragments() {
    }

    /** An Omega ship destroyed or disabled in a battle the player fought. */
    public static void killed(FleetMemberAPI m) {
        if (m == null || m.getHullSpec() == null) return;
        // A hull of its own first (the Tesseract is a cruiser in the base game, but drops like the capital it is), then by
        // hull size.
        String hull = m.getHullSpec().getBaseHullId();
        Integer n = hull == null ? null : Catalog.get().fragments.get(hull);
        if (n == null) {
            ShipAPI.HullSize size = m.getHullSpec().getHullSize();
            n = size == null ? null : Catalog.get().fragments.get(size.name());
        }
        if (n != null && n > 0) pending += n;
    }

    /** Puts the fragments won since the last loot screen into this one. */
    public static void intoLoot(CargoAPI loot) {
        if (loot == null || pending <= 0) return;
        loot.addCommodity(Catalog.FRAGMENT, pending);
        pending = 0;
    }

    /** For the runtime check: how many are waiting. */
    public static int pending() {
        return pending;
    }

    public static void clear() {
        pending = 0;
    }
}
