package fromzero.flotilla;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.econ.MonthlyReport;
import com.fs.starfarer.api.campaign.econ.MonthlyReport.FDNode;
import com.fs.starfarer.api.impl.campaign.shared.SharedData;

import fromzero.frames.Frames;

/**
 * 0.26.0 (FZ-108, the author: "a mobile VoK research lab could be cool. Can call it "Colonial Research Lab Module""): the
 * module counts as one more Research Facility of Vaults of Knowledge, by its crew. With no Research Facility on a colony it
 * researches alone and takes the Research Databanks from the fleet's cargo. It costs one flat amount a month (the author:
 * "It should be just a flat amount to operate it"). Vaults of Knowledge's own classes are only named in {@link fromzero.compat.VokResearch}, loaded while it is on.
 */
public final class ColonialLabs {

    public static final String MOD = "aotd_vok";
    /** Credits a month for one module with crew at work, whatever it researches and however many work in it. */
    public static final float UPKEEP = 20000f;
    /** Research Facilities that count at most, as in Vaults of Knowledge. */
    public static final int MOST = 8;
    /** Research speed each Research Facility after the first adds, as in Vaults of Knowledge. */
    public static final float EACH = 0.1f;
    private static final String NODE = "fz_colonial_labs";

    private static boolean broken;
    private static long last;

    private ColonialLabs() {
    }

    /** A new game load starts over. */
    public static void clear() {
        broken = false;
        last = 0L;
        if (vok()) call(fromzero.compat.VokResearch::clear);
    }

    private static boolean vok() {
        return !broken && Global.getSettings().getModManager().isModEnabled(MOD);
    }

    /** Working modules, a part-crewed one as its share. */
    public static float labs() {
        return any() ? Flotilla.totals(Frames.owned()).colonial : 0f;
    }

    /** 1.13.3: whether one is aboard at all. Asked twice a second, and most fleets have none to add up. */
    private static boolean any() {
        if (!fromzero.Settings.logisticsHalf()) return false;
        Modules mods = Modules.get();
        for (fromzero.frames.Frame f : Frames.owned()) {
            for (Module m : f.modules()) {
                Modules.Type t = m.type();
                Modules.Family fam = t == null ? null : mods.family(t.family);
                if (fam != null && Modules.COLONIAL.equals(fam.effect)) return true;
            }
        }
        return false;
    }

    /** Modules with crew at work: each costs the whole {@link #UPKEEP}. */
    public static int working() {
        return any() ? Flotilla.totals(Frames.owned()).colonialModules : 0;
    }

    /** What the modules add to the research speed beside {@code colonies} Research Facilities. */
    public static float speed(int colonies, float labs) {
        if (labs <= 0f) return 0f;
        float own = Math.max(0f, Math.min(MOST, colonies) - 1f) * EACH;
        return Math.max(0f, Math.max(0f, Math.min(MOST, colonies + labs) - 1f) * EACH - own);
    }

    /** Twice a second. */
    public static void watch() {
        if (!vok()) return;
        long now = Global.getSector().getClock().getTimestamp();
        float days = last == 0L ? 0f : Global.getSector().getClock().getElapsedDaysSince(last);
        last = now;
        call(() -> fromzero.compat.VokResearch.work(labs(), days));
    }

    /** Before the game is saved: nothing of ours stays in Vaults of Knowledge's data. */
    public static void beforeSave() {
        if (vok()) call(fromzero.compat.VokResearch::settle);
    }

    /** Each economy tick adds its share of the month's upkeep to the monthly report, under Fleet. */
    public static void economyTick() {
        if (!vok()) return;
        int working = working();
        if (working <= 0) return;
        float month = working * UPKEEP;
        MonthlyReport report = SharedData.getData().getCurrentReport();
        FDNode fleetNode = report.getNode(MonthlyReport.FLEET);
        fleetNode.name = "Fleet";
        fleetNode.custom = MonthlyReport.FLEET;
        fleetNode.tooltipCreator = report.getMonthlyReportTooltip();
        FDNode node = report.getNode(fleetNode, NODE);
        node.name = "Colonial Research Lab Modules";
        // The game's own tooltip and no mod class in the saved report.
        node.custom = MonthlyReport.CREW;
        node.tooltipCreator = report.getMonthlyReportTooltip();
        node.upkeep += month / Global.getSettings().getFloat("economyIterPerMonth");
    }

    /** A Vaults of Knowledge version that works differently turns this off for the session instead of ending the game. */
    private static void call(Runnable r) {
        try {
            r.run();
        } catch (RuntimeException | LinkageError e) {
            broken = true;
            Global.getLogger(ColonialLabs.class).error("From Zero: Colonial Research Lab Modules do not work with this"
                    + " version of Vaults of Knowledge", e);
        }
    }
}
