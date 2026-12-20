package fromzero.leader;

import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;

/**
 * 0.21.0 (FZ-41): the Shrouded era bonus, built into the leader ship from Shrouded I on (the author: "shrouded will provide
 * extra maneouverability and top speed").
 */
public class EraShrouded extends BaseHullMod {

    public static final float SPEED = 25f;
    public static final float HANDLING = 50f;

    @Override
    public void applyEffectsBeforeShipCreation(HullSize hullSize, MutableShipStatsAPI stats, String id) {
        stats.getMaxSpeed().modifyPercent(id, SPEED);
        stats.getAcceleration().modifyPercent(id, HANDLING);
        stats.getDeceleration().modifyPercent(id, HANDLING);
        stats.getMaxTurnRate().modifyPercent(id, HANDLING);
        stats.getTurnAcceleration().modifyPercent(id, HANDLING);
    }

    @Override
    public String getDescriptionParam(int index, HullSize hullSize) {
        if (index == 0) return "+" + (int) SPEED + "%";
        if (index == 1) return "+" + (int) HANDLING + "%";
        if (index == 2) return "+" + (int) HANDLING + "%";
        return null;
    }
}
