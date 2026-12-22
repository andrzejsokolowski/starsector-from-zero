package fromzero.flotilla;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;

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
 *
 * 0.27.3 (the author: "can we make the special modules unique? All of them, and rarer, too"): each exists once a campaign.
 * {@link fromzero.State#uniques} lists those that turned up; a roll picks among the others. One left behind in its loot
 * screen can turn up again; one sold or lost is gone.
 */
public final class RareFinds {

    /** Set on a place once it was rolled for. */
    private static final String ROLLED = "$fz_rareRolled";
    /** Won in a battle, not in a loot screen yet. */
    private static final Set<String> pending = new LinkedHashSet<>();
    /** Shown in a loot screen that may still be open. */
    private static final Set<String> offered = new HashSet<>();
    private static final Random random = new Random();

    private RareFinds() {
    }

    public static void clear() {
        pending.clear();
        offered.clear();
    }

    /** The unique modules that can't turn up now: found before, waiting for a loot screen, or in the player's hands. */
    public static Set<String> taken() {
        Set<String> out = new HashSet<>(fromzero.State.get().uniques());
        out.addAll(pending);
        for (Modules.Type t : Modules.get().allTypes()) if (t.rare && held(t.id)) out.add(t.id);
        return out;
    }

    /** The player has this module: in the cargo, in Your modules or on a frame. */
    public static boolean held(String id) {
        com.fs.starfarer.api.campaign.CampaignFleetAPI fleet = com.fs.starfarer.api.Global.getSector().getPlayerFleet();
        if (fleet != null && inCargo(fleet.getCargo(), id)) return true;
        for (Module m : fromzero.State.get().stock()) if (id.equals(m.type)) return true;
        for (fromzero.frames.Frame f : fromzero.frames.Frames.owned()) {
            for (Module m : f.modules()) if (id.equals(m.type)) return true;
        }
        return false;
    }

    private static boolean inCargo(CargoAPI cargo, String id) {
        return cargo != null && cargo.getQuantity(CargoAPI.CargoItemType.SPECIAL, ModuleItem.item(id)) > 0f;
    }

    /** A unique module turned up: no roll gives it again. Nothing happens for any other module. */
    public static void claim(String id) {
        Modules.Type t = Modules.get().type(id);
        if (t != null && t.rare && !fromzero.State.get().uniques().contains(id)) fromzero.State.get().uniques().add(id);
    }

    /** The unique modules in a loot screen about to open. */
    public static void offer(CargoAPI loot) {
        for (Modules.Type t : Modules.get().allTypes()) {
            if (!t.rare || !inCargo(loot, t.id)) continue;
            claim(t.id);
            offered.add(t.id);
        }
    }

    /**
     * Once the loot screen is closed (time runs again): one the player did not take can turn up again. The screen shows the
     * loot pile by pile from a copy, so a player can be gone before the module shows, and the loot itself never changes.
     */
    public static void watch() {
        for (String id : offered) if (!held(id)) fromzero.State.get().uniques().remove(id);
        offered.clear();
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

    /** One roll at a source: a module id that is not {@code taken}, or null. */
    public static String roll(Modules mods, String source, Set<String> taken, Random random) {
        Modules.Find find = source == null ? null : mods.finds.get(source);
        if (find == null || random.nextFloat() >= find.chance) return null;
        WeightedRandomPicker<String> picker = new WeightedRandomPicker<>(random);
        for (Map.Entry<String, Float> e : find.modules.entrySet()) {
            if (mods.type(e.getKey()) != null && !taken.contains(e.getKey())) picker.add(e.getKey(), e.getValue());
        }
        return picker.isEmpty() ? null : picker.pick();
    }

    /** A ship destroyed or disabled in a battle the player fought. */
    public static void killed(FleetMemberAPI m, String faction) {
        if (m == null || m.getHullSpec() == null || !fromzero.Settings.logisticsHalf()) return;
        boolean omega = fromzero.frames.Fragments.omegaType(m.getHullSpec().getTags(), m.getHullSpec().getBaseHullId(), faction);
        String source = shipSource(faction, omega, m.isStation(), m.getHullSpec().getHullSize());
        String id = source == null ? null : roll(Modules.get(), source, taken(), random);
        if (id != null) pending.add(id);
    }

    /** Puts what was found into the loot screen: from the battle, and from the place being salvaged. */
    public static void intoLoot(CargoAPI loot, InteractionDialogAPI dialog) {
        if (loot == null || !fromzero.Settings.logisticsHalf()) return;
        SectorEntityToken target = dialog == null ? null : dialog.getInteractionTarget();
        String source = source(target);
        if (source != null && !target.getMemoryWithoutUpdate().getBoolean(ROLLED)) {
            target.getMemoryWithoutUpdate().set(ROLLED, true);
            String id = roll(Modules.get(), source, taken(), random);
            if (id != null) pending.add(id);
        }
        if (pending.isEmpty()) return;
        for (String id : pending) loot.addSpecial(ModuleItem.item(id), 1f);
        pending.clear();
        offer(loot);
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
