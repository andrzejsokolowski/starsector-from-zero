package fromzero;

import com.fs.starfarer.api.Global;
import lunalib.lunaSettings.LunaSettings;

/** From Zero's LunaLib settings (data/config/LunaSettings.csv), with the defaults when a value is missing. */
public final class Settings {

    public static final String MOD_ID = "from_zero";

    private Settings() {
    }

    private static boolean bool(String key, boolean def) {
        try {
            Boolean b = LunaSettings.getBoolean(MOD_ID, key);
            return b == null ? def : b;
        } catch (RuntimeException e) {
            return def;
        }
    }

    private static int integer(String key, int def) {
        try {
            Integer i = LunaSettings.getInt(MOD_ID, key);
            return i == null ? def : i;
        } catch (RuntimeException e) {
            return def;
        }
    }

    // ---- 0.21.0 (FZ-96): the two halves, each can be turned off in LunaLib ----

    /** 0.21.0 (FZ-96): what a Console Commands command or a hidden screen says while the logistics half is off. */
    public static final String LOGISTICS_OFF = "Frames and logistics are turned off in LunaLib.";

    /** Read when a game loads ({@link #readHalves}), so a half never turns on or off in the middle of a game. */
    private static boolean shipHalf = true;
    private static boolean logisticsHalf = true;

    /** 0.21.0 (FZ-96): reads both halves from LunaLib. Called first thing in onGameLoad. */
    public static void readHalves() {
        shipHalf = bool("fz_shipHalf", true);
        logisticsHalf = bool("fz_logisticsHalf", true);
    }

    /** 0.21.0 (FZ-96): the leader ship, its Leader and Cabin pages and every cabin effect. */
    public static boolean shipHalf() {
        return shipHalf;
    }

    /**
     * 0.21.0 (FZ-96): frames, modules, crew, stores, captains, research, production, foremen, merchants, yards, the drive
     * bubble and the fleet rules. Off: civilian ships and logistics hull mods work as in the base game.
     */
    public static boolean logisticsHalf() {
        return logisticsHalf;
    }

    /** People in one embarked crew unit. */
    public static int crewUnit() {
        return Math.max(1, integer("fz_crewUnit", 100));
    }

    public static boolean civilianOff() {
        return bool("fz_civilianOff", true);
    }

    public static boolean combatHalf() {
        return bool("fz_combatHalf", true);
    }

    public static boolean logisticsModsOff() {
        return bool("fz_logisticsModsOff", true);
    }

    /** 0.11.1 (FZ-37): research rings past the basic three stay "???" until they open. */
    public static boolean researchHidden() {
        return bool("fz_researchHidden", true);
    }

    /** 0.5.0 (FZ-30): the fleet moves at its drive bubble burn instead of its slowest ship's. */
    public static boolean bubbleBurn() {
        return bool("fz_bubbleBurn", true);
    }

    /**
     * 0.18.3 (FZ-81 Changes, the author: "I'm using "uncapped burn" mod so it would be nice if you could set it to the
     * actual burn level"): the drive bubble's top burn. With Uncapped Burn on for your fleet, its "Top burn level" setting
     * (0: no limit) replaces {@code max} (frames.json maxBurn, the base game's 20).
     */
    public static float burnCap(float max) {
        try {
            if (!Global.getSettings().getModManager().isModEnabled("uncapped_burn")) return max;
            Boolean on = LunaSettings.getBoolean("uncapped_burn", "ucb_player");
            if (on != null && !on) return max;
            Integer top = LunaSettings.getInt("uncapped_burn", "ucb_maxBurn");
            return top == null || top <= 0 ? 999f : top;
        } catch (RuntimeException e) {
            return max;
        }
    }
}
