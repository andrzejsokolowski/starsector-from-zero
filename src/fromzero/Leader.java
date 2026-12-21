package fromzero;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.PlayerMarketTransaction;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.SubmarketPlugin;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.SubmarketAPI;
import com.fs.starfarer.api.campaign.listeners.ColonyInteractionListener;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.loading.HullModSpecAPI;
import com.fs.starfarer.api.loading.VariantSource;
import com.fs.starfarer.api.util.Misc;
import java.util.ArrayList;
import org.apache.log4j.Logger;

/**
 * The leader ship: given once at the start of every game, one of a kind, never gone for good.
 * Sold or lost, it can be brought back from the From Zero tab, docked at any market with a
 * spaceport or station, for a fee. 0.25.1 (FZ-103): the hull with its hull mods, never copies of its
 * weapons and fighters: the game already gave those back or sold them with the ship.
 */
public final class Leader implements ColonyInteractionListener {

    public static final String HULL_PREFIX = "fz_leader_";
    public static final String START_VARIANT = "fz_leader_t0_Standard";
    /** Bring it back never costs less than this. */
    public static final float MIN_FEE = 1000f;

    private static final Logger LOG = Global.getLogger(Leader.class);

    /** Where the leader ship is right now. */
    public enum Where { FLEET, STORAGE, GONE }

    private Leader() {
    }

    /** Called on every game load. */
    public static void install() {
        // 0.21.0 (FZ-96): with the leader ship turned off in LunaLib none is given, and one already in the save is a
        // normal ship (sold, it stays on the market).
        if (!Settings.shipHalf()) return;
        Global.getSector().getListenerManager().addListener(new Leader(), true);
        giveIfNew();
        snapshot();
    }

    public static boolean isLeader(FleetMemberAPI member) {
        if (member == null || member.getHullSpec() == null) return false;
        String id = member.getHullSpec().getBaseHullId();
        if (id == null) id = member.getHullId();
        return id != null && id.startsWith(HULL_PREFIX);
    }

    /** The first game load of a campaign adds the leader ship to the player's fleet. */
    static void giveIfNew() {
        State state = State.get();
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (state.isLeaderGiven() || fleet == null) return;
        FleetMemberAPI member = build(null, null);
        fleet.getFleetData().addFleetMember(member);
        fill(member);
        state.setLeaderGiven(true);
        state.setLeaderMemberId(member.getId());
        state.setLeaderSnapshot(member.getVariant().clone(), member.getShipName());
    }

    /** A new leader ship: from the saved variant if there is one, else the tier 0 start. */
    private static FleetMemberAPI build(ShipVariantAPI from, String name) {
        ShipVariantAPI variant = from != null ? from.clone() : Global.getSettings().getVariant(START_VARIANT).clone();
        variant.setSource(VariantSource.REFIT);
        FleetMemberAPI member = Global.getFactory().createFleetMember(FleetMemberType.SHIP, variant);
        // 0.21.6 (the author: "each ship should have it's own specific preset name, aside from it's class"): the Zero starts
        // with the first step's name from leader.json.
        String preset = null;
        fromzero.leader.Ladder ladder = fromzero.leader.Ladder.get();
        if (from == null && ladder != null && !ladder.steps.isEmpty()) preset = ladder.steps.get(0).rename;
        member.setShipName(name != null ? name
                : preset != null ? preset : Global.getSector().getPlayerFaction().pickRandomShipName());
        return member;
    }

    /** Full combat readiness and repaired, once it is in a fleet. */
    private static void fill(FleetMemberAPI member) {
        member.updateStats();
        member.getRepairTracker().setCR(member.getRepairTracker().getMaxCR());
        member.getStatus().repairFully();
    }

    /** Daily: keep a copy of the leader ship as it is now, for Bring it back. */
    public static void snapshot() {
        FleetMemberAPI member = inFleet();
        if (member == null) return;
        State state = State.get();
        state.setLeaderMemberId(member.getId());
        state.setLeaderSnapshot(member.getVariant().clone(), member.getShipName());
    }

