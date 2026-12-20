package fromzero.leader;

import org.lwjgl.input.Keyboard;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;

/**
 * 0.21.0 (FZ-41): Temporal Shell on its own key, the second part of the Omega era bonus (the author: "the Extra key (some
 * other mods use it, like Alt) should be the temporal shell"). Right click stays the shield and F the Phase Skimmer, so this
 * runs as a sub-system of its own: a key set in LunaLib (fz_temporalKey, Left Alt by default), the same states as a ship
 * system (charging up, active, fading, cooldown) and a small AI for when the player does not fly the ship. Time runs
 * faster for the ship, as with the base game's Temporal Shell; written from its documented behaviour. This hull mod holds
 * the numbers and the key; TemporalSubsystem (MagicLib, 0.21.1) runs it.
 */
public class TemporalKey extends BaseHullMod {

    public static final float IN = 1f;
    public static final float ACTIVE = 8f;
    public static final float OUT = 2f;
    public static final float COOLDOWN = 12f;
    /** Time runs this many times faster for the ship at full effect. */
    public static final float TIME_MULT = 3f;
    /** Soft flux on use, a share of the ship's base flux capacity. */
    public static final float FLUX_SHARE = 0.15f;

    private static final String KEY = "fz_temporal_added";

    /** The key's code from LunaLib, Left Alt when unset. */
    public static int keyCode() {
        try {
            Integer k = lunalib.lunaSettings.LunaSettings.getInt("from_zero", "fz_temporalKey");
            if (k != null && k > 0) return k;
        } catch (Throwable ignored) {
        }
        return Keyboard.KEY_LMENU;
    }

    public static String keyName() {
        String n = Keyboard.getKeyName(keyCode());
        if (n == null) return "?";
        if ("LMENU".equals(n)) return "Left Alt";
        if ("RMENU".equals(n)) return "Right Alt";
        return n;
    }

    /**
     * 0.21.1: the subsystem itself is a MagicLib subsystem (TemporalSubsystem), shown by the weapon groups like Exotica
     * Technologies' systems. It is added once per ship in combat; MagicLib runs and draws it from there.
     */
    @Override
    public void advanceInCombat(ShipAPI ship, float amount) {
        if (ship == null || Global.getCombatEngine() == null) return;
        if (ship.getCustomData().containsKey(KEY)) return;
        ship.setCustomData(KEY, Boolean.TRUE);
        org.magiclib.subsystems.MagicSubsystemsManager.addSubsystemToShip(ship, new TemporalSubsystem(ship));
    }

    @Override
    public String getDescriptionParam(int index, HullSize hullSize) {
        if (index == 0) return keyName();
        if (index == 1) return (int) TIME_MULT + " times";
        if (index == 2) return String.valueOf((int) ACTIVE);
        if (index == 3) return String.valueOf((int) COOLDOWN);
        if (index == 4) return Math.round(FLUX_SHARE * 100f) + "%";
        return null;
    }

}
