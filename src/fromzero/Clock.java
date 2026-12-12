package fromzero;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignClockAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.listeners.EconomyTickListener;
import org.apache.log4j.Logger;

import java.util.ArrayList;
import java.util.List;

/**
 * The daily and monthly beat every From Zero system hangs on. Added fresh on every game load and
 * never saved, so its code can change between versions without touching saves.
 */
public final class Clock implements EveryFrameScript, EconomyTickListener {

    /** Runs once at the start of every new day. */
    public interface Daily {
        void day();
    }

    /** Runs once at the end of every month, after the game's own month-end economy tick. */
    public interface Monthly {
        void month();
    }

    /** Runs on every economy tick (economyIterPerMonth of them a month), before the month-end payout. */
    public interface Tick {
        void tick();
    }

    private static final Logger LOG = Global.getLogger(Clock.class);
    private static final List<Daily> DAILY = new ArrayList<>();
    private static final List<Monthly> MONTHLY = new ArrayList<>();
    private static final List<Tick> TICKS = new ArrayList<>();

    public static void onTick(Tick hook) {
        if (!TICKS.contains(hook)) TICKS.add(hook);
    }

    /** Day number last seen, or -1 until the first frame after a load. */
    private int lastDay = -1;

    public static void onDay(Daily hook) {
        if (!DAILY.contains(hook)) DAILY.add(hook);
    }

    public static void onMonth(Monthly hook) {
        if (!MONTHLY.contains(hook)) MONTHLY.add(hook);
    }

    /** Adds a new clock to the loaded game. The sector is a new object on every load, so nothing doubles. */
    public static void install() {
        SectorAPI sector = Global.getSector();
        Clock clock = new Clock();
        sector.addTransientScript(clock);
        sector.getListenerManager().addListener(clock, true);
    }

    /** One number per calendar day: it changes exactly when the date does. */
    static int dayNumber(int cycle, int month, int day) {
        return (cycle * 12 + month) * 32 + day;
    }

    @Override
    public void advance(float amount) {
        CampaignClockAPI clock = Global.getSector().getClock();
        int now = dayNumber(clock.getCycle(), clock.getMonth(), clock.getDay());
        if (lastDay < 0) {
            lastDay = now;
            return;
        }
        if (now == lastDay) return;
        lastDay = now;
        for (Daily hook : new ArrayList<>(DAILY)) {
            try {
                hook.day();
            } catch (RuntimeException e) {
                LOG.error("From Zero: a daily update failed", e);
            }
        }
    }

    @Override
    public void reportEconomyTick(int iterIndex) {
        for (Tick hook : new ArrayList<>(TICKS)) {
            try {
                hook.tick();
            } catch (RuntimeException e) {
                LOG.error("From Zero: an economy tick update failed", e);
            }
        }
    }

    @Override
    public void reportEconomyMonthEnd() {
        for (Monthly hook : new ArrayList<>(MONTHLY)) {
            try {
                hook.month();
            } catch (RuntimeException e) {
                LOG.error("From Zero: a monthly update failed", e);
            }
        }
    }

    @Override
    public boolean isDone() {
        return false;
    }

    @Override
    public boolean runWhilePaused() {
        return false;
    }
}
