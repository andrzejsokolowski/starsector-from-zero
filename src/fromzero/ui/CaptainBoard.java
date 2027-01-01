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
 * 1.14.0 (FZ-150): the Captains page: every captain of this sector as a card with both effects, the hired ones first, the
 * others with their price and the world they wait on. 1.0.1 (FZ-121, the author: "assigned from a small portrait on each
 * frame under the frames menu"): also the portrait of a frame's captain and the list to pick one from, both on the Frames
 * page.
 */
final class CaptainBoard {

    private static final float M = 20f;
    private static final float GAP = 8f;
    private static final float CARD_H = 116f;
    private static final float PORTRAIT = 84f;
    private static final float SIDE = 190f;
    /** What {@link UpgradeBoard#picking} says while the Frames page shows {@link #picker}. */
    static final String PICKING = "captain";
    /** Clicking a frame's captain portrait: this and the frame's id. */
    static final String PICK = "cap_pick:";

    private final FromZeroPage.Panel p;
    /** Rows of cards scrolled past. */
    private int skip;
    private boolean end;
    private int skipPick;
    /** The last captain is in view: the wheel goes no further down. */
    private boolean pickEnd;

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
        float w = (width - 2 * M - GAP * (cols - 1)) / cols;
        int rows = (list.size() + cols - 1) / cols;
        int fit = Math.max(1, (int) ((bottom - y + GAP) / (CARD_H + GAP)));
        // The buttons take a strip at the bottom once there are more rows than fit.
        if (rows > fit) fit = Math.max(1, (int) ((bottom - 34f - y + GAP) / (CARD_H + GAP)));
        skip = Math.max(0, Math.min(skip, rows - fit));
        end = skip >= rows - fit;
        for (int i = skip * cols; i < Math.min(list.size(), (skip + fit) * cols); i++) {
            card(list.get(i), M + (i % cols) * (w + GAP), y + (i / cols - skip) * (CARD_H + GAP), w, null);
        }
        if (rows > fit) {
            p.button("cap_up", "Up", M, bottom - 28f, 80f, 24f, skip > 0);
            p.button("cap_down", "Down", M + 84f, bottom - 28f, 80f, 24f, !end);
        }
    }

    /** The mouse wheel over the page. */
    void scroll(int dir) {
        if (dir > 0 || !end) skip = Math.max(0, skip - dir);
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
        int fit = Math.max(1, (int) ((bottom - y + GAP) / (CARD_H + GAP)));
        if (list.size() > fit) fit = Math.max(1, (int) ((bottom - 38f - y + GAP) / (CARD_H + GAP)));
        skipPick = Math.max(0, Math.min(skipPick, list.size() - fit));
        pickEnd = skipPick >= list.size() - fit;
        for (int i = skipPick; i < Math.min(list.size(), skipPick + fit); i++) {
            card(list.get(i).def(), x, y + (i - skipPick) * (CARD_H + GAP), w, f);
        }
        if (list.size() > fit) {
            p.button("cap_pup", "Up", x, bottom - 32f, 80f, 24f, skipPick > 0);
            p.button("cap_pdown", "Down", x + 84f, bottom - 32f, 80f, 24f, !pickEnd);
        }
    }

    /** The mouse wheel over {@link #picker}. */
    void scrollPicker(int dir) {
        if (dir > 0 || !pickEnd) skipPick = Math.max(0, skipPick - dir);
    }

    /** Opening the list for another frame starts it from the top. */
    void startPicker() {
        skipPick = 0;
    }

    /**
     * One captain: portrait, name, both effects, then their frame (hired) or their price and home world. With {@code pick}
     * a button gives them that frame.
     */
    private void card(CaptainDefs.Def d, float x, float y, float w, Frame pick) {
        Captain c = Captains.get(d.id);
        boolean hired = c != null && c.hired;
        boolean current = pick != null && hired && pick.id.equals(c.frameId);
        p.box(x, y, w, CARD_H, hired ? Canvas.CARD : Canvas.ROW, current ? Canvas.BTN_EDGE : Canvas.CARD_EDGE);
        String path = Captains.portraitPath(d);
        if (path != null) p.picture(path, x + 8f, y + (CARD_H - PORTRAIT) / 2f, PORTRAIT, PORTRAIT);
        float tx = x + PORTRAIT + 20f;
        float tw = w - (tx - x) - SIDE - 20f;
        p.text(d.name(), hired ? Canvas.GOLD : Misc.getTextColor(), tx, y + 6f, tw);
        float ty = y + 26f;
        for (String line : effects(d).subList(0, 2)) {
            ty += Math.max(18f, p.marked(line, Misc.getTextColor(), tx, ty, tw).autoSizeToWidth(tw).getHeight()) + 1f;
        }
        List<String> tip = new ArrayList<>();
        if (hired) tip.addAll(now(c));
        if (!d.note.isEmpty()) tip.add(d.note);
        if (!tip.isEmpty()) p.tip(tx, y, tw, CARD_H, tip.toArray(new String[0]));

        float bx = x + w - SIDE - 8f;
        if (!hired) {
            boolean poor = Global.getSector().getPlayerFleet().getCargo().getCredits().get() < d.hire;
            String price = Misc.getDGSCredits(d.hire);
            p.marked(poor ? Canvas.red(price) : Canvas.yellow(price), Misc.getTextColor(), bx, y + 8f, SIDE);
            MarketAPI home = Captains.homeMarket(d);
            String world = home == null ? "" : home.getName();
            boolean planet = home != null && home.getPrimaryEntity() instanceof com.fs.starfarer.api.campaign.PlanetAPI;
            com.fs.starfarer.api.ui.LabelAPI at = p.text("Hire " + (planet ? "on " : "at ") + world, Misc.getTextColor(),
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
        } else if ("cap_pup".equals(a)) {
            skipPick = Math.max(0, skipPick - 1);
        } else if ("cap_pdown".equals(a)) {
            skipPick++;
        } else if ("cap_up".equals(a)) {
            skip = Math.max(0, skip - 1);
        } else if ("cap_down".equals(a)) {
            skip++;
        } else {
            return false;
        }
        return true;
    }
}
