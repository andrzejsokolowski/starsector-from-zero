package fromzero.req;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CargoAPI.CargoItemType;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.econ.CommoditySpecAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.SpecialItemSpecAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.DModManager;
import com.fs.starfarer.api.util.Misc;

import fromzero.Feats;
import fromzero.Settings;
import fromzero.flotilla.Stores;

/**
 * The real player: the fleet's cargo, credits, ships and level. 1.12.0 (FZ-144): and the player's storage at the market the
 * fleet is docked at.
 */
public final class GamePlayer implements Player {

    public static final GamePlayer INSTANCE = new GamePlayer();

    private GamePlayer() {
    }

    private static CargoAPI cargo() {
        return Global.getSector().getPlayerFleet().getCargo();
    }

    // ---- 1.12.0 (FZ-144): the storage of the market the fleet is docked at ----

    /**
     * The market the fleet is docked at, when the player has storage there; else null. The author: "I have a "hub" planet
     * where I drop off all of my stuff ... I should be able to queue research directly from that, without having to pick up
     * and move to inventory". Null too where the port turned the fleet away: the game's rules set $tradeMode to NONE there and
     * its own screen shows no Storage tab.
     */
    public static MarketAPI storageMarket() {
        if (Global.getSector().getCampaignUI() == null) return null;
        InteractionDialogAPI dialog = Global.getSector().getCampaignUI().getCurrentInteractionDialog();
        SectorEntityToken target = dialog == null ? null : dialog.getInteractionTarget();
        if (target == null || "NONE".equals(target.getMemoryWithoutUpdate().get("$tradeMode"))) return null;
        MarketAPI m = target.getMarket();
        return storageOf(m) == null ? null : m;
    }

    /** That market's storage, or null. */
    public static CargoAPI storage() {
        return storageOf(storageMarket());
    }

    /** The player's storage at a market, or null when there is none or its fee was never paid. */
    private static CargoAPI storageOf(MarketAPI m) {
        if (m == null || m.isPlanetConditionMarketOnly()) return null;
        try {
            return Misc.playerHasStorageAccess(m) ? Misc.getStorageCargo(m) : null;
        } catch (RuntimeException e) {
            // Another mod's storage that can't answer without its screen.
            return null;
        }
    }

    /** Set while a payment is made: what comes out of the storage is written down here. */
    private Taken taking;
    /** Set while a payment is given back: what still goes to {@link #home}. */
    private Taken returning;
    private CargoAPI home;

    /** Makes a payment. Returns what it took out of the storage (maybe nothing), or null when it was not made. */
    public Taken pay(BooleanSupplier payment) {
        Taken t = new Taken();
        MarketAPI m = storageMarket();
        if (m != null) {
            t.marketId = m.getId();
            t.entityId = m.getPrimaryEntity() == null ? null : m.getPrimaryEntity().getId();
        }
        taking = t;
        try {
            return payment.getAsBoolean() ? t : null;
        } finally {
            taking = null;
        }
    }

    /**
     * Gives a payment back: what came out of a storage goes back there, the rest to the cargo. Returns the market whose
     * storage got something, or null.
     */
    public MarketAPI giveBack(Taken t, Runnable refund) {
        MarketAPI m = t == null || t.isEmpty() ? null : marketOf(t);
        if (m == null) {
            refund.run();
            return null;
        }
        returning = t.copy();
        home = storageOf(m);
        try {
            refund.run();
        } finally {
            returning = null;
            home = null;
        }
        return m;
    }

    /** The market a payment's goods came from while the player still has storage there, or null. */
    private static MarketAPI marketOf(Taken t) {
        if (t.marketId == null) return null;
        MarketAPI m = storageMarket();
        if (m == null || !t.marketId.equals(m.getId())) m = Global.getSector().getEconomy().getMarket(t.marketId);
        if (m == null && t.entityId != null) {
            SectorEntityToken e = Global.getSector().getEntityById(t.entityId);
            m = e == null ? null : e.getMarket();
        }
        return storageOf(m) == null ? null : m;
    }

