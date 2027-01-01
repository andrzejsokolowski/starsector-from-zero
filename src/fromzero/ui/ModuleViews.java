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
    /**
     * 0.7.0 (the author: "the idle ones ... let's go back to yellow, but make them yellow", and empty room "fully grayed
     * out"): spare crew in a clear yellow, empty room gray.
     */
    private static final Color SPARE = new Color(255, 222, 40);
    private static final Color ROOM = new Color(90, 90, 90);
    private static final Color METER_BG = new Color(12, 16, 24, 255);
    private static final Color ROOM_METER = new Color(150, 150, 150, 255);
    private static final float METER_H = 24f;

    private ModuleViews() {
    }

    /** {x, y, w, h} of the icon rows, laid out by {@link #crewPage}. */
    static float[] strip;
    /** 1.13.3: the crew at work and the room aboard when the page was built; every change builds it again. */
    private static int stripWorking;
    private static int stripHousing;

    static void crewPage(FromZeroPage.Panel p, float top) {
        float x = 20f;
        float w = Math.min(760f, p.width() - 40f);
        Flotilla.Totals t = Crew.totals();
        stripWorking = t.working;
        stripHousing = t.housing;
        int unit = Settings.crewUnit();
        int embarked = Crew.embarked();
        int spare = Crew.spare();
        float y = top;
        p.heading("Embarked crew", x, y, w);
        y += 30f;
        // 0.7.0 (the author: "3 meters, embarked, free crew, and remaining capacity"), all against the room aboard.
        int room = Math.max(0, t.housing - embarked);
        float scale = Math.max(1, Math.max(t.housing, embarked));
        // 0.20.0 (FZ-84): every embarked crew costs stability.
        // 0.22.0 (the author: "Can be raised by entertainment decks, certain captains and research upgrades"; frames
        // house nobody by themselves since 0.21.8).
        float each = Math.abs(fromzero.flotilla.Stores.crewStability(1));
        y = meter(p, "Embarked", embarked + " / " + t.housing, embarked / scale, FrameCard.CREW_TINT, x, y, w,
                "How many embarked crew you have, and how many your Quarters have room for.",
                each < 0.001f ? "Embarked crew don't lower your stability." : "Embarked crew: -"
                        + FrameCard.two(each).replaceAll("0$", "") + " stability each, "
                        + Canvas.red("-" + FrameCard.short1(Math.abs(fromzero.flotilla.Stores.crewStability(embarked)))) + " in total.");
        // 0.22.0 (the author: "stability should be displayed on the crew page as well").
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.get();
        float stab = fromzero.flotilla.Stores.stability();
        Color sc = stab >= mods.stabilityBase ? Misc.getPositiveHighlightColor()
                : stab >= mods.stabilityBase - 2f ? Misc.getHighlightColor() : Misc.getNegativeHighlightColor();
        y = meter(p, "Stability", FrameCard.num(stab) + " / " + FrameCard.num(mods.stabilityMax), stab / mods.stabilityMax,
                sc, x, y, w, StoresBoard.stabilityLines());
        y = meter(p, "Free crew", String.valueOf(spare), spare / scale, SPARE, x, y, w,
                "Embarked crew who don't work in a module. Only free crew can disembark.");
        y = meter(p, "Room left", String.valueOf(room), room / scale, ROOM_METER, x, y, w,
                "How many more crew you have room for.");
        y += 8f;
        // 0.17.0 (FZ-78, the author: "A legend explaining the icon as well as "Click here to add/remove crew""): how the
        // bar works, said on the page, not only in its tooltip.
        p.marked(Canvas.yellow("Click the bar to add or remove crew:") + " left click to embark one, right click to disembark"
                + " one. Hold Shift for 10.", Misc.getTextColor(), x, y, w);
        y += 24f;
        int slots = Math.max(embarked, t.housing);
        int perRow = Math.max(1, (int) ((w - ICON) / STEP) + 1);
        int rows = Math.max(1, (slots + perRow - 1) / perRow);
        float h = rows * (ICON + 4f);
        strip = new float[] {x, y, w, h};
        p.box(x - 4f, y - 4f, w + 8f, h + 8f, Canvas.CARD, Canvas.CARD_EDGE);
        String people = FrameCard.num(embarked * (float) unit);
        p.tip(x - 4f, y - 4f, w + 8f, h + 8f,
                "You have " + embarked + " embarked crew (" + people + " people) and room for " + t.housing + ".",
                "Working in modules: " + t.working + ". Free: " + spare + ".",
                "Left click to embark one, right click to disembark one. Hold Shift for 10.",
                "One embarked crew is " + unit + " crew from your cargo.");
        y += h + 10f;
        // The legend: one icon of each kind, drawn by drawStrip, with its meaning.
        float lw = w / 3f;
        legend = new float[] {x, y};
        p.label("Working in a module", Misc.getTextColor(), x + ICON + 4f, y + 4f, lw - ICON - 8f, 20f,
                com.fs.starfarer.api.ui.Alignment.LMID, com.fs.starfarer.api.ui.Fonts.DEFAULT_SMALL);
        p.label("Free, not working in a module", Misc.getTextColor(), x + lw + ICON + 4f, y + 4f, lw - ICON - 8f, 20f,
                com.fs.starfarer.api.ui.Alignment.LMID, com.fs.starfarer.api.ui.Fonts.DEFAULT_SMALL);
        p.label("Empty place", Misc.getTextColor(), x + 2f * lw + ICON + 4f, y + 4f, lw - ICON - 8f, 20f,
                com.fs.starfarer.api.ui.Alignment.LMID, com.fs.starfarer.api.ui.Fonts.DEFAULT_SMALL);
        y += ICON + 10f;
        int inCargo = Global.getSector().getPlayerFleet().getCargo().getCrew();
        p.text("Pay: " + Misc.getDGSCredits(Crew.monthlySalary()) + " a month. Crew in your cargo: "
                + FrameCard.num(inCargo) + ".", Misc.getTextColor(), x, y, w);
    }

    /** A labelled bar, filled to {@code share} in {@code col}, its number on top. Returns the y under it. */
    private static float meter(FromZeroPage.Panel p, String name, String value, float share, Color col, float x, float y,
            float w, String... tip) {
        float labelW = 110f;
        float bx = x + labelW;
        float bw = w - labelW;
        p.label(name, Misc.getTextColor(), x, y + 2f, labelW - 8f, 20f, com.fs.starfarer.api.ui.Alignment.LMID,
                com.fs.starfarer.api.ui.Fonts.DEFAULT_SMALL);
        p.box(bx, y, bw, METER_H, METER_BG, Canvas.CARD_EDGE);
        float fill = Math.max(0f, Math.min(1f, share)) * (bw - 4f);
        if (fill > 0f) p.box(bx + 2f, y + 2f, fill, METER_H - 4f, new Color(col.getRed(), col.getGreen(), col.getBlue(),
                200), null);
        p.label(value, Color.WHITE, bx, y + 2f, bw, 20f, com.fs.starfarer.api.ui.Alignment.MID,
                com.fs.starfarer.api.ui.Fonts.DEFAULT_SMALL);
        p.tip(x, y, w, METER_H, tip);
        return y + METER_H + 6f;
    }

    /** The icons, every frame: working crew, spare crew, then empty room. */
    static void drawStrip(Canvas c, float alpha) {
        if (strip == null) return;
        int embarked = Crew.embarked();
        int working = Math.min(embarked, stripWorking);
        int slots = Math.max(embarked, stripHousing);
        int perRow = Math.max(1, (int) ((strip[2] - ICON) / STEP) + 1);
        SpriteAPI icon = GridView.crewIcon();
        // 0.7.0: idle crew and empty room are tinted on a light gray icon, so the yellow is a clear yellow.
        SpriteAPI plain = whiteCrewIcon();
        if (plain == null) plain = icon;
        for (int i = 0; i < slots; i++) {
            float cx = strip[0] + ICON / 2f + (i % perRow) * STEP;
            float cy = strip[1] + ICON / 2f + (i / perRow) * (ICON + 4f);
            if (i < working) c.drawSprite(icon, cx, cy, ICON, ICON, 0f, WORKING, alpha);
            else if (i < embarked) c.drawSprite(plain, cx, cy, ICON, ICON, 0f, SPARE, alpha);
            else c.drawSprite(plain, cx, cy, ICON, ICON, 0f, ROOM, alpha * 0.55f);
        }
        if (legend != null) {
            float lw = strip[2] / 3f;
            float ly = legend[1] + ICON / 2f;
            c.drawSprite(icon, legend[0] + ICON / 2f, ly, ICON, ICON, 0f, WORKING, alpha);
            c.drawSprite(plain, legend[0] + lw + ICON / 2f, ly, ICON, ICON, 0f, SPARE, alpha);
            c.drawSprite(plain, legend[0] + 2f * lw + ICON / 2f, ly, ICON, ICON, 0f, ROOM, alpha * 0.55f);
        }
    }

    /** 0.17.0 (FZ-78): {x, y} of the legend under the icons. */
    static float[] legend;

    private static SpriteAPI whiteCrewIcon() {
        try {
            return Global.getSettings().getSprite("fz_ui", "crew_white");
        } catch (RuntimeException e) {
            return null;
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
                p.say(n + " crew embarked.", Misc.getPositiveHighlightColor());
            } else {
                Global.getSoundPlayer().playUISound("ui_button_disabled_pressed", 1f, 1f);
                p.say(Crew.room() <= 0 ? "There's no room for more crew." : "You don't have enough crew in your cargo.",
                        Misc.getNegativeHighlightColor());
            }
        } else {
            n = Math.min(n, Crew.spare());
            if (n > 0 && Crew.disembark(n)) {
                Global.getSoundPlayer().playUISound("ui_cargo_crew_drop", 1f, 1f);
                p.say(n + " crew disembarked.", Misc.getPositiveHighlightColor());
            } else {
                Global.getSoundPlayer().playUISound("ui_button_disabled_pressed", 1f, 1f);
                p.say("Only free crew can disembark.", Misc.getNegativeHighlightColor());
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
