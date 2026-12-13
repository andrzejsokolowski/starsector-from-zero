package fromzero.ui;

import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.util.Misc;

import fromzero.Settings;
import fromzero.flotilla.Crew;
import fromzero.flotilla.Flotilla;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Frames;
import fromzero.hullmods.FleetRules;

/**
 * The Fleet page (0.5.0, FZ-49): what the frames add up to, the fleet's burn, the embarked crew, and every frame with its
 * modules; a click on a frame opens it on the Frames page.
 */
final class FleetView {

    private static final float CARD_W = 150f;
    private static final float CARD_H = 230f;

    /** The frames' pictures, laid out by {@link #build}, drawn with their modules every frame. */
    private static final List<GridView> views = new ArrayList<>();

    private FleetView() {
    }

    static void build(FromZeroPage.Panel p, float top) {
        views.clear();
        float x = 20f;
        float w = 260f;
        float y = top + 4f;
        Flotilla.Totals t = Crew.totals();

        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        float burn = fleet == null ? 0f : fleet.getFleetData().getBurnLevel();
        float by = y;
        y = line(p, FrameCard.BURN_ICON, "Burn " + FrameCard.num(burn), x, y, w);
        if (Settings.bubbleBurn() && FleetRules.lastBurn >= 0f) {
            p.tip(x, by, w, y - by, "Drive bubble burn " + FrameCard.one(FleetRules.lastBurn) + ".",
                    "Every ship pushes with its size times its burn, ships with a tow cable three times as hard, and"
                            + " every frame with its own engines. The fleet moves at the total push over the total size"
                            + " and weight, never faster than its fastest ship.");
        }
        y = line(p, FrameCard.WEIGHT_ICON, Canvas.red(FrameCard.num(t.weight)), x, y, w);
        p.tip(x, y - 22f, w, 22f, "Weight of every frame with its modules.");
        y += 6f;
        // 0.7.0 (FZ-44, the author: "supply usage goes first, then fuel usage, then storage capacity, then crew
        // capacity, and finally fuel capacity"), then the sensors, in the campaign panel's colors.
        float sy = y;
        y = line(p, FrameCard.SUPPLIES_ICON, FrameCard.one(t.supplies) + " / month", x, y, w);
        y = line(p, FrameCard.FUEL_ICON, FrameCard.one(t.fuelUse) + " / ly", x, y, w);
        p.tip(x, sy, w, y - sy, "Supplies the frames use a month and fuel they burn per light-year.");
        y += 6f;
        sy = y;
        y = line(p, FrameCard.CARGO_ICON, Canvas.green("+" + FrameCard.num(t.cargo)), x, y, w);
        y = line(p, FrameCard.CREW_ICON, Canvas.green("+" + FrameCard.num(t.crew)), x, y, w);
        y = line(p, FrameCard.FUEL_ICON, Canvas.green("+" + FrameCard.num(t.fuel)), x, y, w);
        p.tip(x, sy, w, y - sy, "Cargo, crew and fuel space the frames add to your fleet.");
        y += 6f;
        sy = y;
        y = line(p, FrameCard.SENSOR_ICON, Canvas.green("+" + FrameCard.num(t.sensor)), x, y, w);
        y = line(p, FrameCard.PROFILE_ICON, FrameCard.num(t.profile), x, y, w);
        p.tip(x, sy, w, y - sy, "Sensor range the frames' modules add, and the sensor profile the frames add.");
        y += 6f;
        sy = y;
        int embarked = Crew.embarked();
        String crew = (embarked < t.needed ? Canvas.red(String.valueOf(embarked)) : String.valueOf(embarked)) + " / "
                + t.needed;
        y = line(p, FrameCard.EMBARKED_ICON, crew, x, y, w);
        p.tip(x, sy, w, y - sy, "Embarked crew / crew the modules need.");
        p.text("Pay: " + Misc.getDGSCredits(Crew.monthlySalary()) + " a month", Misc.getGrayColor(), x, y + 2f, w);

        // The frames.
        float fx = x + w + 30f;
        float fw = p.width() - fx - 20f;
        int perRow = Math.max(1, (int) ((fw + 10f) / (CARD_W + 10f)));
        int i = 0;
        for (Frame f : Frames.owned()) {
            float cx = fx + (i % perRow) * (CARD_W + 10f);
            float cy = top + 4f + (i / perRow) * (CARD_H + 10f);
            if (cy + CARD_H > p.height() - 60f) break;
            p.toggle("fleetframe:" + f.id, "", cx, cy, CARD_W, CARD_H, false);
            GridView v = GridView.at(f, cx + 6f, cy + 6f, CARD_W - 12f, CARD_H - 50f);
            if (v != null) {
                v.addPicture(p);
                views.add(v);
            }
            Catalog.Model m = f.model();
            p.label(f.name, Canvas.GOLD, cx + 4f, cy + CARD_H - 42f, CARD_W - 8f, 18f, Alignment.MID, Fonts.DEFAULT_SMALL);
            p.label(m == null ? f.model : m.name, Misc.getGrayColor(), cx + 4f, cy + CARD_H - 23f, CARD_W - 8f, 18f,
                    Alignment.MID, Fonts.DEFAULT_SMALL);
            i++;
        }
    }

    static void draw(FromZeroPage.Panel p, float alpha) {
        for (GridView v : views) v.drawModules(p, alpha, null);
    }

    private static float line(FromZeroPage.Panel p, String icon, String text, float x, float y, float w) {
        return FrameCard.statLine(p, icon, text, x, y, w);
    }
}