    /** For an AI core or colony item that is taken out of a module: {@code t} while docked where it came from, else null. */
    public static Taken here(Taken t) {
        MarketAPI m = t == null || t.isEmpty() ? null : storageMarket();
        return m != null && m.getId().equals(t.marketId) ? t : null;
    }

    /** "storage at Jangala" or "your cargo": where that core or item goes. */
    public static String goesTo(Taken t) {
        return here(t) == null ? "your cargo" : "storage at " + storageMarket().getName();
    }

    /** "in your cargo", or "in your cargo or in storage here" while docked at a market with storage of yours. */
    public static String where() {
        return "in your cargo" + (storage() == null ? "" : " or in storage here");
    }

    /** " What came from storage is back at Jangala.", or "" with no market. */
    public static String backAt(MarketAPI m) {
        return m == null ? "" : " What came from storage is back at " + m.getName() + ".";
    }

    /** "10,000 in storage at Jangala", or null with none of it there. */
    public static String stored(String goodOrItem, boolean item) {
        CargoAPI s = storage();
        if (s == null) return null;
        float n = item ? s.getQuantity(CargoItemType.SPECIAL, new SpecialItemData(goodOrItem, null))
                : s.getCommodityQuantity(goodOrItem);
        return n < 1f ? null : Requirement.num((float) Math.floor(n)) + " in storage at " + storageMarket().getName();
    }

    /** What the cargo and the storage hold of a commodity, without the frames' stores. */
    public float held(String id) {
        CargoAPI s = storage();
        return cargo().getCommodityQuantity(id) + (s == null ? 0f : s.getCommodityQuantity(id));
    }

    /** Takes one weapon, from the storage if it is there. */
    public void takeWeapon(String id) {
        CargoAPI s = storage();
        if (s != null && s.getNumWeapons(id) > 0) {
            s.removeWeapons(id, 1);
            if (taking != null) taking.add(Taken.WEAPON + id, 1f);
        } else {
            cargo().removeWeapons(id, 1);
        }
    }

    /** Gives one weapon back. */
    public void addWeapon(String id) {
        (toHome(Taken.WEAPON + id, 1f) > 0f ? home : cargo()).addWeapons(id, 1);
    }

    /** How much of something that is given back goes to the storage it came from. */
    private float toHome(String key, float amount) {
        return returning == null || home == null ? 0f : returning.back(key, amount);
    }

    @Override
    public float credits() {
        return cargo().getCredits().get();
    }

    @Override
    public void addCredits(float amount) {
        if (amount >= 0) cargo().getCredits().add(amount);
        else cargo().getCredits().subtract(-amount);
    }

    /**
     * 0.27.0 (FZ-111): what the cargo holds and what the frames' stores can spare (above the good's minimum). 1.12.0
     * (FZ-144): and what is in storage where the fleet is docked.
     */
    @Override
    public float commodity(String id) {
        return held(id) + (Settings.logisticsHalf() ? Stores.spare(id) : 0f);
    }

    @Override
    public void addCommodity(String id, float amount) {
        if (amount >= 0) {
            float back = toHome(Taken.GOOD + id, amount);
            if (back > 0f) home.addCommodity(id, back);
            if (amount > back) cargo().addCommodity(id, amount - back);
            return;
        }
        // 1.12.0 (FZ-144): the storage first, so what the fleet carries stays with it.
        CargoAPI s = storage();
        float fromStorage = s == null ? 0f : Math.min(-amount, s.getCommodityQuantity(id));
        if (fromStorage > 0f) {
            s.removeCommodity(id, fromStorage);
            if (taking != null) taking.add(Taken.GOOD + id, fromStorage);
        }
        // 0.27.0 (FZ-111): then the cargo, the rest from the stores.
        float fromCargo = Math.min(-amount - fromStorage, cargo().getCommodityQuantity(id));
        if (fromCargo > 0f) cargo().removeCommodity(id, fromCargo);
        float rest = -amount - fromStorage - fromCargo;
        if (rest > 0f && Settings.logisticsHalf()) Stores.take(id, rest);
    }

    @Override
    public String commodityName(String id) {
        CommoditySpecAPI spec = Global.getSettings().getCommoditySpec(id);
        return spec == null ? id : spec.getName();
    }