    public static FleetMemberAPI inFleet() {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet == null) return null;
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            if (isLeader(m)) return m;
        }
        return null;
    }

    /**
     * The market whose storage holds the leader ship, or null. 0.25.1 (FZ-103): also storages outside the economy. An
     * abandoned station's market is only on the station itself, so a leader ship left there counted as gone and Bring
     * it back made a second one.
     */
    public static MarketAPI inStorage() {
        for (MarketAPI market : Global.getSector().getEconomy().getMarketsCopy()) {
            if (stores(market)) return market;
        }
        for (LocationAPI place : Global.getSector().getAllLocations()) {
            for (SectorEntityToken e : place.getAllEntities()) {
                MarketAPI market = e.getMarket();
                if (market != null && !market.isInEconomy() && stores(market)) return market;
            }
        }
        return null;
    }

    private static boolean stores(MarketAPI market) {
        CargoAPI storage = Misc.getStorageCargo(market);
        if (storage == null || storage.getMothballedShips() == null) return false;
        for (FleetMemberAPI m : storage.getMothballedShips().getMembersListCopy()) {
            if (isLeader(m)) return true;
        }
        return false;
    }

    /** 0.9.0: the leader ship's tier, the number after "_t" in its hull id (0 for fz_leader_t0). */
    public static int tier() {
        FleetMemberAPI member = inFleet();
        ShipVariantAPI v = member != null ? member.getVariant() : State.get().getLeaderSnapshot();
        String id = v == null || v.getHullSpec() == null ? null : v.getHullSpec().getBaseHullId();
        return tierOf(id);
    }

    static int tierOf(String hullId) {
        if (hullId == null) return 0;
        int at = hullId.lastIndexOf("_t");
        if (at < 0) return 0;
        int end = at + 2;
        while (end < hullId.length() && Character.isDigit(hullId.charAt(end))) end++;
        if (end == at + 2) return 0;
        return Integer.parseInt(hullId.substring(at + 2, end));
    }

    public static Where where() {
        if (inFleet() != null) return Where.FLEET;
        if (inStorage() != null) return Where.STORAGE;
        return Where.GONE;
    }

    /** What Bring it back costs: the hull at its base value (0.25.1: it comes without weapons and fighters). */
    public static float fee() {
        ShipVariantAPI v = State.get().getLeaderSnapshot();
        if (v == null) v = Global.getSettings().getVariant(START_VARIANT);
        return Math.max(MIN_FEE, Math.round(v.getHullSpec().getBaseValue() / 100f) * 100f);
    }

    /**
     * 0.25.1 (FZ-103): the saved copy without what the game gives back or sells with a lost ship: its weapons, its fighters
     * and the hull mods that use up an item. Bring it back returned copies of them, so scuttling the ship again and again
     * made more. Vents, capacitors, other hull mods and S-mods stay.
     */
    static ShipVariantAPI bare(ShipVariantAPI from) {
        if (from == null) return null;
        ShipVariantAPI v = from.clone();
        for (String slot : new ArrayList<>(v.getNonBuiltInWeaponSlots())) v.clearSlot(slot);
        for (int i = 0; i < v.getWings().size(); i++) v.setWingId(i, null);
        for (String id : new ArrayList<>(v.getHullMods())) {
            if (v.getHullSpec().isBuiltInMod(id)) continue;
            HullModSpecAPI mod = Global.getSettings().getHullModSpec(id);
            if (mod == null || mod.getEffect() == null || mod.getEffect().getRequiredItem() == null) continue;
            v.removePermaMod(id);
            v.getSMods().remove(id);
            v.removeMod(id);
        }
        v.autoGenerateWeaponGroups();
        return v;
    }

    /** The market the player is docked at, if it has a spaceport or is a station; else null. */
    public static MarketAPI dock() {
        InteractionDialogAPI dialog = Global.getSector().getCampaignUI().getCurrentInteractionDialog();
        SectorEntityToken target = dialog == null ? null : dialog.getInteractionTarget();
        MarketAPI market = target == null ? null : target.getMarket();
        if (market == null || market.isPlanetConditionMarketOnly()) return null;
        boolean station = market.getPrimaryEntity() != null && market.getPrimaryEntity().hasTag(Tags.STATION);
        return market.hasSpaceport() || station ? market : null;
    }

    public static float credits() {
        return Global.getSector().getPlayerFleet().getCargo().getCredits().get();
    }

    /** Pays the fee and puts the leader ship back in the fleet, without weapons. False if it cannot be done now. */
    public static boolean bringBack() {
        if (where() != Where.GONE || dock() == null) return false;
        float fee = fee();
        if (credits() < fee) return false;
        State state = State.get();
        FleetMemberAPI member = build(bare(state.getLeaderSnapshot()), state.getLeaderName());
        Global.getSector().getPlayerFleet().getCargo().getCredits().subtract(fee);
        Global.getSector().getPlayerFleet().getFleetData().addFleetMember(member);
        fill(member);
        snapshot();
        return true;
    }

    /** A sold leader ship leaves the game, so only one ever exists. Storage keeps it. */
    @Override
    public void reportPlayerMarketTransaction(PlayerMarketTransaction transaction) {
        try {
            SubmarketAPI sub = transaction.getSubmarket();
            SubmarketPlugin plugin = sub == null ? null : sub.getPlugin();
            if (plugin == null || plugin.isFreeTransfer()) return;
            for (PlayerMarketTransaction.ShipSaleInfo sale : transaction.getShipsSold()) {
                FleetMemberAPI m = sale.getMember();
                if (isLeader(m)) sub.getCargo().getMothballedShips().removeFleetMember(m);
            }
        } catch (RuntimeException e) {
            LOG.error("From Zero: could not take the sold leader ship off the market", e);
        }
    }

    @Override
    public void reportPlayerOpenedMarket(MarketAPI market) {
    }

    @Override
    public void reportPlayerClosedMarket(MarketAPI market) {
    }

    @Override
    public void reportPlayerOpenedMarketAndCargoUpdated(MarketAPI market) {
    }
}
