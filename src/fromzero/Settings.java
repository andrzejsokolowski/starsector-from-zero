package fromzero;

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
}
