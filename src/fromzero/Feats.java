package fromzero;

import java.util.LinkedHashMap;
import java.util.Map;

import org.apache.log4j.Logger;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCampaignEventListener;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.EngagementResultForFleetAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.listeners.SurveyPlanetListener;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;

/**
 * Counts what the player has done, for requirements such as "visit 25 star systems" or "destroy a Remnant capital
 * ship". Counts only go up. Star systems come from the game (a system the fleet has been in); surveys, battles and
 * kills are counted from the moment From Zero runs.
 */
public final class Feats {

    public static final String SYSTEMS = "systems";
    public static final String SURVEYS = "surveys";
    public static final String BATTLES = "battles";
    public static final String KILLS = "kills";
    public static final String REMNANT_CAPITALS = "remnant_capitals";
    public static final String THREAT = "threat";
    public static final String OMEGA = "omega";
    public static final String TESSERACT = "tesseract";
    public static final String DWELLER = "dweller";
    /** 0.21.3 (FZ-41 Changes 2): single hulls the leader line asks for by name. */
    public static final String REMNANT_NEXUS = "remnant_nexus";
    public static final String THREAT_FABRICATORS = "threat_fabricators";
    public static final String DWELLER_MAWS = "dweller_maws";

    private static final Map<String, String> NAMES = new LinkedHashMap<>();

    static {
        NAMES.put(SYSTEMS, "Star systems visited");
        NAMES.put(SURVEYS, "Planets surveyed");
        NAMES.put(BATTLES, "Battles won");
        NAMES.put(KILLS, "Ships destroyed");
        NAMES.put(REMNANT_CAPITALS, "Remnant capital ships destroyed");
        NAMES.put(THREAT, "Threat ships destroyed");
        NAMES.put(OMEGA, "Omega ships destroyed");
        NAMES.put(TESSERACT, "Tesseracts destroyed");
        NAMES.put(DWELLER, "Shrouded Dweller ships destroyed");
        NAMES.put(REMNANT_NEXUS, "Remnant Nexuses destroyed");
        NAMES.put(THREAT_FABRICATORS, "Threat Fabricator Units destroyed");
        NAMES.put(DWELLER_MAWS, "Dweller Maws destroyed");
    }

    /** Plain log4j, so the runtime check can load this class without a game. */
    private static final Logger LOG = Logger.getLogger(Feats.class);

    private Feats() {
    }

    public static boolean isKey(String key) {
        return NAMES.containsKey(key);
    }

    public static String name(String key) {
        String n = NAMES.get(key);
        return n == null ? key : n;
    }

    public static Iterable<String> keys() {
        return NAMES.keySet();
    }

    public static long get(String key) {
        Long v = State.get().feats().get(key);
        return v == null ? 0L : v;
    }

    public static void add(String key, long n) {
        if (n <= 0) return;
        Map<String, Long> f = State.get().feats();
        Long old = f.get(key);
        f.put(key, (old == null ? 0L : old) + n);
    }

    public static void atLeast(String key, long n) {
        Map<String, Long> f = State.get().feats();
        Long old = f.get(key);
        if (old == null || n > old) f.put(key, n);
    }

    /** Called on load and every day: counts that come from the game. */
    public static void scan() {
        int systems = 0;
        for (StarSystemAPI s : Global.getSector().getStarSystems()) {
            // Not isEnteredByPlayer: a new game sets that on every system with a market.
            if (s.getLastPlayerVisitTimestamp() != 0L) systems++;
        }
        atLeast(SYSTEMS, systems);
    }

    public static void install() {
        Global.getSector().addTransientListener(new Battles());
        Global.getSector().getListenerManager().addListener(new Surveys(), true);
        scan();
    }

    private static final class Surveys implements SurveyPlanetListener {
        @Override
        public void reportPlayerSurveyedPlanet(PlanetAPI planet) {
            add(SURVEYS, 1);
        }
    }

    private static final class Battles extends BaseCampaignEventListener {
        Battles() {
            super(false);
        }

        @Override
        public void reportPlayerEngagement(EngagementResultAPI result) {
            try {
                EngagementResultForFleetAPI enemy = result.getWinnerResult().isPlayer() ? result.getLoserResult()
                        : result.getWinnerResult();
                if (enemy == null || enemy.isPlayer()) return;
                String faction = enemy.getFleet() == null || enemy.getFleet().getFaction() == null ? ""
                        : enemy.getFleet().getFaction().getId();
                count(enemy.getDestroyed(), faction);
                count(enemy.getDisabled(), faction);
            } catch (RuntimeException e) {
                LOG.error("From Zero: could not count the ships destroyed in a battle", e);
            }
        }

        private static void count(java.util.List<FleetMemberAPI> ships, String faction) {
            if (ships == null) return;
            for (FleetMemberAPI m : ships) countShip(m, faction);
        }

        /** One enemy ship destroyed or disabled, flown by {@code faction}. Public for the test game. */
        public static void countShip(FleetMemberAPI m, String faction) {
            {
                add(KILLS, 1);
                String hull = m.getHullSpec() == null ? "" : m.getHullSpec().getBaseHullId();
                if (hull == null) hull = m.getHullId();
                // Counted per fleet ship: an Omega ship that breaks into shards counts once, because the game ties every
                // shard back to the ship it came from (ShardSpawner, getShardToOriginalShipMap) and battle results list
                // only the fleet's own ships. Stations are not Remnant capitals; the Nexus has its own count.
                if ("remnant".equals(faction) && m.isCapital() && !m.isStation()) add(REMNANT_CAPITALS, 1);
                if ("remnant_station2".equals(hull)) add(REMNANT_NEXUS, 1);
                if ("fabricator_unit".equals(hull)) add(THREAT_FABRICATORS, 1);
                if ("shrouded_maw".equals(hull)) add(DWELLER_MAWS, 1);
                if ("threat".equals(faction)) add(THREAT, 1);
                if ("omega".equals(faction)) add(OMEGA, 1);
                // 0.19.1 (FZ-91 Changes): every Omega-type ship, modded ones and whoever flies them.
                fromzero.frames.Fragments.killed(m, faction);
                // 0.25.0 (FZ-101, Core recovery): Remnant ships may leave an AI core for the Salvage Bays.
                fromzero.research.Perks.killed(m, faction);
                // 0.26.0 (FZ-104): some leave a rare module.
                fromzero.flotilla.RareFinds.killed(m, faction);
                if ("tesseract".equals(hull)) add(TESSERACT, 1);
                if ("dweller".equals(faction) || (hull != null && hull.startsWith("shrouded_"))) add(DWELLER, 1);
            }
        }

        @Override
        public void reportBattleFinished(CampaignFleetAPI primaryWinner, BattleAPI battle) {
            try {
                if (battle != null && battle.isPlayerInvolved() && primaryWinner != null
                        && battle.isOnPlayerSide(primaryWinner)) {
                    add(BATTLES, 1);
                    // 1.14.0 (FZ-150): Varro's crews. 0 stands for never.
                    long now = com.fs.starfarer.api.Global.getSector().getClock().getTimestamp();
                    State.get().setWonAt(now == 0L ? 1L : now);
                }
            } catch (RuntimeException e) {
                LOG.error("From Zero: could not count a won battle", e);
            }
        }
    }
}
