package fromzero.req;

import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CargoAPI.CargoItemType;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.econ.CommoditySpecAPI;
import com.fs.starfarer.api.campaign.SpecialItemSpecAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.DModManager;

import fromzero.Feats;
import fromzero.Settings;
import fromzero.flotilla.Stores;

/** The real player: the fleet's cargo, credits, ships and level. */
public final class GamePlayer implements Player {

    public static final GamePlayer INSTANCE = new GamePlayer();

    private GamePlayer() {
    }

    private static CargoAPI cargo() {
        return Global.getSector().getPlayerFleet().getCargo();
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

    /** 0.27.0 (FZ-111): what the cargo holds and what the frames' stores can spare (above the good's minimum). */
    @Override
    public float commodity(String id) {
        return cargo().getCommodityQuantity(id) + (Settings.logisticsHalf() ? Stores.spare(id) : 0f);
    }

    @Override
    public void addCommodity(String id, float amount) {
        if (amount >= 0) {
            cargo().addCommodity(id, amount);
            return;
        }
        // 0.27.0 (FZ-111): the cargo first, the rest from the stores.
        float fromCargo = Math.min(-amount, cargo().getCommodityQuantity(id));
        if (fromCargo > 0f) cargo().removeCommodity(id, fromCargo);
        float rest = -amount - fromCargo;
        if (rest > 0f && Settings.logisticsHalf()) Stores.take(id, rest);
    }

    @Override
    public String commodityName(String id) {
        CommoditySpecAPI spec = Global.getSettings().getCommoditySpec(id);
        return spec == null ? id : spec.getName();
    }

    @Override
    public int items(String id) {
        return Math.round(cargo().getQuantity(CargoItemType.SPECIAL, new SpecialItemData(id, null)));
    }

    @Override
    public void addItems(String id, int count) {
        if (count >= 0) cargo().addSpecial(new SpecialItemData(id, null), count);
        else cargo().removeItems(CargoItemType.SPECIAL, new SpecialItemData(id, null), -count);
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
