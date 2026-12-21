package fromzero.research;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.characters.AbilityPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Abilities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.Submarkets;
import com.fs.starfarer.api.util.Misc;

import fromzero.flotilla.Module;
import fromzero.frames.Frame;
import fromzero.frames.Frames;

/**
 * 0.24.0 (FZ-100, the author's pick of 2026-12-21): research effects that are rules rather than numbers. Each reads a
 * research bonus stat (research.json): above 0 means the node is done.
 * <ul>
 * <li>{@code silentHulls} (Threat): while Go Dark is on, the frames add no sensor profile ({@code FleetRules}).</li>
 * <li>{@code silentDrive} (Shrouded): Go Dark moves the fleet at half its ships' burn, so the ships get twice the drive
 * bubble's burn while it is on: the fleet still counts as slow-moving and keeps the bubble's full burn.</li>
 * <li>{@code phaseHolds} (Omega): in hyperspace the modules weigh nothing for the drive bubble.</li>
 * <li>{@code remoteTrade} (Threat, light-years): once a week the Trading Posts sell at the nearest market in range without
 * docking, at the docked price; {@code hostileTrade} (Shrouded) lets them sell at hostile markets.</li>
 * <li>{@code grown} (Shrouded, a share a month): a module gains output for every month it stays on its frame, up to
 * {@link #GROWN_MAX}; moving it starts over.</li>
 * </ul>
 */
public final class Perks {

    private Perks() {
    }

    /** Grown modules: the most a module can gain. */
    public static final float GROWN_MAX = 0.2f;

    public static boolean on(String stat) {
        return Research.bonus(stat) > 0f;
    }

    public static boolean goDark(CampaignFleetAPI fleet) {
        if (fleet == null) return false;
        AbilityPlugin a = fleet.getAbility(Abilities.GO_DARK);
        return a != null && a.isActive();
    }

    public static boolean hyperspace(CampaignFleetAPI fleet) {
        return fleet != null && fleet.getContainingLocation() != null && fleet.getContainingLocation().isHyperspace();
    }

    private static CampaignFleetAPI player() {
        return Global.getSector() == null ? null : Global.getSector().getPlayerFleet();
    }

    /** Silent hulls: no frame profile now. */
    public static boolean silentNow() {
        return on("silentHulls") && goDark(player());
    }

    /** Silent drive: twice the burn on the ships now. */
    public static boolean silentDriveNow() {
        return on("silentDrive") && goDark(player());
    }

    /** Phase holds: weightless modules now. */
    public static boolean phaseNow() {
        return on("phaseHolds") && hyperspace(player());
    }

    /** Grown modules: what this module has gained (0 without the node). */
    public static float grown(Module m) {
        if (m == null || m.months <= 0) return 0f;
        float per = Research.bonus("grown");
        return per <= 0f ? 0f : Math.min(GROWN_MAX, m.months * per);
    }

    private static Boolean lastDark;
    private static Boolean lastHyper;

    /** Twice a second: the fleet's numbers follow Go Dark and hyperspace at once when a node reads them. */
    public static void watch() {
        CampaignFleetAPI fleet = player();
        if (fleet == null) return;
        boolean dark = goDark(fleet);
        boolean hyper = hyperspace(fleet);
        boolean changed = (lastDark != null && lastDark != dark && (on("silentHulls") || on("silentDrive")))
                || (lastHyper != null && lastHyper != hyper && on("phaseHolds"));
        lastDark = dark;
        lastHyper = hyper;
        if (changed) fromzero.flotilla.Workshop.refreshFleet();
    }

    /** Each month: every module on a frame has been aboard one month longer. */
    public static void monthly() {
        for (Frame f : Frames.owned()) for (Module m : f.modules()) m.months++;
    }

    /** Each day: on the 7th, 14th, 21st and 28th the couriers sell. */
    public static void daily() {
        if (!on("remoteTrade") || Global.getSector().getClock().getDay() % 7 != 0) return;
        MarketAPI m = courierMarket();
        if (m != null) fromzero.flotilla.Stores.courierSale(m);
    }

    /** The nearest market the couriers reach: in range, with an open market, not hostile unless Ghost brokers. */
    public static MarketAPI courierMarket() {
        CampaignFleetAPI fleet = player();
        if (fleet == null || fromzero.flotilla.Stores.sellLeft() < 1f) return null;
        float range = Research.bonus("remoteTrade");
        boolean hostileOk = on("hostileTrade");
        MarketAPI best = null;
        float bestLy = Float.MAX_VALUE;
        for (MarketAPI m : Global.getSector().getEconomy().getMarketsCopy()) {
            if (m.isHidden() || m.isPlanetConditionMarketOnly() || m.getPrimaryEntity() == null) continue;
            if (m.getSubmarket(Submarkets.SUBMARKET_OPEN) == null) continue;
            if (!hostileOk && m.getFaction() != null && m.getFaction().isHostileTo(Factions.PLAYER)) continue;
            float ly = Misc.getDistanceLY(fleet.getLocationInHyperspace(), m.getPrimaryEntity().getLocationInHyperspace());
            if (ly > range || ly >= bestLy) continue;
            best = m;
            bestLy = ly;
        }
        return best;
    }
}
