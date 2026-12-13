package fromzero.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.combat.MutableStat;
import com.fs.starfarer.api.combat.StatBonus;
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
 *
 * <p>0.8.0 (the author's fourth round): the numbers sit on a dark panel under the game's section headings (Drive bubble,
 * Consumption, Capacity, Sensors, Crew), and the drive bubble is spelled out: thrust, weight, burn, and every other effect
 * on the fleet's burn.
 */
final class FleetView {

    private static final float CARD_W = 150f;
    private static final float CARD_H = 230f;
    private static final float COL_W = 270f;

    /** The frames' pictures, laid out by {@link #build}, drawn with their modules every frame. */
    private static final List<GridView> views = new ArrayList<>();

    private FleetView() {
    }

    static void build(FromZeroPage.Panel p, float top) {
        views.clear();
        float x = 20f;
        float w = COL_W - 20f;
        float y = top + 4f;
        Flotilla.Totals t = Crew.totals();
        float bottom = p.height() - 60f;
        p.panelBox(x - 8f, y - 6f, COL_W, bottom - y + 6f);

        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        float burn = fleet == null ? 0f : fleet.getFleetData().getBurnLevel();
        p.section("Drive bubble", x, y, w);
        y += Canvas.SECTION_H + 6f;
        float by = y;
        y = line(p, FrameCard.BURN_ICON, "Burn " + Canvas.yellow(FrameCard.num(burn)), x, y, w);
        // 0.8.0 (the author saw "burn 0" with no idea why: being over capacity multiplies burn by 0): what slows the fleet
        // is named under its burn.
        String slowest = slowedBy(fleet);
        if (slowest != null) {
            com.fs.starfarer.api.ui.LabelAPI l = p.text(slowest, Misc.getNegativeHighlightColor(), x + 30f, y - 2f,
                    w - 30f);
            y += Math.max(18f, l.autoSizeToWidth(w - 30f).getHeight()) + 2f;
        }
        float thrust = FleetRules.lastShipThrust + FleetRules.lastFrameThrust;
        float weight = FleetRules.lastShipWeight + FleetRules.lastFrameWeight;
        if (Settings.bubbleBurn() && FleetRules.lastBurn >= 0f) {
            y = line(p, FrameCard.THRUST_ICON, "Thrust " + FrameCard.num(thrust), x, y, w);
            y = line(p, FrameCard.WEIGHT_ICON, "Weight " + Canvas.red(FrameCard.num(weight)), x, y, w);
            p.tip(x, by, w, y - by, burnLines(fleet, burn, thrust, weight));
        } else {
            y = line(p, FrameCard.WEIGHT_ICON, "Frames " + Canvas.red(FrameCard.num(t.weight)), x, y, w);
            p.tip(x, by, w, y - by, "Burn " + FrameCard.num(burn) + ": your slowest ship's.",
                    "Drive bubble burn is off in the From Zero settings.");
        }
        y += 6f;

        // 0.7.0 (FZ-44): supply usage, fuel usage, then storage, crew and fuel capacity, then the sensors.
        p.section("Consumption", x, y, w);
        y += Canvas.SECTION_H + 6f;
        float sy = y;
        y = line(p, FrameCard.SUPPLIES_ICON, FrameCard.one(t.supplies) + " / month", x, y, w);
        y = line(p, FrameCard.FUEL_ICON, FrameCard.one(t.fuelUse) + " / ly", x, y, w);
        p.tip(x, sy, w, y - sy, "Supplies your frames use a month (each frame's own maintenance) and fuel they burn per"
                + " light-year (by their weight).");
        y += 6f;
        p.section("Capacity", x, y, w);
        y += Canvas.SECTION_H + 6f;
        sy = y;
        y = line(p, FrameCard.CARGO_ICON, Canvas.green("+" + FrameCard.num(t.cargo)), x, y, w);
        y = line(p, FrameCard.CREW_ICON, Canvas.green("+" + FrameCard.num(t.crew)), x, y, w);
        y = line(p, FrameCard.FUEL_ICON, Canvas.green("+" + FrameCard.num(t.fuel)), x, y, w);
        p.tip(x, sy, w, y - sy, "Cargo, crew and fuel space your frames add to your fleet.");
        y += 6f;
        p.section("Sensors", x, y, w);
        y += Canvas.SECTION_H + 6f;
        sy = y;
        y = line(p, FrameCard.SENSOR_ICON, Canvas.green("+" + FrameCard.num(t.sensor)), x, y, w);
        y = line(p, FrameCard.PROFILE_ICON, FrameCard.num(t.profile), x, y, w);
        p.tip(x, sy, w, y - sy, "Sensor range your modules add, and the sensor profile your frames add (by their"
                + " weight).");
        y += 6f;
        p.section("Crew", x, y, w);
        y += Canvas.SECTION_H + 6f;
        sy = y;
        int embarked = Crew.embarked();
        String crew = (embarked < t.needed ? Canvas.red(String.valueOf(embarked)) : String.valueOf(embarked)) + " / "
                + t.needed;
        y = line(p, FrameCard.EMBARKED_ICON, crew, x, y, w);
        p.text("Pay: " + Misc.getDGSCredits(Crew.monthlySalary()) + " a month", Misc.getTextColor(), x, y + 2f, w);
        y += 22f;
        p.tip(x, sy, w, y - sy, "Embarked crew / crew your modules need, and what they are paid a month.");

        // The frames.
        float fx = x + COL_W + 16f;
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

    /**
     * The burn tooltip (0.8.0, the author: "What is the total push? What is the total size? ... am I actually heavy right
     * now?"): the sum with its parts, then every other effect on the fleet's burn, such as being over capacity.
     */
    private static String[] burnLines(CampaignFleetAPI fleet, float burn, float thrust, float weight) {
        Catalog c = Catalog.get();
        List<String> out = new ArrayList<>();
        out.add("Burn " + FrameCard.num(burn) + ": how fast your fleet travels.");
        out.add("Drive bubble: thrust " + FrameCard.num(thrust) + " / weight " + FrameCard.num(weight) + " = "
                + Canvas.yellow(FrameCard.one(FleetRules.lastBurn)) + ", at most your fastest ship's burn ("
                + FrameCard.num(FleetRules.lastFastest) + ").");
        out.add("Ships: thrust " + FrameCard.num(FleetRules.lastShipThrust) + ", weight "
                + FrameCard.num(FleetRules.lastShipWeight) + ". A ship weighs " + num(c.shipMass.get("FRIGATE")) + ", "
                + num(c.shipMass.get("DESTROYER")) + ", " + num(c.shipMass.get("CRUISER")) + " or "
                + num(c.shipMass.get("CAPITAL_SHIP")) + " by size (frigate to capital); its thrust is its weight times its"
                + " burn, three times that for a tug such as the Ox.");
        out.add("Frames: thrust " + FrameCard.num(FleetRules.lastFrameThrust) + " from their engines, weight "
                + FrameCard.num(FleetRules.lastFrameWeight) + " with their modules.");
        out.add("More thrust or less weight: a faster fleet.");
        List<String> effects = effects(fleet);
        if (!effects.isEmpty()) {
            out.add("Then, on your whole fleet:");
            out.addAll(effects);
        }
        return out.toArray(new String[0]);
    }

    /** Every fleetwide effect on the fleet's burn, as "Sustained Burn: +5" or "Over capacity: x0.5". */
    private static List<String> effects(CampaignFleetAPI fleet) {
        List<String> out = new ArrayList<>();
        if (fleet == null) return out;
        StatBonus b = fleet.getStats().getFleetwideMaxBurnMod();
        for (Map.Entry<String, MutableStat.StatMod> e : b.getFlatBonuses().entrySet()) {
            float v = e.getValue().getValue();
            if (v != 0f) out.add("    " + name(e) + ": " + colored((v > 0 ? "+" : "") + FrameCard.one(v), v > 0));
        }
        for (Map.Entry<String, MutableStat.StatMod> e : b.getPercentBonuses().entrySet()) {
            float v = e.getValue().getValue();
            if (v != 0f) out.add("    " + name(e) + ": " + colored((v > 0 ? "+" : "") + Math.round(v) + "%", v > 0));
        }
        for (Map.Entry<String, MutableStat.StatMod> e : b.getMultBonuses().entrySet()) {
            float v = e.getValue().getValue();
            if (v != 1f) out.add("    " + name(e) + ": " + colored("x" + FrameCard.two(v), v > 1f));
        }
        return out;
    }

    /** The name of the strongest fleetwide effect that lowers burn (a multiplier under 1 or a minus), or null. */
    private static String slowedBy(CampaignFleetAPI fleet) {
        if (fleet == null) return null;
        StatBonus b = fleet.getStats().getFleetwideMaxBurnMod();
        String worst = null;
        float low = 1f;
        for (Map.Entry<String, MutableStat.StatMod> e : b.getMultBonuses().entrySet()) {
            if (e.getValue().getValue() < low) {
                low = e.getValue().getValue();
                worst = name(e);
            }
        }
        if (worst != null) return worst;
        float minus = 0f;
        for (Map.Entry<String, MutableStat.StatMod> e : b.getFlatBonuses().entrySet()) {
            if (e.getValue().getValue() < minus) {
                minus = e.getValue().getValue();
                worst = name(e);
            }
        }
        return worst;
    }

    private static String name(Map.Entry<String, MutableStat.StatMod> e) {
        String d = e.getValue().getDesc();
        return d == null || d.isEmpty() ? e.getKey() : d;
    }

    private static String colored(String s, boolean good) {
        return good ? Canvas.green(s) : Canvas.red(s);
    }

    private static String num(Float v) {
        return v == null ? "?" : FrameCard.num(v);
    }

    static void draw(FromZeroPage.Panel p, float alpha) {
        for (GridView v : views) v.drawModules(p, alpha, null);
    }

    private static float line(FromZeroPage.Panel p, String icon, String text, float x, float y, float w) {
        return FrameCard.statLine(p, icon, text, x, y, w);
    }
}
