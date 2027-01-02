package fromzero.ui;

import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.util.Misc;

import fromzero.captains.Captain;
import fromzero.captains.CaptainDefs;
import fromzero.captains.Captains;
import fromzero.frames.Frame;
import fromzero.frames.Frames;

/**
 * 1.14.0 (FZ-150): the Captains page: every captain of this sector with both effects, the hired ones first, the others with
 * their price and the world they wait on. 1.0.1 (FZ-121, the author: "assigned from a small portrait on each
 * frame under the frames menu"): also the portrait of a frame's captain and the list to pick one from, both on the Frames
 * page. 2.0.0 (FZ-158, the author: "a scrollable list instead of up/down thing ... hover over the skills to find out what it
 * does ... icons for the skills that they have and have dedicated slots"): both lists scroll with the wheel and a bar, and
 * each effect is an icon in a slot with its text as the tooltip.
 */
final class CaptainBoard {

    private static final float M = 20f;
    private static final float GAP = 8f;
    private static final float CARD_H = 116f;
    private static final float PORTRAIT = 84f;
    private static final float SIDE = 190f;
    /** An effect's slot, and where it starts after the effect's name. */
    private static final float SLOT = 38f;
    private static final float LABEL_W = 156f;
    private static final float BAR_W = 9f;
    /** What {@link UpgradeBoard#picking} says while the Frames page shows {@link #picker}. */
    static final String PICKING = "captain";
    /** Clicking a frame's captain portrait: this and the frame's id. */
    static final String PICK = "cap_pick:";

    private final FromZeroPage.Panel p;
    private final Bar all = new Bar();
    private final Bar pickBar = new Bar();

    CaptainBoard(FromZeroPage.Panel p) {
        this.p = p;
    }

    void build(float top) {
        float width = p.width();
        float bottom = p.height() - 60f;
        List<CaptainDefs.Def> list = new ArrayList<>();
        for (Captain c : Captains.hired()) list.add(c.def());
        int hired = list.size();
        list.addAll(Captains.waiting());
        float y = top + 4f;
        p.section("Captains", M, y, width - 2 * M);
        y += Canvas.SECTION_H + 4f;
        // FZ-150, the author: "i dont know If i saw the place where to hire the foremen".
        p.text("Hired: " + hired + " of " + list.size() + "."
                + (hired < list.size() ? " To hire a captain, go to their world and talk to them through the comm directory." : "")
                + " You can give each captain a frame on the Frames page.",
                Misc.getTextColor(), M, y, width - 2 * M);
        y += 26f;
        int cols = width >= 1300f ? 2 : 1;
        int rows = (list.size() + cols - 1) / cols;
        all.fit(rows, bottom - y);
        float w = (width - 2 * M - (all.scrolls() ? BAR_W + 6f : 0f) - GAP * (cols - 1)) / cols;
        for (int i = all.first * cols; i < Math.min(list.size(), (all.first + all.shown) * cols); i++) {
            card(list.get(i), M + (i % cols) * (w + GAP), y + (i / cols - all.first) * (CARD_H + GAP), w, null);
        }
        all.draw(width - M - BAR_W, y);
    }

    /** A list of cards that scrolls by whole rows: the wheel, or its bar on the right (drag the thumb or click the bar). */
    private final class Bar {
        int first;
        int shown;
        private int rows;
        private float x, top, h, thumbTop, thumbLen;
        private float dragAt = Float.NaN;

        void fit(int rows, float room) {
            this.rows = rows;
            shown = Math.max(1, (int) ((room + GAP) / (CARD_H + GAP)));
            first = Math.max(0, Math.min(first, rows - shown));
            h = shown * (CARD_H + GAP) - GAP;
        }

        boolean scrolls() {
            return rows > shown;
        }

        void draw(float x, float top) {
            this.x = x;
            this.top = top;
            if (!scrolls()) return;
            thumbLen = Math.max(24f, h * shown / rows);
            thumbTop = top + (h - thumbLen) * first / (rows - shown);
            p.box(x, top, BAR_W, h, new java.awt.Color(0, 0, 0, 200), Canvas.CARD_EDGE);
            p.box(x + 1f, thumbTop, BAR_W - 2f, thumbLen, Misc.getDarkPlayerColor(), Misc.getBasePlayerColor());
        }

