package fromzero;

import com.fs.starfarer.api.BaseModPlugin;

/** Entry point. Every system hangs on the save state and the clock set up here. */
public class FromZeroModPlugin extends BaseModPlugin {

    @Override
    public void onGameLoad(boolean newGame) {
        State.get();
        Clock.install();
    }
}