    @Override
    public int items(String id) {
        SpecialItemData data = new SpecialItemData(id, null);
        CargoAPI s = storage();
        return Math.round(cargo().getQuantity(CargoItemType.SPECIAL, data)
                + (s == null ? 0f : s.getQuantity(CargoItemType.SPECIAL, data)));
    }

    @Override
    public void addItems(String id, int count) {
        SpecialItemData data = new SpecialItemData(id, null);
        if (count >= 0) {
            int back = Math.round(toHome(Taken.ITEM + id, count));
            if (back > 0) home.addSpecial(data, back);
            if (count > back) cargo().addSpecial(data, count - back);
            return;
        }
        CargoAPI s = storage();
        int fromStorage = s == null ? 0 : Math.min(-count, Math.round(s.getQuantity(CargoItemType.SPECIAL, data)));
        if (fromStorage > 0) {
            s.removeItems(CargoItemType.SPECIAL, data, fromStorage);
            if (taking != null) taking.add(Taken.ITEM + id, fromStorage);
        }
        if (-count > fromStorage) cargo().removeItems(CargoItemType.SPECIAL, data, -count - fromStorage);
    }

    @Override
    public String itemName(String id) {
        SpecialItemSpecAPI spec = Global.getSettings().getSpecialItemSpec(id);
        return spec == null ? id : spec.getName();
    }

    /** Fleet ships of this base hull that may be given up: never the flagship or the leader ship. */
    private static List<FleetMemberAPI> givable(String hullId) {
        List<FleetMemberAPI> out = new ArrayList<>();
        FleetMemberAPI leader = fromzero.Leader.inFleet();
        for (FleetMemberAPI m : Global.getSector().getPlayerFleet().getFleetData().getMembersListCopy()) {
            if (m == leader || m.isFlagship() || m.getHullSpec() == null) continue;
            if (hullId.equals(m.getHullSpec().getBaseHullId())) out.add(m);
        }
        return out;
    }

    @Override
    public int ships(String hullId) {
        return givable(hullId).size();
    }

    @Override
    public void giveUpShips(String hullId, int count) {
        List<FleetMemberAPI> ships = givable(hullId);
        // The most damaged go first.
        ships.sort((a, b) -> DModManager.getNumDMods(b.getVariant()) - DModManager.getNumDMods(a.getVariant()));
        CargoAPI cargo = cargo();
        for (int i = 0; i < count && i < ships.size(); i++) {
            FleetMemberAPI m = ships.get(i);
            ShipVariantAPI v = m.getVariant();
            for (String slot : v.getNonBuiltInWeaponSlots()) {
                String weapon = v.getWeaponId(slot);
                if (weapon != null) cargo.addWeapons(weapon, 1);
            }
            for (String wing : v.getNonBuiltInWings()) {
                if (wing != null) cargo.addFighters(wing, 1);
            }
            PersonAPI captain = m.getCaptain();
            if (captain != null && !captain.isDefault()) {
                if (captain.isAICore() && captain.getAICoreId() != null) cargo.addCommodity(captain.getAICoreId(), 1);
                m.setCaptain(null);
            }
            Global.getSector().getPlayerFleet().getFleetData().removeFleetMember(m);
        }
    }

    @Override
    public void addShips(String hullId, int count) {
        for (int i = 0; i < count; i++) {
            FleetMemberAPI m = Global.getFactory().createFleetMember(FleetMemberType.SHIP, hullId + "_Hull");
            Global.getSector().getPlayerFleet().getFleetData().addFleetMember(m);
        }
    }

    @Override
    public String hullName(String hullId) {
        try {
            return Global.getSettings().getHullSpec(hullId).getHullName();
        } catch (RuntimeException e) {
            return hullId;
        }
    }

    @Override
    public long feat(String key) {
        return Feats.get(key);
    }

    @Override
    public boolean flag(String key) {
        return Global.getSector().getMemoryWithoutUpdate().getBoolean(key);
    }

    @Override
    public int level() {
        return Global.getSector().getPlayerStats().getLevel();
    }
}
