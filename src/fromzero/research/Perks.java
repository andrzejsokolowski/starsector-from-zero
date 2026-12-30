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
 * <li>{@code silentHulls} (Threat): while Go Dark is on, only ships count for the sensor profile ({@code FleetRules}).</li>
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
    private static Boolean lastStill;

    /**
     * Twice a second: the fleet's numbers follow Go Dark, hyperspace and standing still at once when a node reads them, and
     * Overflow holds opens the room the cargo needs.
     */
    public static void watch() {
        CampaignFleetAPI fleet = player();
        if (fleet == null) return;
        boolean dark = goDark(fleet);
        boolean hyper = hyperspace(fleet);
        boolean stopped = still(fleet);
        boolean changed = (lastDark != null && lastDark != dark && (on("silentHulls") || on("silentDrive")))
                || (lastHyper != null && lastHyper != hyper && on("phaseHolds"))
                || (lastStill != null && lastStill != stopped && on("sentries"));
        lastDark = dark;
        lastHyper = hyper;
        lastStill = stopped;
        float room = overflowNeeded(fleet);
        if (Math.abs(room - overflowRoom) > 0.5f) {
            overflowRoom = room;
            changed = true;
        }
        if (changed) fromzero.flotilla.Workshop.refreshFleet();
    }

    /** Each month: every module on a frame has been aboard one month longer; every 6th month, Officer school. */
    public static void monthly() {
        for (Frame f : Frames.owned()) for (Module m : f.modules()) m.months++;
        com.fs.starfarer.api.campaign.CampaignClockAPI clock = Global.getSector().getClock();
        if (on("officerSchool") && (clock.getCycle() * 12 + clock.getMonth()) % 6 == 0) {
            java.util.List<String> raised = officerSchool(fromzero.captains.Captains.hired());
            if (!raised.isEmpty() && Global.getSector().getCampaignUI() != null) {
                Global.getSector().getCampaignUI().addMessage("Officer school improved your captains' skills. " + String.join(" ", raised));
            }
        }
    }

    // ---- 0.25.0 (FZ-101, the author's midgame pick of 2026-12-21) ----

    /** Officer school: the most a captain's worst skill is raised to (A; C before 0.27.0, FZ-110). */
    public static final int SCHOOL_MAX = 5;

    /**
     * Officer school: each captain's worst skill goes up one grade, up to A. Returns "Name now has B in Piloting." for each raised.
     */
    public static java.util.List<String> officerSchool(java.util.List<fromzero.captains.Captain> captains) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (fromzero.captains.Captain c : captains) {
            int low = Math.min(c.piloting, Math.min(c.operations, c.charisma));
            if (low >= SCHOOL_MAX) continue;
            fromzero.captains.CaptainDefs defs = fromzero.captains.CaptainDefs.get();
            int next = defs.settle(low + 1);
            String skill;
            if (c.piloting == low) {
                c.piloting = next;
                skill = "Piloting";
            } else if (c.operations == low) {
                c.operations = next;
                skill = "Operations";
            } else {
                c.charisma = next;
                skill = "Charisma";
            }
            out.add(c.name() + " now has " + defs.letter(next) + " in " + skill + ".");
        }
        return out;
    }

    /**
     * The crew a module needs for full strength: Drone-assisted crews one less, 0.27.0 (FZ-110) Substrate hands half for
     * production modules first; at least 1.
     */
    public static int crewNeeded(fromzero.flotilla.Modules.Type t) {
        if (t == null || t.crew <= 0) return 0;
        if (t.crew == 1) return fromzero.RuleHooks.crew(1);
        int n = t.crew;
        if (on("worksCrew") && fromzero.flotilla.Modules.get().produces(t)) n = (n + 1) / 2;
        if (on("droneCrews")) n--;
        return fromzero.RuleHooks.crew(Math.max(1, n));
    }

    /** 0.27.0 (FZ-110), Production lines: the most the other production modules on a frame add. */
    public static final float LINES_MAX = 0.1f;

    /** What research adds to this production module's speed: Two shifts and Production lines (0 for other modules). */
    public static float works(Frame f, Module m) {
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.get();
        if (m == null || !mods.produces(m.type())) return 0f;
        float b = Research.bonus("works");
        float each = Research.bonus("worksLines");
        if (each > 0f && f != null) {
            int others = 0;
            for (Module o : f.modules()) if (o != m && mods.produces(o.type())) others++;
            b += Math.min(LINES_MAX, others * each);
        }
        return b;
    }

    /**
     * Fractal works: the production module that works twice as fast, or null: the biggest one of the whole fleet (0.27.2,
     * FZ-110; every one in 0.27.0, one a frame in 0.27.1). Of two as big, one that works goes before one that stands still.
     */
    public static Module fractal(java.util.List<Frame> frames) {
        if (frames == null || !on("worksTwice")) return null;
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.get();
        Module best = null;
        float bestWorks = 0f;
        for (Frame f : frames) {
            for (Module m : f.modules()) {
                if (!mods.produces(m.type())) continue;
                int bigger = best == null ? 1 : Integer.compare(m.type().size(), best.type().size());
                if (bigger < 0 || bigger == 0 && bestWorks > 0f) continue;
                float works = fromzero.flotilla.Flotilla.strength(f, m);
                if (bigger > 0 || works > 0f) {
                    best = m;
                    bestWorks = works;
                }
            }
        }
        return best;
    }

    /**
     * Autonomous decks: the module of this frame that works with no crew (the one needing the most), or null. 0.25.1
     * (FZ-103): between two that need the same, the one with fewer crew aboard, so adding a module strands nobody.
     */
    public static Module autonomousIn(Frame f) {
        if (f == null || !on("autonomous")) return null;
        Module best = null;
        for (Module m : f.modules()) {
            fromzero.flotilla.Modules.Type t = m.type();
            // 0.26.0 (FZ-104): a module a Swarm Nest already runs leaves the place to another one. 0.27.0: a foreman's too.
            if (t == null || t.crew <= 0 || nested(f, m) || fromzero.yard.Foremen.runner(m) != null) continue;
            if (best == null || t.crew > best.type().crew
                    || (t.crew == best.type().crew && m.assigned < best.assigned)) best = m;
        }
        return best;
    }

    /**
     * Works with no crew on its frame: Autonomous decks, since 0.26.0 (FZ-104) a Swarm Nest next to it, since 0.27.0
     * (FZ-113) a foreman running it.
     */
    public static boolean autonomous(Module m) {
        return unmanned(frameOf(m), m);
    }

    /** The same for a module of this frame. */
    public static boolean unmanned(Frame f, Module m) {
        return f != null && m != null && unmanned(f, m, autonomousIn(f));
    }

    /** The same with the frame's {@link #autonomousIn} already known. */
    public static boolean unmanned(Frame f, Module m, Module auto) {
        return f != null && m != null && (auto == m || fromzero.yard.Foremen.runner(m) != null || nested(f, m));
    }

    private static boolean nested(Frame f, Module m) {
        return fromzero.flotilla.Rares.touches(f, m, fromzero.flotilla.Rares.CREWLESS);
    }

    /** The owned frame a module sits on; null when it is on none, or no game is running. */
    public static Frame frameOf(Module m) {
        if (m == null || Global.getSector() == null) return null;
        for (Frame f : Frames.owned()) if (f.modules().contains(m)) return f;
        return null;
    }

    /** Machine discipline: no mutinies while a lab or production module (not a storage one) holds an AI core. */
    public static boolean disciplined(java.util.List<Frame> frames) {
        if (!on("discipline")) return false;
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.get();
        for (Frame f : frames) {
            for (Module m : f.modules()) {
                if (m.core != null && m.type() != null && mods.takesCore(m.type()) && !mods.isStorage(m.type())) return true;
            }
        }
        return false;
    }

    /**
     * Core recovery: chances for one Remnant ship of a frigate's size; bigger ships multiply them (see sizeFactor). 0.27.0
     * (FZ-110): 15%, 3% and 0.5% (25%, 6% and 1.5% before: a big Remnant fight gave an alpha core almost every time).
     */
    public static final float CORE_GAMMA = 0.15f;
    public static final float CORE_BETA = 0.03f;
    public static final float CORE_ALPHA = 0.005f;
    private static final java.util.Map<String, Integer> pendingCores = new java.util.LinkedHashMap<>();

    /** 0.25.1 (FZ-103): on every load, so nothing from another save's last battle is left over. */
    public static void clear() {
        pendingCores.clear();
        lastDark = null;
        lastHyper = null;
        lastStill = null;
        overflowRoom = 0f;
    }

    public static float sizeFactor(com.fs.starfarer.api.combat.ShipAPI.HullSize size) {
        if (size == null) return 1f;
        switch (size) {
            case DESTROYER: return 1.5f;
            case CRUISER: return 2f;
            case CAPITAL_SHIP: return 3f;
            default: return 1f;
        }
    }

    /** Core recovery: the core one Remnant ship gives, or null; {@code roll} is 0 to 1. */
    public static String recoveredCore(float roll, float size) {
        if (roll < CORE_ALPHA * size) return com.fs.starfarer.api.impl.campaign.ids.Commodities.ALPHA_CORE;
        if (roll < (CORE_ALPHA + CORE_BETA) * size) return com.fs.starfarer.api.impl.campaign.ids.Commodities.BETA_CORE;
        if (roll < (CORE_ALPHA + CORE_BETA + CORE_GAMMA) * size) {
            return com.fs.starfarer.api.impl.campaign.ids.Commodities.GAMMA_CORE;
        }
        return null;
    }

    /** A ship destroyed or disabled in a battle the player fought (Feats): Remnant ones may leave an AI core. */
    public static void killed(com.fs.starfarer.api.fleet.FleetMemberAPI m, String faction) {
        if (m == null || m.getHullSpec() == null || !"remnant".equals(faction) || !on("coreRecovery")) return;
        // 0.25.1 (FZ-103): the Salvage Bays do nothing while Frames and logistics is off.
        if (!fromzero.Settings.logisticsHalf()) return;
        // 1.13.3: the roll first: most ships leave nothing, and the fleet need not be added up for them.
        String core = recoveredCore(new java.util.Random().nextFloat(), sizeFactor(m.getHullSpec().getHullSize()));
        if (core == null || fromzero.flotilla.Flotilla.totals(Frames.owned()).salvage <= 0f) return;
        pendingCores.merge(core, 1, Integer::sum);
    }

    /** Puts the recovered cores into the loot screen. */
    public static void coresIntoLoot(com.fs.starfarer.api.campaign.CargoAPI loot) {
        if (loot == null || pendingCores.isEmpty()) return;
        for (java.util.Map.Entry<String, Integer> e : pendingCores.entrySet()) loot.addCommodity(e.getKey(), e.getValue());
        pendingCores.clear();
    }

    public static java.util.Map<String, Integer> pendingCores() {
        return pendingCores;
    }

    /** Swarm sentries: the fleet is not moving. */
    public static boolean still(CampaignFleetAPI fleet) {
        return fleet != null && fleet.getVelocity() != null && fleet.getVelocity().length() < 1f;
    }

    /** Swarm sentries: no frame profile now. */
    public static boolean sentryNow() {
        return on("sentries") && still(player());
    }

    /**
     * Overflow holds: the room opened for cargo over the capacity, up to {@code allowance} of it. 0.27.0 (FZ-110): real
     * room, so the game neither slows the fleet nor takes extra supplies for it; before, only the slowdown was undone.
     */
    public static float overflowRoom(float used, float capacity, float allowance) {
        if (allowance <= 0f || capacity <= 0f) return 0f;
        return (float) Math.ceil(Math.max(0f, Math.min(used - capacity, capacity * allowance)));
    }

    private static float overflowRoom;

    /** The room open now (FleetRules adds it to the ship that carries the frames' cargo). */
    public static float overflowRoom() {
        return on("overflow") ? overflowRoom : 0f;
    }

    private static float overflowNeeded(CampaignFleetAPI fleet) {
        com.fs.starfarer.api.campaign.CargoAPI c = fleet.getCargo();
        return overflowRoom(c.getSpaceUsed(), c.getMaxCapacity() - overflowRoom(), Research.bonus("overflow"));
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
