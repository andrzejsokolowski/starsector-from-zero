package fromzero.hullmods;

import java.util.ArrayList;
import java.util.List;

import org.apache.log4j.Logger;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.HullModFleetEffect;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.StatBonus;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Stats;
import com.fs.starfarer.api.loading.HullModSpecAPI;

import fromzero.Leader;
import fromzero.Settings;
import fromzero.flotilla.Flotilla;
import fromzero.frames.Frames;

/**
 * A hidden hull mod no ship carries: the game calls {@link #onFleetSync} on every hull mod class whenever a fleet is
 * updated, after each ship's stats are rebuilt and before cargo, fuel and crew space are added up. For the player's
 * fleet only, it turns the base game's logistics down (FZ-22) and adds the flotilla's space to the leader ship, or to
 * the flagship while the leader ship is gone (FZ-21).
 */
public class FleetRules extends BaseHullMod implements HullModFleetEffect {

    public static final String ID = "fz_fleet_rules";
    private static final String FLOTILLA = "fz_flotilla";
    private static final Logger LOG = Global.getLogger(FleetRules.class);
    /** The hull mods under Logistics in refit, read from the game once. */
    private static List<String> logisticsMods;

    @Override
    public void advanceInCampaign(CampaignFleetAPI fleet) {
    }

    @Override
    public boolean withAdvanceInCampaign() {
        return false;
    }

    @Override
    public boolean withOnFleetSync() {
        return true;
    }

    @Override
    public void onFleetSync(CampaignFleetAPI fleet) {
        if (fleet == null || !fleet.isPlayerFleet()) return;
        try {
            apply(fleet);
        } catch (RuntimeException e) {
            LOG.error("From Zero: the fleet rules could not be applied", e);
        }
    }

    private static List<String> logisticsMods() {
        if (logisticsMods == null) {
            List<String> out = new ArrayList<>();
            for (HullModSpecAPI s : Global.getSettings().getAllHullModSpecs()) {
                if (s.hasUITag("Logistics")) out.add(s.getId());
            }
            // Salvage rigs' gantry has no Logistics tag but is logistics all the same.
            out.add("repair_gantry");
            logisticsMods = out;
        }
        return logisticsMods;
    }

