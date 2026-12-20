package fromzero.leader;

import com.fs.starfarer.api.combat.ArmorGridAPI;
import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;

/**
 * 0.21.0 (FZ-41): the Threat era bonus, built into the leader ship from Threat I on (the author: "threat will provide the
 * ability to self-repair in combat"). After a few seconds without hull or armor damage the ship mends its hull and armor.
 */
public class EraThreat extends BaseHullMod {

    /** Seconds without damage before the repair starts. */
    public static final float DELAY = 3f;
    /** Share of the ship's hull mended a second. */
    public static final float HULL_PER_SEC = 0.01f;
    /** Share of each armor cell's full value mended a second. */
    public static final float ARMOR_PER_SEC = 0.03f;

    private static final String KEY = "fz_era_threat";

    @Override
    public void advanceInCombat(ShipAPI ship, float amount) {
        if (ship == null || !ship.isAlive() || ship.isHulk() || amount <= 0f) return;
        State s = (State) ship.getCustomData().get(KEY);
        if (s == null) {
            s = new State();
            s.lastHull = ship.getHitpoints();
            s.lastArmor = armorSum(ship.getArmorGrid());
            ship.setCustomData(KEY, s);
        }
        float hull = ship.getHitpoints();
        float armor = armorSum(ship.getArmorGrid());
        if (hull < s.lastHull - 0.01f || armor < s.lastArmor - 0.01f) s.quiet = 0f;
        else s.quiet += amount;
        if (s.quiet >= DELAY) {
            if (hull < ship.getMaxHitpoints()) {
                ship.setHitpoints(Math.min(ship.getMaxHitpoints(), hull + ship.getMaxHitpoints() * HULL_PER_SEC * amount));
            }
            ArmorGridAPI grid = ship.getArmorGrid();
            float cellMax = grid.getMaxArmorInCell();
            float add = cellMax * ARMOR_PER_SEC * amount;
            float[][] cells = grid.getGrid();
            for (int x = 0; x < cells.length; x++) {
                for (int y = 0; y < cells[x].length; y++) {
                    if (cells[x][y] < cellMax) grid.setArmorValue(x, y, Math.min(cellMax, cells[x][y] + add));
                }
            }
        }
        s.lastHull = ship.getHitpoints();
        s.lastArmor = armorSum(ship.getArmorGrid());
    }

    private static float armorSum(ArmorGridAPI grid) {
        float sum = 0f;
        for (float[] col : grid.getGrid()) for (float v : col) sum += v;
        return sum;
    }

    @Override
    public String getDescriptionParam(int index, HullSize hullSize) {
        if (index == 0) return String.valueOf((int) DELAY);
        if (index == 1) return Math.round(HULL_PER_SEC * 100f) + "%";
        if (index == 2) return Math.round(ARMOR_PER_SEC * 100f) + "%";
        return null;
    }

    private static final class State {
        float lastHull;
        float lastArmor;
        float quiet;
    }
}
