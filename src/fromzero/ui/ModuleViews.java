package fromzero.ui;

import java.awt.Color;

import org.lwjgl.input.Keyboard;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.util.Misc;

import fromzero.Leader;
import fromzero.Settings;
import fromzero.flotilla.Crew;
import fromzero.flotilla.Flotilla;
import fromzero.flotilla.Workshop;

/**
 * The Crew page of the From Zero tab (FZ-17, FZ-20). 0.4.0: embarked crew as a row of crew icons like the marines of a
 * raid; left click embarks one, right click disembarks one, Shift for ten.
 */
final class ModuleViews {

    private static final float ICON = 28f;
    private static final float STEP = 22f;
    private static final Color WORKING = Color.WHITE;
    private static final Color SPARE = new Color(255, 230, 150);
    private static final Color ROOM = new Color(120, 120, 120);

    private ModuleViews() {
    }

    /** {x, y, w, h} of the icon rows, laid out by {@link #crewPage}. */
    static float[] strip;

    static void crewPage(FromZeroPage.Panel p, float top) {
        float x = 20f;
        float w = Math.min(760f, p.width() - 40f);
        Flotilla.Totals t = Crew.totals();
        int unit = Settings.crewUnit();
        int embarked = Crew.embarked();
        int spare = Crew.spare();
        float y = top;
        p.heading("Embarked crew", x, y, w);
        y += 30f;
        int slots = Math.max(embarked, t.housing);
        int perRow = Math.max(1, (int) ((w - ICON) / STEP) + 1);
        int rows = Math.max(1, (slots + perRow - 1) / perRow);
        float h = rows * (ICON + 4f);
        strip = new float[] {x, y, w, h};
        p.box(x - 4f, y - 4f, w + 8f, h + 8f, Canvas.CARD, Canvas.CARD_EDGE);
        String people = FrameCard.num(embarked * (float) unit);
        p.tip(x - 4f, y - 4f, w + 8f, h + 8f,
                "Aboard: " + embarked + " (" + people + " people). Room for " + t.housing + ".",
                "Working in modules: " + t.working + ". Spare, building: " + spare + ".",
                "Left click: embark one. Right click: disembark one. Hold Shift for 10.",
                "One embarked crew is " + unit + " crew from your cargo.");
        y += h + 14f;
        int inCargo = Global.getSector().getPlayerFleet().getCargo().getCrew();
        p.text("Aboard " + embarked + " of " + t.housing + ". Working " + t.working + ", spare " + spare + ".",
                Misc.getTextColor(), x, y, w);
        y += 20f;
        p.text("Pay: " + Misc.getDGSCredits(Crew.monthlySalary()) + " a month. Crew in your cargo: "
                + FrameCard.num(inCargo) + ".", Misc.getTextColor(), x, y, w);
        y += 28f;
        p.button("crew_fill", "Fill every module", x, y, 180f, 28f, spare > 0 && ModuleBoard.lacking() > 0);
        p.tip(x, y, 180f, 28f, "Puts spare crew into modules that lack crew.");
        y += 46f;

        p.heading("Your fleet", x, y, w);
        y += 28f;
        FleetMemberAPI carrier = carrier();
        p.text("The flotilla adds " + FrameCard.num(t.cargo) + " cargo, " + FrameCard.num(t.fuel) + " fuel and "
                + FrameCard.num(t.crew) + " crew space" + (carrier == null ? "." : " to " + carrier.getShipName() + "."),
                Misc.getTextColor(), x, y, w);
        y += 20f;
        p.text("It burns " + FrameCard.one(t.fuelUse) + " fuel per light-year and adds " + FrameCard.num(t.profile)
                + " to the fleet's sensor profile.", Misc.getTextColor(), x, y, w);
    }

    /** The icons, every frame: working crew, spare crew, then empty room. */
    static void drawStrip(Canvas c, float alpha) {
        if (strip == null) return;
        Flotilla.Totals t = Crew.totals();
        int embarked = Crew.embarked();
        int working = Math.min(embarked, t.working);
        int slots = Math.max(embarked, t.housing);
        int perRow = Math.max(1, (int) ((strip[2] - ICON) / STEP) + 1);
        SpriteAPI icon = GridView.crewIcon();
        for (int i = 0; i < slots; i++) {
            float cx = strip[0] + ICON / 2f + (i % perRow) * STEP;
            float cy = strip[1] + ICON / 2f + (i / perRow) * (ICON + 4f);
            Color tint = i < working ? WORKING : i < embarked ? SPARE : ROOM;
            c.drawSprite(icon, cx, cy, ICON, ICON, 0f, tint, alpha * (i < embarked ? 1f : 0.7f));
        }
    }

    /** A click on the icons: left embarks, right disembarks, Shift ten at a time. True when used. */
    static boolean click(FromZeroPage.Panel p, int button, float x, float y) {
        if (strip == null || x < strip[0] - 4f || y < strip[1] - 4f || x > strip[0] + strip[2] + 4f
                || y > strip[1] + strip[3] + 4f) {
            return false;
        }
        boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
        int n = shift ? 10 : 1;
        if (button == 0) {
            n = Math.min(n, Crew.canEmbark());
            if (n > 0 && Crew.embark(n)) {
                Global.getSoundPlayer().playUISound("ui_cargo_crew", 1f, 1f);
                p.say("Embarked " + n + ".", Misc.getPositiveHighlightColor());
            } else {
                Global.getSoundPlayer().playUISound("ui_button_disabled_pressed", 1f, 1f);
                p.say(Crew.room() <= 0 ? "No room aboard." : "Not enough crew in your cargo.",
                        Misc.getNegativeHighlightColor());
            }
        } else {
            n = Math.min(n, Crew.spare());
            if (n > 0 && Crew.disembark(n)) {
                Global.getSoundPlayer().playUISound("ui_cargo_crew_drop", 1f, 1f);
                p.say("Disembarked " + n + ".", Misc.getPositiveHighlightColor());
            } else {
                Global.getSoundPlayer().playUISound("ui_button_disabled_pressed", 1f, 1f);
                p.say("Only spare crew can leave.", Misc.getNegativeHighlightColor());
            }
        }
        Workshop.refreshFleet();
        p.rebuild();
        return true;
    }

    private static FleetMemberAPI carrier() {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet == null) return null;
        FleetMemberAPI leader = Leader.inFleet();
        if (leader != null) return leader;
        return fleet.getFlagship();
    }
}