    private static void apply(CampaignFleetAPI fleet) {
        boolean civOff = Settings.civilianOff();
        boolean half = Settings.combatHalf();
        boolean modsOff = Settings.logisticsModsOff();
        FleetMemberAPI carrier = carrier(fleet);
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            if (m.isFighterWing()) continue;
            MutableShipStatsAPI s = m.getStats();
            s.getCargoMod().unmodify(ID);
            s.getFuelMod().unmodify(ID);
            s.getMaxCrewMod().unmodify(ID);
            s.getCargoMod().unmodify(FLOTILLA);
            s.getFuelMod().unmodify(FLOTILLA);
            s.getMaxCrewMod().unmodify(FLOTILLA);
            s.getFuelUseMod().unmodify(FLOTILLA);
            s.getSensorProfile().unmodify(FLOTILLA);
            s.getDynamic().getMod(Stats.SALVAGE_VALUE_MULT_MOD).unmodify(ID);

            if (modsOff) {
                for (String id : logisticsMods()) {
                    if (m.getVariant() != null && m.getVariant().hasHullMod(id)) strip(s, id);
                }
            }
            boolean civilian = isCivilian(m);
            if (civilian && civOff) {
                s.getCargoMod().modifyMult(ID, 0f, "Civilian hull (From Zero)");
                s.getFuelMod().modifyMult(ID, 0f, "Civilian hull (From Zero)");
                // No spare berths: room for its own crew only.
                float extra = m.getMaxCrew() - m.getMinCrew();
                if (extra > 0) s.getMaxCrewMod().modifyFlat(ID, -extra, "Civilian hull (From Zero)");
                s.getDynamic().getMod(Stats.SALVAGE_VALUE_MULT_MOD).modifyMult(ID, 0f);
            } else if (!civilian && half) {
                s.getCargoMod().modifyMult(ID, 0.5f, "Combat hull (From Zero)");
                s.getFuelMod().modifyMult(ID, 0.5f, "Combat hull (From Zero)");
            }
            if (m == carrier) {
                Flotilla.Totals t = Flotilla.totals(Frames.owned());
                // Flat space goes in before the multipliers above count it, so undo them for the flotilla's share.
                float cargoMult = mult(s.getCargoMod());
                float fuelMult = mult(s.getFuelMod());
                if (t.cargo > 0) s.getCargoMod().modifyFlat(FLOTILLA, cargoMult > 0 ? t.cargo / cargoMult : 0f, "Flotilla");
                if (t.fuel > 0) s.getFuelMod().modifyFlat(FLOTILLA, fuelMult > 0 ? t.fuel / fuelMult : 0f, "Flotilla");
                if (t.crew > 0) s.getMaxCrewMod().modifyFlat(FLOTILLA, t.crew, "Flotilla");
                // 0.4.0 (FZ-45): the flotilla's weight burns fuel and shows on sensors. The fleet adds up every ship's
                // fuel use, and its profile from its 5 largest ship profiles, so the carrier's share counts in full.
                float useMult = mult(s.getFuelUseMod());
                if (t.fuelUse > 0 && useMult > 0) s.getFuelUseMod().modifyFlat(FLOTILLA, t.fuelUse / useMult, "Flotilla");
                float profileMult = 1f;
                for (com.fs.starfarer.api.combat.MutableStat.StatMod mod : s.getSensorProfile().getMultMods().values()) {
                    profileMult *= mod.getValue();
                }
                if (t.profile > 0 && profileMult > 0) {
                    s.getSensorProfile().modifyFlat(FLOTILLA, t.profile / profileMult, "Flotilla");
                }
            }
        }
    }

    /** The product of a stat's multipliers and its percent bonus, the factor a flat bonus is scaled by. */
    private static float mult(StatBonus b) {
        float m = 1f;
        for (com.fs.starfarer.api.combat.MutableStat.StatMod mod : b.getMultBonuses().values()) m *= mod.getValue();
        float pct = 0f;
        for (com.fs.starfarer.api.combat.MutableStat.StatMod mod : b.getPercentBonuses().values()) pct += mod.getValue();
        return m * (1f + pct / 100f);
    }

    /**
     * The leader ship carries the flotilla's space; while it is gone, the flagship does, or any combat ship. A civilian
     * hull can't: with the civilian rule on, its space is multiplied by 0.
     */
    private static FleetMemberAPI carrier(CampaignFleetAPI fleet) {
        List<FleetMemberAPI> all = fleet.getFleetData().getMembersListCopy();
        for (FleetMemberAPI m : all) if (Leader.isLeader(m)) return m;
        FleetMemberAPI flag = fleet.getFlagship();
        if (flag != null && !flag.isFighterWing() && !isCivilian(flag)) return flag;
        for (FleetMemberAPI m : all) if (!m.isFighterWing() && !isCivilian(m)) return m;
        for (FleetMemberAPI m : all) if (!m.isFighterWing()) return m;
        return null;
    }

    private static boolean isCivilian(FleetMemberAPI m) {
        ShipHullSpecAPI h = m.getHullSpec();
        return h != null && h.getHints().contains(ShipHullSpecAPI.ShipTypeHints.CIVILIAN);
    }

    /** Takes back what a logistics hull mod did to the ship outside combat. */
    private static void strip(MutableShipStatsAPI s, String id) {
        s.getCargoMod().unmodify(id);
        s.getFuelMod().unmodify(id);
        s.getMaxCrewMod().unmodify(id);
        s.getMinCrewMod().unmodify(id);
        s.getFuelUseMod().unmodify(id);
        s.getSuppliesPerMonth().unmodify(id);
        s.getMaxBurnLevel().unmodify(id);
        s.getSensorStrength().unmodify(id);
        s.getSensorProfile().unmodify(id);
        s.getBaseCRRecoveryRatePercentPerDay().unmodify(id);
        s.getRepairRatePercentPerDay().unmodify(id);
        s.getDynamic().getMod(Stats.SALVAGE_VALUE_MULT_MOD).unmodify(id);
        s.getDynamic().getMod(Stats.getSurveyCostReductionId(Commodities.HEAVY_MACHINERY)).unmodify(id);
        s.getDynamic().getMod(Stats.getSurveyCostReductionId(Commodities.SUPPLIES)).unmodify(id);
        s.getDynamic().getMod(Stats.FIGHTER_PILOTS_RECOVERED_MOD).unmodify(id);
        s.getDynamic().getStat(Stats.CORONA_EFFECT_MULT).unmodify(id);
    }
}
