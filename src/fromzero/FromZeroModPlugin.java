package fromzero;

import java.awt.Color;
import java.util.Random;

import com.fs.starfarer.api.BaseModPlugin;
import com.fs.starfarer.api.Global;

import fromzero.flotilla.Crew;
import fromzero.flotilla.Modules;
import fromzero.flotilla.Workshop;
import fromzero.frames.Catalog;
import fromzero.shop.Merchants;
import fromzero.ui.FromZeroPage;
import fromzero.yard.Yards;
import oddiszcommons.manage.Manage;

/** Entry point. Every system hangs on the save state and the clock set up here. */
public class FromZeroModPlugin extends BaseModPlugin {

    public static final String MOD_ID = "from_zero";
    /** Nomad Flotilla's mod id: the two mods do the same job and cannot run together (FZ-24). */
    public static final String NOMAD_FLOTILLA = "nomadic_fleet";

    @Override
    public void onApplicationLoad() throws Exception {
        if (Global.getSettings().getModManager().isModEnabled(NOMAD_FLOTILLA)) {
            throw new RuntimeException("From Zero and Nomad Flotilla cannot be used together. Turn one of them off"
                    + " in the launcher's mod list.");
        }
        try {
            Catalog.set(Catalog.parse(Global.getSettings().getMergedJSON(Catalog.FRAMES_PATH),
                    Global.getSettings().getMergedJSON(Catalog.TRAITS_PATH)));
            Modules.set(Modules.parse(Global.getSettings().getMergedJSON(Modules.PATH),
                    Catalog.get().models.keySet()));
        } catch (Exception e) {
            throw new RuntimeException("From Zero: a file in data/config/from_zero is broken: " + e.getMessage(), e);
        }
        Manage.addPage(MOD_ID, FromZeroPage.TAB_NAME, new Color(200, 170, 80), new FromZeroPage());
        Clock.onDay(DAILY);
        Clock.onTick(Crew::economyTick);
    }

    @Override
    public void onGameLoad(boolean newGame) {
        State.get();
        Clock.install();
        Leader.install();
        Feats.install();
        Merchants.update(new Random());
        Workshop.tidy();
        Workshop.giveStart();
        Workshop.refreshFleet();
    }

    private static final Clock.Daily DAILY = () -> {
        Leader.snapshot();
        Feats.scan();
        Merchants.update(new Random());
        Yards.daily();
        Workshop.daily();
    };
}