        boolean move(int to) {
            int was = first;
            first = Math.max(0, Math.min(to, rows - shown));
            return first != was;
        }

        boolean press(float mx, float my) {
            if (!scrolls() || mx < x - 3f || mx > x + BAR_W + 3f || my < top || my > top + h) return false;
            dragAt = my >= thumbTop && my <= thumbTop + thumbLen ? my - thumbTop : thumbLen / 2f;
            drag(my);
            return true;
        }

        boolean drag(float my) {
            if (Float.isNaN(dragAt) || !scrolls() || h <= thumbLen) return false;
            float part = Math.max(0f, Math.min(1f, (my - dragAt - top) / (h - thumbLen)));
            return move(Math.round(part * (rows - shown)));
        }
    }

    /** The mouse wheel over the page, or over {@link #picker}. */
    void scroll(int dir, boolean picking) {
        Bar b = picking ? pickBar : all;
        b.move(b.first - dir);
    }

    /** A press on the list's scroll bar. */
    boolean onPress(int button, float x, float y, boolean picking) {
        return button == 0 && (picking ? pickBar : all).press(x, y);
    }

    /** True when dragging the thumb moved the list. */
    boolean onMouse(float y, boolean picking) {
        return (picking ? pickBar : all).drag(y);
    }

    void onRelease() {
        all.dragAt = Float.NaN;
        pickBar.dragAt = Float.NaN;
    }

    // ---- 1.0.1 (FZ-121): a frame's captain on the Frames page ----

    /**
     * The portrait of a frame's captain as a button, the base game's empty portrait in the player's color when it has none
     * (as on the base game's fleet screen).
     */
    static void portrait(Canvas c, Frame f, float x, float y, float size) {
        Captain cap = Captains.of(f);
        c.button(PICK + f.id, "", x, y, size, size, true);
        String path = cap == null ? null : Captains.portraitPath(cap.def());
        boolean drawn = path != null && c.picture(path, x + 3f, y + 3f, size - 6f, size - 6f);
        if (!drawn) {
            c.picture(Global.getSettings().getSpriteName("misc", "default_portrait"), x + 3f, y + 3f, size - 6f, size - 6f,
                    Misc.getBasePlayerColor());
        }
        List<String> tip = new ArrayList<>();
        if (cap == null) {
            tip.add("No captain");
            tip.add("Click to choose a captain for this frame.");
        } else {
            tip.add(Canvas.yellow(cap.name()));
            tip.addAll(effects(cap.def()));
            tip.addAll(now(cap));
            tip.add("Click to choose a different captain.");
        }
        c.tip(x, y, size, size, tip.toArray(new String[0]));
    }

    /** Both effects, their names in yellow. */
    private static List<String> effects(CaptainDefs.Def d) {
        List<String> out = new ArrayList<>();
        out.add(Canvas.yellow(CaptainDefs.PILOT) + " " + d.pilot());
        out.add(Canvas.yellow(CaptainDefs.FLEET) + " " + d.fleet());
        if (!d.note.isEmpty()) out.add(d.note);
        return out;
    }

    /** What changes with time: Varro's days, Lucky Fen's coin, Old Ione's years and the stability Hana Kurose goes by. */
    private static List<String> now(Captain c) {
        List<String> out = new ArrayList<>();
        Frame f = Frames.find(c.frameId);
        if (f == null || Captains.power() <= 0f) return out;
        if (Captains.VARRO.equals(c.id) && Captains.winDays() > 0f) {
            int left = (int) Math.ceil(Captains.winDays());
            out.add(Canvas.green("Working faster for " + left + (left == 1 ? " more day." : " more days.")));
        } else if (Captains.FEN.equals(c.id) && c.coin != 0) {
            out.add(c.coin > 0 ? Canvas.green("This month is a good one.") : Canvas.red("This month is a bad one."));
        } else if (Captains.HANA.equals(c.id)) {
            float better = Captains.happy();
            out.add("Your stability is " + Captains.stabilityLevel + ", so modules on " + f.name + " work "
                    + (better > 0f ? Canvas.green(FrameCard.short1(better * 100f) + "% better") + "." : "as usual."));
        } else if (Captains.CASPIAN.equals(c.id) && Captains.biggest(f) != null) {
            out.add("Biggest module: " + Captains.biggest(f).type().name + ".");
        } else if (Captains.IONE.equals(c.id)) {
            int years = Captains.served(c);
            out.add("She has commanded " + f.name + " for " + (years == 0 ? "less than a year." : years + (years == 1 ? " year." : " years.")));
        }
        return out;
    }

