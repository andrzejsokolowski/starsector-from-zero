package fromzero.flotilla;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.econ.MonthlyReport;
import com.fs.starfarer.api.campaign.econ.MonthlyReport.FDNode;
import com.fs.starfarer.api.impl.campaign.shared.SharedData;
import com.fs.starfarer.api.util.Misc;

import fromzero.Settings;
import fromzero.State;
import fromzero.frames.Frames;

/**
 * Embarked crew (FZ-17): crew from the fleet's cargo moved onto the flotilla in units (100 people by default). They
 * work in modules and build them, live in the frames and quarters, and are paid less than combat crew.
 */
public final class Crew {

    public static final String REPORT_NODE = "fz_embarked_crew";

    private Crew() {
    }

    public static int embarked() {
        return State.get().getEmbarked();
    }

    public static Flotilla.Totals totals() {
        return Flotilla.totals(Frames.owned());
    }

    public static int spare() {
        return Flotilla.spare(embarked(), Frames.owned());
    }

    /** Units that can still move in. */
    public static int room() {
        return Math.max(0, totals().housing - embarked());
    }

    private static CargoAPI cargo() {
        return Global.getSector().getPlayerFleet().getCargo();
    }

    /** How many units can be embarked now: crew in cargo and room aboard. */
    public static int canEmbark() {
        return Math.min(room(), (int) Math.floor(cargo().getCrew() / (float) Settings.crewUnit()));
    }

    public static boolean embark(int units) {
        if (units <= 0 || units > canEmbark()) return false;
        cargo().removeCrew(units * Settings.crewUnit());
        State.get().setEmbarked(embarked() + units);
        return true;
    }

    /** Only spare units leave; crew working in modules stays until it is taken out of them. */
    public static boolean disembark(int units) {
        if (units <= 0 || units > spare()) return false;
        State.get().setEmbarked(embarked() - units);
        cargo().addCrew(units * Settings.crewUnit());
        return true;
    }

    /** The game's crew salary per person and month, with extended mode's multiplier. */
    public static float crewSalary() {
        float s = Global.getSettings().getInt("crewSalary");
        if (Misc.isExtended()) s = (int) (s * Global.getSettings().getFloat("ext_crewSalaryMult"));
        return s;
    }

    public static float monthlySalary() {
        // 0.10.0: research's Crew rotation.
        return embarked() * Settings.crewUnit() * crewSalary() * Modules.get().salaryShare
                * Math.max(0f, 1f + fromzero.research.Research.bonus("crewPay"))
                // 1.14.0 (FZ-150): Hollis Brandt.
                * fromzero.captains.Captains.pay();
    }

    /**
     * Each economy tick adds its share of the month's salary to the monthly report, under Fleet, as the game does for
     * its own crew. The payout at the month end pays it.
     */
    public static void economyTick() {
        float salary = monthlySalary();
        if (salary <= 0f) return;
        float f = 1f / Global.getSettings().getFloat("economyIterPerMonth");
        MonthlyReport report = SharedData.getData().getCurrentReport();
        FDNode fleetNode = report.getNode(MonthlyReport.FLEET);
        fleetNode.name = "Fleet";
        fleetNode.custom = MonthlyReport.FLEET;
        fleetNode.tooltipCreator = report.getMonthlyReportTooltip();
        FDNode node = report.getNode(fleetNode, REPORT_NODE);
        node.name = "Embarked crew payroll";
        // The game's own crew tooltip and no mod class in the saved report.
        node.custom = MonthlyReport.CREW;
        node.tooltipCreator = report.getMonthlyReportTooltip();
        node.upkeep += salary * f;
    }
}
