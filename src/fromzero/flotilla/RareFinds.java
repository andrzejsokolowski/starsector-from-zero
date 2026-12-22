package fromzero.flotilla;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CustomCampaignEntityAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.util.WeightedRandomPicker;

/**
 * 0.26.0 (FZ-104, the author: "I really like rare modules"): where rare modules turn up, from modules.json {@code finds}:
 * one roll for each abandoned station or ruins you salvage and for each Remnant, Threat, Dweller or Omega ship destroyed.
 * A module found is a cargo item ({@link ModuleItem}) in the next loot screen. Kept for the battle only: a new game load
 * starts from none.
 */
public final class RareFinds {

    /** Set on a place once it was rolled for. */
    private static final String ROLLED = "$fz_rareRolled";
    private static final Map<String, Integer> pending = new LinkedHashMap<>();
    private static final Random random = new Random();

    private RareFinds() {
    }

    public static void clear() {
        pending.clear();
    }

    /** The finds key of a ship: its kind and its size, or null when its kind leaves no modules. */
    public static String shipSource(String faction, boolean omegaType, boolean station, HullSize size) {
        String kind = omegaType ? "omega" : "remnant".equals(faction) || "threat".equals(faction)
                || "dweller".equals(faction) ? faction : null;
        if (kind == null || size == null) return null;
        if (station) return kind + "_station";
        switch (size) {
            case FRIGATE: return kind + "_frigate";
            case DESTROYER: return kind + "_destroyer";
            case CRUISER: return kind + "_cruiser";
            case CAPITAL_SHIP: return kind + "_capital";
            default: return null;
        }
    }

    /** The finds key of a place, or null: the abandoned stations by entity type, a planet by its ruins. */
    public static String placeSource(String entityType, Iterable<String> conditions) {
        if (entityType != null) {
            if (entityType.startsWith("station_research")) return "research";
            if (entityType.startsWith("orbital_habitat")) return "habitat";
            if (entityType.startsWith("station_mining")) return "mining";
        }
        if (conditions != null) for (String c : conditions) if (c.startsWith("ruins_")) return c;
        return null;
    }

    /** One roll at a source: a module id, or null. */
    public static String roll(Modules mods, String source, Random random) {
        Modules.Find find = source == null ? null : mods.finds.get(source);
        if (find == null || random.nextFloat() >= find.chance) return null;
        WeightedRandomPicker<String> picker = new WeightedRandomPicker<>(random);
        for (Map.Entry<String, Float> e : find.modules.entrySet()) {
            if (mods.type(e.getKey()) != null) picker.add(e.getKey(), e.getValue());
        }
        return picker.isEmpty() ? null : picker.pick();
    }

    /** A ship destroyed or disabled in a battle the player fought. */
    public static void killed(FleetMemberAPI m, String faction) {
        if (m == null || m.getHullSpec() == null || !fromzero.Settings.logisticsHalf()) return;
        boolean omega = fromzero.frames.Fragments.omegaType(m.getHullSpec().getTags(), m.getHullSpec().getBaseHullId(), faction);
        String id = roll(Modules.get(), shipSource(faction, omega, m.isStation(), m.getHullSpec().getHullSize()), random);
        if (id != null) pending.merge(id, 1, Integer::sum);
    }

    /** Puts what was found into the loot screen: from the battle, and from the place being salvaged. */
    public static void intoLoot(CargoAPI loot, InteractionDialogAPI dialog) {
        if (loot == null || !fromzero.Settings.logisticsHalf()) return;
        SectorEntityToken target = dialog == null ? null : dialog.getInteractionTarget();
        String source = source(target);
        if (source != null && !target.getMemoryWithoutUpdate().getBoolean(ROLLED)) {
            target.getMemoryWithoutUpdate().set(ROLLED, true);
            String id = roll(Modules.get(), source, random);
            if (id != null) pending.merge(id, 1, Integer::sum);
        }
        for (Map.Entry<String, Integer> e : pending.entrySet()) {
            loot.addSpecial(ModuleItem.item(e.getKey()), e.getValue());
        }
        pending.clear();
    }

    private static String source(SectorEntityToken target) {
        if (target == null) return null;
        MarketAPI market = target.getMarket();
        if (target instanceof CustomCampaignEntityAPI) {
            // A station somebody lives on (Derinkuyu is a mining station too) is no ruin.
            if (market != null && !market.isPlanetConditionMarketOnly()) return null;
            return placeSource(target.getCustomEntityType(), null);
        }
        // Ruins only on worlds nobody else lives on: a raid on a colony shows a loot screen too.
        if (market == null || !(market.isPlanetConditionMarketOnly() || market.isPlayerOwned())) return null;
        java.util.List<String> conditions = new java.util.ArrayList<>();
        for (com.fs.starfarer.api.campaign.econ.MarketConditionAPI c : market.getConditions()) conditions.add(c.getId());
        return placeSource(null, conditions);
    }
}
