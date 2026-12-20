package fromzero.console;

import org.lazywizard.console.Console;

import fromzero.Settings;

/** 0.21.0 (FZ-96): every From Zero command is about frames and logistics, so none works while that half is off. */
final class Off {

    private Off() {
    }

    /** True (and says so) while frames and logistics are turned off in LunaLib. */
    static boolean logistics() {
        if (Settings.logisticsHalf()) return false;
        Console.showMessage(Settings.LOGISTICS_OFF);
        return true;
    }
}
