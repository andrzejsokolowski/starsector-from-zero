package fromzero;

import java.awt.Color;

import com.fs.starfarer.api.BaseModPlugin;

import fromzero.ui.LeaderPage;
import oddiszcommons.manage.Manage;

/** Entry point. Every system hangs on the save state and the clock set up here. */
public class FromZeroModPlugin extends BaseModPlugin {

    public static final String MOD_ID = "from_zero";

    @Override
    public void onApplicationLoad() {
        Manage.addPage(MOD_ID, LeaderPage.TAB_NAME, new Color(200, 170, 80), new LeaderPage());
        Clock.onDay(DAILY);
    }

    @Override
    public void onGameLoad(boolean newGame) {
        State.get();
        Clock.install();
        Leader.install();
    }

    private static final Clock.Daily DAILY = Leader::snapshot;
}