    /** Your captains to pick one for the frame, where its picture was: its own first, then those without a frame. */
    void picker(Frame f, float x, float y, float w, float h) {
        float bottom = y + h;
        p.panelBox(x - 8f, y - 8f, w + 16f, h + 8f);
        p.heading("Captain for " + f.name, x, y + 3f, w - 200f);
        p.button("upg_back", "Back to the frame", x + w - 190f, y, 190f, 30f, true);
        y += 40f;
        List<Captain> list = new ArrayList<>(Captains.hired());
        if (list.isEmpty()) {
            p.text("You don't have any captains yet.", Misc.getTextColor(), x, y + 6f, w - 200f);
            p.button("open_captains", "See all captains", x + w - 190f, y, 190f, 30f, true);
            return;
        }
        list.sort(java.util.Comparator.comparingInt(c -> f.id.equals(c.frameId) ? 0 : Frames.find(c.frameId) == null ? 1 : 2));
        pickBar.fit(list.size(), bottom - y);
        float cw = w - (pickBar.scrolls() ? BAR_W + 6f : 0f);
        for (int i = pickBar.first; i < Math.min(list.size(), pickBar.first + pickBar.shown); i++) {
            card(list.get(i).def(), x, y + (i - pickBar.first) * (CARD_H + GAP), cw, f);
        }
        pickBar.draw(x + w - BAR_W, y);
    }

    /** Opening the list for another frame starts it from the top. */
    void startPicker() {
        pickBar.first = 0;
    }

    /**
     * One captain: portrait, name, a slot for each effect, then their frame (hired) or their price and home world. With
     * {@code pick} a button gives them that frame.
     */
    private void card(CaptainDefs.Def d, float x, float y, float w, Frame pick) {
        Captain c = Captains.get(d.id);
        boolean hired = c != null && c.hired;
        boolean current = pick != null && hired && pick.id.equals(c.frameId);
        p.box(x, y, w, CARD_H, hired ? Canvas.CARD : Canvas.ROW, current ? Canvas.BTN_EDGE : Canvas.CARD_EDGE);
        String path = Captains.portraitPath(d);
        if (path != null) p.picture(path, x + 8f, y + (CARD_H - PORTRAIT) / 2f, PORTRAIT, PORTRAIT);
        float tx = x + PORTRAIT + 20f;
        float bx = x + w - SIDE - 8f;
        p.text(d.name(), hired ? Canvas.GOLD : Misc.getTextColor(), tx, y + 6f, bx - tx - 8f);
        if (!d.note.isEmpty()) p.tip(tx, y + 4f, bx - tx - 8f, 22f, d.note);
        slot(d, hired ? c : null, true, tx, y + 28f);
        slot(d, hired ? c : null, false, tx, y + 28f + SLOT + 4f);

        if (!hired) {
            boolean poor = Global.getSector().getPlayerFleet().getCargo().getCredits().get() < d.hire;
            String price = Misc.getDGSCredits(d.hire);
            p.marked(poor ? Canvas.red(price) : Canvas.yellow(price), Misc.getTextColor(), bx, y + 8f, SIDE);
            MarketAPI home = Captains.homeMarket(d);
            String world = home == null ? "" : home.getName();
            boolean planet = home != null && home.getPrimaryEntity() instanceof com.fs.starfarer.api.campaign.PlanetAPI;
            com.fs.starfarer.api.ui.LabelAPI at = p.text("Find " + (planet ? "on " : "at ") + world, Misc.getTextColor(),
                    bx, y + 30f, SIDE);
            if (home != null && home.getFaction() != null) {
                at.setHighlight(world);
                at.setHighlightColors(home.getFaction().getBaseUIColor());
            }
            float sy = y + 30f + Math.max(18f, at.autoSizeToWidth(SIDE).getHeight()) + 2f;
            if (home != null && home.getStarSystem() != null) {
                p.text(home.getStarSystem().getNameWithNoType() + " system", Misc.getGrayColor(), bx, sy, SIDE);
                sy += 20f;
            }
            // 1.16.0 (FZ-156): the Sephira Conclave's captains.
            String needs = Captains.needs(d);
            if (needs != null) {
                p.marked(Canvas.red("Needs a relationship of " + Math.round(d.minRel * 100f)), Misc.getTextColor(), bx, sy, SIDE);
                p.tip(bx, y, SIDE, CARD_H, needs, "Then fly to " + world + " and talk to " + d.name() + " through its comm directory.");
                return;
            }
            p.tip(bx, y, SIDE, CARD_H, "To hire " + d.name() + ", fly to " + world + " and talk to them through its comm directory.");
            return;
        }
        Frame f = c.frameId == null ? null : Frames.find(c.frameId);
        p.text(f == null ? "No frame" : f.name, f == null ? Misc.getGrayColor() : Misc.getTextColor(), bx, y + 8f, SIDE);
        p.tip(bx, y + 4f, SIDE, 24f, f != null ? d.name() + " commands " + f.name + "."
                : d.name() + " needs a frame. Without one, neither of their effects work.");
        if (pick == null) return;
        float by = y + CARD_H - 36f;
        if (current) {
            p.button("cap_off:" + c.id, "Remove", bx, by, SIDE, 28f, true);
            p.tip(bx, by, SIDE, 28f, "Leaves " + pick.name + " without a captain. " + d.name() + " still works for you.");
        } else {
            p.button("cap_on:" + c.id, "Assign", bx, by, SIDE, 28f, true);
            Captain now = Captains.of(pick);
            if (f != null) {
                p.tip(bx, by, SIDE, 28f, now == null ? f.name + " will be left without a captain."
                        : now.name() + " will take over " + f.name + ".");
            }
        }
    }

