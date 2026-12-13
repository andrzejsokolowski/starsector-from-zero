package fromzero.hullmods;

import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.campaign.FleetDataAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Stats;

import fromzero.Leader;
import fromzero.cabin.CabinEffects;

/**
 * Built into every leader ship hull, never shown. It is always recoverable after a battle (as with
 * Reinforced Bulkheads), and a fleet holding more than one leader ship gets 0% combat readiness on
 * all of them. 0.9.0 (FZ-47): it carries the captain's cabin's leader ship effects.
 */
public class LeaderCore extends BaseHullMod {

    @Override
    public void applyEffectsBeforeShipCreation(HullSize hullSize, MutableShipStatsAPI stats, String id) {
        stats.getDynamic().getMod(Stats.INDIVIDUAL_SHIP_RECOVERY_MOD).modifyFlat(id, 1000f);
        stats.getBreakProb().modifyMult(id, 0f);
        if (leadersInFleet(stats) > 1) {
            stats.getMaxCombatReadiness().modifyFlat(id, -1f, "More than one leader ship");
        } else {
            stats.getMaxCombatReadiness().unmodify(id);
        }
        CabinEffects.applyLeader(stats);
    }

    @Override
    public void advanceInCombat(ShipAPI ship, float amount) {
        CabinEffects.combat(ship, amount);
    }

    private static int leadersInFleet(MutableShipStatsAPI stats) {
        FleetMemberAPI member = stats.getFleetMember();
        FleetDataAPI data = member == null ? null : member.getFleetData();
        if (data == null) return 0;
        int count = 0;
        for (FleetMemberAPI m : data.getMembersListCopy()) {
            if (Leader.isLeader(m)) count++;
        }
        return count;
    }
}
