package fromzero.frames;

import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;

/**
 * 0.19.0 (FZ-91, the author: "we can make a new "Fratcal fragment" commodity for omega ships"): Fractal Fragments, what a
 * tier VII frame is ordered with. They go into the next loot screen, research or not, so a Tesseract killed early still
 * counts. Kept for the battle only: a new game load starts from none.
 * <p>
 * 0.19.1 (FZ-91 Changes, the author: "give the player X amount per tesseract (or any other modded omega-like ships) ...
 * jaydee piracy has the penrose, which is a bigger teseract - IT should drop more ... Pretty much every ship that has that
 * type should award the omega credits"): every Omega-type ship destroyed or disabled, whoever flies it, gives its fleet
 * points divided by frames.json fragments.perFleetPoints (Tesseract 40 points: 27). Omega-type: a hull tag in
 * fragments.tags (the base game and its modded kin tag them omega), a base hull id in fragments.hulls (Jaydee's Penrose has
 * no omega tag), or a fleet of a faction in fragments.factions.
 */
public final class Fragments {

    private static int pending;

    private Fragments() {
    }

    /** Fragments for a ship of these fleet points: at least 1, at most fragments.max. */
    public static int amount(float fleetPoints) {
        Catalog c = Catalog.get();
        if (c.fragmentsPerFleetPoints <= 0f) return 0;
        int n = Math.round(fleetPoints / c.fragmentsPerFleetPoints);
        return Math.max(1, Math.min(c.fragmentsMax, n));
    }

    /** Whether a hull (tags, base hull id) or the faction flying it counts as Omega. */
    public static boolean omegaType(java.util.Collection<String> hullTags, String baseHullId, String faction) {
        Catalog c = Catalog.get();
        if (hullTags != null) for (String t : c.fragmentTags) if (hullTags.contains(t)) return true;
        if (baseHullId != null && c.fragmentHulls.contains(baseHullId)) return true;
        return faction != null && c.fragmentFactions.contains(faction);
    }

    /** A ship destroyed or disabled in a battle the player fought, of a fleet of this faction. */
    public static void killed(FleetMemberAPI m, String faction) {
        if (m == null || m.getHullSpec() == null) return;
        // 0.25.1 (FZ-103): the leader ship's line and the frames both cost them; with both halves off nothing does.
        if (!fromzero.Settings.shipHalf() && !fromzero.Settings.logisticsHalf()) return;
        if (!omegaType(m.getHullSpec().getTags(), m.getHullSpec().getBaseHullId(), faction)) return;
        pending += amount(m.getHullSpec().getFleetPoints());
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