    /** One effect: its name, and its icon in a slot. The whole line shows what it does. */
    private void slot(CaptainDefs.Def d, Captain hired, boolean pilot, float x, float y) {
        String name = pilot ? CaptainDefs.PILOT : CaptainDefs.FLEET;
        p.label(name, Misc.getTextColor(), x, y, LABEL_W, SLOT, com.fs.starfarer.api.ui.Alignment.LMID, com.fs.starfarer.api.ui.Fonts.DEFAULT_SMALL);
        float sx = x + LABEL_W;
        p.box(sx, y, SLOT, SLOT, new java.awt.Color(0, 0, 0, 255), Canvas.BTN_EDGE);
        String icon = Captains.skillPath(d, pilot);
        if (icon != null) p.picture(icon, sx + 1f, y + 1f, SLOT - 2f, SLOT - 2f);
        List<String> tip = new ArrayList<>();
        tip.add(Canvas.yellow(name) + " " + (pilot ? d.pilot() : d.fleet()));
        if (hired != null && (pilot || Captains.VARRO.equals(d.id))) tip.addAll(now(hired));
        p.tip(x, y, LABEL_W + SLOT, SLOT, tip.toArray(new String[0]));
    }

    private static Captain find(String id) {
        for (Captain c : Captains.hired()) if (c.id.equals(id)) return c;
        return null;
    }

    /** This page's actions. False when the action is not one of them. */
    boolean act(String a) {
        if (!a.startsWith("cap_")) return false;
        if (a.startsWith("cap_on:")) {
            Captain c = find(a.substring(7));
            Frame f = p.selectedFrameOrNull();
            if (c != null && f != null) {
                Captain before = Captains.of(f);
                Captains.command(c, f.id);
                Frame other = before == null ? null : Frames.find(before.frameId);
                p.say(c.name() + " now commands " + f.name + "." + (other == null ? "" : " " + before.name()
                        + " now commands " + other.name + "."), Misc.getPositiveHighlightColor());
                p.stopPicking();
            }
        } else if (a.startsWith("cap_off:")) {
            Captain c = find(a.substring(8));
            Frame f = c == null ? null : Frames.find(c.frameId);
            if (f != null) {
                Captains.command(c, null);
                p.say(c.name() + " no longer commands " + f.name + ".", Misc.getHighlightColor());
                p.stopPicking();
            }
        } else {
            return false;
        }
        return true;
    }
}
