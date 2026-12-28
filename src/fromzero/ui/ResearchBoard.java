package fromzero.ui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.util.Misc;

import fromzero.RuleHooks;
import fromzero.req.GamePlayer;
import fromzero.req.Requirement;
import fromzero.research.Research;
import fromzero.research.ResearchDefs;
import fromzero.research.ResearchJob;

/**
 * 0.10.0 (FZ-37): the Research page. Left: points a day, the queue and the next ring's study. Middle: the tree, rings
 * left to right and branches top to bottom. Right: the chosen node.
 */
final class ResearchBoard {

    private static final float M = 20f;
    private static final float LEFT_W = 250f;
    // 0.17.2: 250 (was 270), so six ring columns are wide enough for two-line names such as "Spatial quantum compression".
    private static final float CARD_W = 250f;
    private static final float NODE_H = 34f;
    private static final float NODE_GAP = 5f;
    private static final float COL_MIN = 112f;
    private static final float BRANCH_W = 64f;

    private final FromZeroPage.Panel p;
    /** The node shown on the right, kept between visits. */
    private static String chosen = "m_medfab";
    /** The first ring shown when the tree is wider than the page. */
    private static int firstRing;

    ResearchBoard(FromZeroPage.Panel p) {
        this.p = p;
    }

    void build(float top) {
        float width = p.width();
        float height = p.height() - 60f;
        ResearchDefs defs = ResearchDefs.get();
        // 1.13.2 (FZ-147): right after the battle that opened a tier too, before the next day.
        Research.dropPointless();

        // ---- Left: points, queue, next ring ----
        float x = M;
        float y = top + 4f;
        p.section("Research", x, y, LEFT_W);
        y += Canvas.SECTION_H;
        p.panelBox(x, y, LEFT_W, height - y);
        float ix = x + 8f;
        float iw = LEFT_W - 16f;
        y += 8f;
        float rate = Research.pointsPerDay();
        if (rate > 0f) {
            p.marked(Canvas.green("+" + FrameCard.one(rate)) + " research a day", Misc.getTextColor(), ix, y, iw);
        } else {
            p.text(RuleHooks.crew(1) > 0 ? "Put crew in a lab to start researching." : "Put a lab on a frame to start researching.", Misc.getNegativeHighlightColor(), ix, y, iw);
        }
        p.tip(ix, y, iw, 20f, "The embarked crew in your labs earn research points every day.",
                "You can find labs in the Research category on the Modules page.");
        y += 26f;

        ResearchDefs.Ring next = Research.nextRing();
        // 1.1.0 (FZ-124): a tier that takes goods needs more room under the queue.
        float gate = next != null && next.stock != null && Research.ringKnown(next) ? 176f : 150f;
        List<ResearchJob> q = Research.queue();
        p.text("Queue", Canvas.GOLD, ix, y, iw);
        y += 20f;
        if (q.isEmpty()) {
            p.text("The queue is empty.", Misc.getGrayColor(), ix, y, iw);
            y += 20f;
        }
        for (int i = 0; i < q.size(); i++) {
            if (y + 44f > height - gate) {
                p.text("And " + (q.size() - i) + " more.", Misc.getGrayColor(), ix, y, iw);
                y += 20f;
                break;
            }
            ResearchJob j = q.get(i);
            float total = Research.points(j);
            p.box(ix, y, iw, 40f, Canvas.ROW, Canvas.CARD_EDGE);
            float frac = Math.max(0f, Math.min(1f, j.progress / total));
            if (frac > 0f) p.box(ix + 1f, y + 36f, (iw - 2f) * frac, 3f, Misc.getPositiveHighlightColor(), null);
            p.text(Research.name(j), i == 0 ? Misc.getTextColor() : Misc.getGrayColor(), ix + 6f, y + 2f, iw - 68f);
            int days = Research.daysLeft(j);
            String when = days < 0 ? "stopped" : days + (days == 1 ? " day" : " days");
            p.text(FrameCard.num(j.progress) + " / " + FrameCard.num(total) + ", " + when, Misc.getGrayColor(),
                    ix + 6f, y + 18f, iw - 68f);
            // 0.27.0 (FZ-111).
            String stays = Research.cannotLead(j);
            p.button("rup:" + i, "^", ix + iw - 56f, y + 8f, 24f, 24f, i > 0 && stays == null);
            p.tip(ix + iw - 56f, y + 8f, 24f, 24f, stays == null ? ModuleBoard.UP_TIP : new String[] {stays});
            p.button("rcancel:" + i, "x", ix + iw - 28f, y + 8f, 24f, 24f, true);
            // 1.7.0 (FZ-132): the later steps behind it go too.
            List<String> also = new ArrayList<>();
            for (ResearchJob o : Research.dependents(j)) also.add(Research.name(o));
            p.tip(ix + iw - 28f, y + 8f, 24f, 24f, (j.progress <= 0f ? "Cancel it and get back everything you paid."
                    : "Cancel it. You'll lose the progress and everything you paid.")
                    + (also.isEmpty() ? "" : " This also cancels " + String.join(", ", also) + "."));
            y += 44f;
        }

        // The next ring and how it opens.
        y = Math.max(y + 8f, height - gate);
        if (next != null && !Research.ringKnown(next)) {
            // 0.11.1 (FZ-37): a hidden ring shows its hint, not its gate. A study shows its item only when you have one.
            p.text("Next tier: " + UNKNOWN, Misc.getGrayColor(), ix, y, iw);
            y += 20f;
            boolean met = next.feat.isEmpty() || next.feat.met(GamePlayer.INSTANCE);
            com.fs.starfarer.api.ui.LabelAPI h = p.text(next.hint.isEmpty() ? UNKNOWN : next.hint,
                    met ? Misc.getPositiveHighlightColor() : Misc.getHighlightColor(), ix, y, iw);
            y += Math.max(20f, h.autoSizeToWidth(iw).getHeight()) + 4f;
            if ((met || next.either) && next.needsStudy()) {
                ResearchJob studying = Research.queued(ResearchJob.STUDY, next.id);
                if (studying != null) {
                    p.text("The study is already in the queue.", Misc.getGrayColor(), ix, y, iw);
                } else {
                    for (int k = 0; k < next.studies.size() && y + 28f < height; k++) {
                        ResearchDefs.Study s = next.studies.get(k);
                        if (Research.have(s) < 1) continue;
                        String why = Research.cannotStudy(next, s);
                        p.button("rstudy:" + next.id + ":" + k, "Study " + Research.studyLabel(s), ix, y, iw, 26f,
                                why == null);
                        p.tip(ix, y, iw, 26f, "This takes " + FrameCard.num(next.points) + " research points and uses up "
                                + Research.studyName(s) + ".", why == null ? Canvas.green("Ready.") : Canvas.red(why));
                        y += 30f;
                    }
                }
            }
        } else if (next != null) {
            p.text("Next tier: " + next.name, next.color, ix, y, iw);
            y += 20f;
            if (!next.feat.isEmpty()) {
                for (Requirement r : next.feat.list()) {
                    boolean met = r.met(GamePlayer.INSTANCE);
                    p.marked(met ? Canvas.green(r.text(GamePlayer.INSTANCE)) : Canvas.red(r.text(GamePlayer.INSTANCE)),
                            Misc.getTextColor(), ix, y, iw);
                    y += 20f;
                }
            }
            // 0.17.0 (FZ-79): an "either" ring opens with the feat above or a study below.
            if (next.either && next.needsStudy() && !next.feat.isEmpty()) {
                p.text("or", Misc.getGrayColor(), ix, y, iw);
                y += 20f;
            }
            if (next.needsStudy()) {
                ResearchJob studying = Research.queued(ResearchJob.STUDY, next.id);
                if (studying != null) {
                    p.text("The study is already in the queue.", Misc.getGrayColor(), ix, y, iw);
                    y += 20f;
                } else {
                    if (next.stock != null) y = stock(next, ix, y, iw);
                    for (int k = 0; k < next.studies.size() && y + 28f < height; k++) {
                        ResearchDefs.Study s = next.studies.get(k);
                        String why = Research.cannotStudy(next, s);
                        p.button("rstudy:" + next.id + ":" + k, "Study " + Research.studyLabel(s), ix, y, iw, 26f,
                                why == null);
                        p.tip(ix, y, iw, 26f, "This takes " + FrameCard.num(next.points) + " research points and uses up "
                                + Research.studyName(s) + " (you have " + Research.have(s) + ").",
                                why == null ? Canvas.green("Ready.") : Canvas.red(why));
                        y += 30f;
                    }
                }
            }
        } else {
            p.text("You've opened every research tier.", Canvas.GOLD, ix, y, iw);
        }

        // ---- Right: the chosen node ----
        float cx = width - M - CARD_W;
        float cy = top + 4f;
        ResearchDefs.Node node = defs.node(chosen);
        if (node == null && !defs.nodes.isEmpty()) node = defs.nodes.values().iterator().next();
        ResearchDefs.Ring nodeRing = node == null ? null : defs.ring(node.ring);
        boolean hidden = node != null && !Research.ringKnown(nodeRing);
        p.section(node == null ? "Node" : hidden ? UNKNOWN : node.name, cx, cy, CARD_W);
        cy += Canvas.SECTION_H;
        p.panelBox(cx, cy, CARD_W, height - cy);
        cy += 8f;
        float kx = cx + 8f;
        float kw = CARD_W - 16f;
        if (hidden) {
            com.fs.starfarer.api.ui.LabelAPI nk = p.text(LOCKED, Misc.getGrayColor(), kx, cy, kw);
            cy += Math.max(22f, nk.autoSizeToWidth(kw).getHeight() + 6f);
            if (!nodeRing.hint.isEmpty()) p.text(nodeRing.hint, Misc.getHighlightColor(), kx, cy, kw);
        } else if (node != null) {
            ResearchDefs.Ring r = defs.ring(node.ring);
            ResearchDefs.Branch b = defs.branch(node.branch);
            p.text(r.name + ", " + b.name, r.color, kx, cy, kw);
            cy += 22f;
            // 0.17.0 (FZ-79): the lore first, in gray, then what it does ("Unlock: ...").
            if (!node.lore.isEmpty()) {
                com.fs.starfarer.api.ui.LabelAPI lo = p.text(node.lore, Misc.getGrayColor(), kx, cy, kw);
                cy += Math.max(20f, lo.autoSizeToWidth(kw).getHeight()) + 6f;
            }
            for (String line : Research.effectLines(node)) {
                com.fs.starfarer.api.ui.LabelAPI d = p.text(line, Misc.getTextColor(), kx, cy, kw);
                cy += Math.max(20f, d.autoSizeToWidth(kw).getHeight()) + 2f;
            }
            List<String> items = Research.itemLines(node);
            if (!items.isEmpty()) cy += 4f;
            for (String line : items) {
                com.fs.starfarer.api.ui.LabelAPI d = p.text(line, Misc.getPositiveHighlightColor(), kx, cy, kw);
                cy += Math.max(16f, d.autoSizeToWidth(kw).getHeight()) + 2f;
            }
            cy += 6f;
            p.marked(Canvas.yellow(FrameCard.num(node.points)) + " research points", Misc.getTextColor(), kx, cy, kw);
            cy += 22f;
            // 1.7.0 (FZ-132): and the step before it that is missing.
            List<String> locks = new ArrayList<>();
            if (!Research.ringOpen(r)) locks.add("You haven't opened the " + r.name + " tier yet.");
            if (!Research.isDone(node.id) && Research.missing(node) != null) locks.add(Research.missing(node));
            for (String line : locks) {
                com.fs.starfarer.api.ui.LabelAPI d = p.text(line, Misc.getNegativeHighlightColor(), kx, cy, kw);
                cy += Math.max(20f, d.autoSizeToWidth(kw).getHeight()) + 2f;
            }
            if (Research.isDone(node.id)) {
                p.text("Researched.", Canvas.GOLD, kx, cy, kw);
            } else {
                cy += FrameCard.costIcons(p, node.cost(), GamePlayer.INSTANCE, kx, cy, kw) + 6f;
                ResearchJob in = Research.queued(ResearchJob.NODE, node.id);
                if (in != null) {
                    p.text("It's in the queue.", Misc.getPositiveHighlightColor(), kx, cy, kw);
                } else {
                    String why = Research.cannotStart(node);
                    p.button("rstart", "Research", kx, cy, kw, 30f, why == null);
                    if (why != null) p.tip(kx, cy, kw, 30f, why);
                }
            }
        }

        // ---- Middle: the tree ----
        float tx = M + LEFT_W + 14f;
        float tw = cx - 14f - tx;
        float colsW = tw - BRANCH_W;
        int rings = defs.rings.size();
        int fit = Math.max(1, Math.min(rings, (int) (colsW / COL_MIN)));
        firstRing = Math.max(0, Math.min(firstRing, rings - fit));
        float colW = colsW / fit;
        float hy = top + 4f;
        if (fit < rings) {
            p.button("rring_prev", "<", tx, hy, 26f, 22f, firstRing > 0);
            p.button("rring_next", ">", tx + 30f, hy, 26f, 22f, firstRing + fit < rings);
        }
        for (int c = 0; c < fit; c++) {
            ResearchDefs.Ring r = defs.rings.get(firstRing + c);
            float rx = tx + BRANCH_W + c * colW;
            boolean open = Research.ringOpen(r);
            boolean known = Research.ringKnown(r);
            p.box(rx + 2f, hy, colW - 4f, 22f, new Color(0, 0, 0, 235), open ? r.color : Canvas.CARD_EDGE);
            p.label(known ? r.name : UNKNOWN, open ? r.color : Misc.getGrayColor(), rx + 2f, hy, colW - 4f, 22f,
                    Alignment.MID, Fonts.DEFAULT_SMALL);
            p.tip(rx + 2f, hy, colW - 4f, 22f, ringTip(r));
        }
        float ry = hy + 30f;
        float rowsH = height - ry;
        // Each branch row has one line per research line (0.17.0, FZ-79: a node sits on its own line in every ring).
        int[] most = new int[defs.branches.size()];
        int total = 0;
        // 0.25.1 (FZ-103): no Cabin branch while the leader ship is off.
        List<ResearchDefs.Branch> rows = new ArrayList<>(defs.branches);
        rows.removeIf(b -> !Research.shown(b.id));
        for (ResearchDefs.Branch b : rows) {
            int m = defs.lines(b.id);
            most[b.index] = m;
            total += m;
        }
        int branches = rows.size();
        // 0.17.2 (FZ-79, the author: "Instead of fitting everything into one screen, you can just make the screen
        // scrollable"): nodes always keep their full height, so two-line names fit; when the lines do not all fit, the
        // tree scrolls by lines (the wheel over the tree, or the scroll bar on its right edge: click or drag).
        float nodeH = NODE_H;
        int visible = Math.max(1, (int) ((rowsH - branches * 12f) / (nodeH + NODE_GAP)));
        scrolls = visible < total;
        int skipLeft = 0;
        if (scrolls) {
            firstLine = Math.max(0, Math.min(firstLine, total - visible));
            skipLeft = firstLine;
        } else {
            firstLine = 0;
        }
        treeTop = ry;
        treeLeft = tx;
        totalLines = total;
        visibleLines = visible;
        barX = tx + tw + 3f;
        barTop = ry;
        barH = height - ry;
        if (scrolls) {
            float thumbH = Math.max(24f, barH * visible / total);
            float thumbY = barTop + (barH - thumbH) * firstLine / Math.max(1, total - visible);
            thumbTop = thumbY;
            thumbLen = thumbH;
            p.box(barX, barTop, BAR_W, barH, new Color(0, 0, 0, 200), Canvas.CARD_EDGE);
            p.box(barX + 1f, thumbY, BAR_W - 2f, thumbH, Misc.getDarkPlayerColor(), Misc.getBasePlayerColor());
        }
        float bottom = height;
        for (ResearchDefs.Branch b : rows) {
            int from = Math.min(most[b.index], skipLeft);
            skipLeft -= from;
            int lines = most[b.index] - from;
            if (lines <= 0) continue;
            // Only whole lines that fit.
            int room = (int) ((bottom - ry - 8f) / (nodeH + NODE_GAP));
            if (room <= 0) break;
            lines = Math.min(lines, room);
            float rowH = lines * (nodeH + NODE_GAP) + 8f;
            p.box(tx, ry, tw, rowH, new Color(0, 0, 0, 200), Canvas.CARD_EDGE);
            p.label(b.name, Canvas.GOLD, tx + 4f, ry, BRANCH_W - 8f, rowH, Alignment.LMID, Fonts.DEFAULT_SMALL);
            for (int c = 0; c < fit; c++) {
                ResearchDefs.Ring r = defs.rings.get(firstRing + c);
                List<ResearchDefs.Node> cell = defs.at(r.id, b.id);
                float nx = tx + BRANCH_W + c * colW + 2f;
                for (ResearchDefs.Node n : cell) {
                    if (n.line < from || n.line >= from + lines) continue;
                    float ny = ry + 4f + (n.line - from) * (nodeH + NODE_GAP);
                    nodeBox(n, r, nx, ny, colW - 4f, nodeH);
                }
            }
            ry += rowH + 4f;
        }
    }

    /** 1.1.0 (FZ-124): the goods that open the tier: how much is in, and buttons to put more in. Returns the y under it. */
    private float stock(ResearchDefs.Ring r, float x, float y, float w) {
        int in = Research.stocked(r);
        int can = Research.canStock(r);
        int have = (int) Math.floor(GamePlayer.INSTANCE.commodity(r.stock.commodity));
        String name = Research.stockName(r);
        p.box(x, y, w, 24f, Canvas.ROW, Canvas.CARD_EDGE);
        if (in > 0) p.box(x + 1f, y + 20f, (w - 2f) * in / r.stock.amount, 3f, Misc.getPositiveHighlightColor(), null);
        FrameCard.statLine(p, Global.getSettings().getCommoditySpec(r.stock.commodity).getIconName(),
                FrameCard.num(in) + " / " + FrameCard.num(r.stock.amount) + " " + name, x + 4f, y + 1f, w - 8f);
        String what = "Put in " + FrameCard.num(r.stock.amount) + " " + name + " to open the " + r.name + " tier.";
        String there = GamePlayer.stored(r.stock.commodity, false);
        boolean inStorage = there != null && there.startsWith(FrameCard.num(have) + " ");
        String mine = "You have " + (inStorage ? there : FrameCard.num(have) + (there == null ? "" : ", including " + there))
                + ". What you put in is used up.";
        p.tip(x, y, w, 24f, what, mine);
        y += 28f;
        float bw = (w - 8f) / 3f;
        int[] steps = {100, 1000, can};
        for (int i = 0; i < steps.length; i++) {
            boolean all = i == steps.length - 1;
            float bx = x + i * (bw + 4f);
            p.button("rstock:" + r.id + ":" + (all ? "all" : String.valueOf(steps[i])), all ? "All" : "+" + FrameCard.num(steps[i]),
                    bx, y, bw, 26f, all ? can > 0 : can >= steps[i]);
            p.tip(bx, y, bw, 26f, all && can > 0 ? "Put in " + FrameCard.num(can) + " " + name + "." : what, mine);
        }
        y += 30f;
        p.text("or", Misc.getGrayColor(), x, y, w);
        return y + 20f;
    }

    static final String UNKNOWN = "???";
    /** 0.21.8 (the author: "Research with ??? should show ..."): his words, on a hidden node's card and tooltip. */
    static final String LOCKED = "Research the appropriate Era to unlock this research.";
    /** Lines the mouse wheel moves the tree by, a notch. */
    private static final int WHEEL_LINES = 2;
    private static final float BAR_W = 9f;
    /** 0.11.1: the first node line shown when the tree is taller than the page. */
    private static int firstLine;
    private boolean scrolls;
    private float treeTop;
    private float treeLeft;
    private int totalLines;
    private int visibleLines;
    private float barX;
    private float barTop;
    private float barH;
    private float thumbTop;
    private float thumbLen;
    /** While the scroll bar's thumb is held: where in the thumb it was taken; NaN when not held. */
    private float dragAt = Float.NaN;

    /** The mouse wheel over the tree moves it two lines. */
    boolean onScroll(int dir, float x, float y) {
        if (!scrolls || y < treeTop || x < treeLeft) return false;
        firstLine = Math.max(0, Math.min(totalLines - visibleLines, firstLine - dir * WHEEL_LINES));
        return true;
    }

    /** A press on the scroll bar: on the thumb it takes it, elsewhere the thumb jumps there. True when the tree moved. */
    boolean onPress(int button, float x, float y) {
        if (!scrolls || button != 0 || x < barX - 3f || x > barX + BAR_W + 3f || y < barTop || y > barTop + barH) {
            return false;
        }
        if (y >= thumbTop && y <= thumbTop + thumbLen) {
            dragAt = y - thumbTop;
            return true;
        }
        dragAt = thumbLen / 2f;
        return moveThumb(y);
    }

    /** The mouse moved: a held thumb follows it. True when the tree moved. */
    boolean onMouse(float x, float y) {
        return !Float.isNaN(dragAt) && moveThumb(y);
    }

    void onRelease(int button, float x, float y) {
        dragAt = Float.NaN;
    }

    private boolean moveThumb(float y) {
        float room = barH - thumbLen;
        int span = totalLines - visibleLines;
        if (room <= 0f || span <= 0) return false;
        float frac = Math.max(0f, Math.min(1f, (y - dragAt - barTop) / room));
        int line = Math.round(frac * span);
        if (line == firstLine) return false;
        firstLine = line;
        return true;
    }

    /** One node: its name, colored by state, with a bar while it is researched. */
    private void nodeBox(ResearchDefs.Node n, ResearchDefs.Ring r, float x, float y, float w, float h) {
        boolean done = Research.isDone(n.id);
        ResearchJob in = Research.queued(ResearchJob.NODE, n.id);
        boolean open = Research.ringOpen(r);
        boolean ready = !done && in == null && Research.cannotStart(n) == null;
        p.toggle("rnode:" + n.id, "", x, y, w, h, n.id.equals(chosen));
        if (!Research.ringKnown(r)) {
            p.label(UNKNOWN, Misc.getGrayColor(), x + 3f, y, w - 6f, h, Alignment.MID, Fonts.DEFAULT_SMALL);
            p.tip(x, y, w, h, r.hint.isEmpty() ? new String[] {UNKNOWN, LOCKED} : new String[] {UNKNOWN, LOCKED, r.hint});
            return;
        }
        Color c = done ? Canvas.GOLD : in != null ? Misc.getPositiveHighlightColor()
                : open ? (ready ? Misc.getTextColor() : new Color(180, 180, 180)) : Misc.getGrayColor();
        // A name that would need a third line (Spatial quantum compression) takes the smaller font, so it stays inside.
        String font = wrapLines(n.name, Fonts.DEFAULT_SMALL, w - 6f) > 2 ? Fonts.VICTOR_10 : Fonts.DEFAULT_SMALL;
        p.label(n.name, c, x + 2f, y, w - 4f, h, Alignment.MID, font);
        if (in != null) {
            float frac = Math.max(0f, Math.min(1f, in.progress / n.points));
            p.box(x + 2f, y + h - 4f, (w - 4f) * Math.max(0.03f, frac), 2f, Misc.getPositiveHighlightColor(), null);
        }
        List<String> tip = new ArrayList<>();
        tip.add(Canvas.yellow(n.name));
        tip.addAll(Research.effectLines(n));
        for (String line : Research.itemLines(n)) tip.add(Canvas.green(line));
        if (!done && Research.missing(n) != null) tip.add(Canvas.red(Research.missing(n)));
        tip.add(done ? Canvas.yellow("Researched.") : in != null ? "It's in the queue." : FrameCard.num(n.points) + " research points.");
        p.tip(x, y, w, h, tip.toArray(new String[0]));
    }

    /** How many lines the text takes when its words are wrapped at this width. */
    private static int wrapLines(String text, String font, float width) {
        float space = Global.getSettings().computeStringWidth(" ", font);
        int lines = 1;
        float line = 0f;
        for (String word : text.split(" ")) {
            float ww = Global.getSettings().computeStringWidth(word, font);
            if (line > 0f && line + space + ww > width) {
                lines++;
                line = ww;
            } else {
                line += (line > 0f ? space : 0f) + ww;
            }
        }
        return lines;
    }

    private static String[] ringTip(ResearchDefs.Ring r) {
        List<String> out = new ArrayList<>();
        if (!Research.ringKnown(r)) {
            out.add(UNKNOWN);
            if (!r.hint.isEmpty()) out.add(r.hint);
            return out.toArray(new String[0]);
        }
        out.add(r.name + (Research.ringOpen(r) ? " is open." : " isn't open yet."));
        if (r.index == 0 || Research.ringOpen(r)) return out.toArray(new String[0]);
        if (!r.feat.isEmpty()) {
            for (Requirement q : r.feat.list()) out.add("Needs " + q.text(GamePlayer.INSTANCE));
        }
        if (r.stock != null) {
            out.add("You can open it by putting in " + FrameCard.num(r.stock.amount) + " " + Research.stockName(r) + ".");
        }
        if (r.needsStudy()) {
            StringBuilder sb = new StringBuilder(r.stock != null ? "You can also open it by studying " : "You can open it by studying ");
            for (int i = 0; i < r.studies.size(); i++) {
                if (i > 0) sb.append(" or ");
                sb.append(Research.studyPhrase(r.studies.get(i)));
            }
            out.add(sb + ". This takes " + FrameCard.num(r.points) + " research points and uses up the item.");
        }
        return out.toArray(new String[0]);
    }

    /** This page's actions. False when the action is not one of them. */
    boolean act(String a) {
        if (a.startsWith("rnode:")) {
            chosen = a.substring(6);
        } else if ("rstart".equals(a)) {
            ResearchDefs.Node n = ResearchDefs.get().node(chosen);
            if (n != null && Research.start(n)) {
                p.say("Added to the queue: " + n.name + ".", Misc.getPositiveHighlightColor());
                Global.getSoundPlayer().playUISound("ui_button_pressed", 1f, 1f);
            }
        } else if (a.startsWith("rup:")) {
            int i = Integer.parseInt(a.substring(4));
            List<ResearchJob> q = Research.queue();
            if (i > 0 && i < q.size()) fromzero.flotilla.Workshop.moveUp(q, q.get(i), !ModuleBoard.shift());
        } else if (a.startsWith("rcancel:")) {
            int i = Integer.parseInt(a.substring(8));
            List<ResearchJob> q = Research.queue();
            if (i >= 0 && i < q.size()) {
                ResearchJob j = q.get(i);
                boolean back = j.progress <= 0f;
                StringBuilder where = new StringBuilder();
                for (com.fs.starfarer.api.campaign.econ.MarketAPI m : Research.cancel(j)) {
                    where.append(where.length() == 0 ? GamePlayer.backAt(m).replaceFirst("\\.$", "") : " and " + m.getName());
                }
                if (where.length() > 0) where.append(".");
                p.say((back ? "Cancelled. You got back everything you paid." : "Cancelled.") + where, Misc.getPositiveHighlightColor());
            }
        } else if (a.startsWith("rstudy:")) {
            String[] parts = a.split(":");
            ResearchDefs.Ring r = ResearchDefs.get().ring(parts[1]);
            int k = Integer.parseInt(parts[2]);
            if (r != null && k >= 0 && k < r.studies.size() && Research.startStudy(r, r.studies.get(k))) {
                p.say("Added to the queue: studying " + Research.studyLabel(r.studies.get(k)) + ".", Misc.getPositiveHighlightColor());
            }
        } else if (a.startsWith("rstock:")) {
            String[] parts = a.split(":");
            ResearchDefs.Ring r = ResearchDefs.get().ring(parts[1]);
            if (r == null || r.stock == null) return true;
            int in = Research.addStock(r, "all".equals(parts[2]) ? r.stock.amount : Integer.parseInt(parts[2]));
            if (in <= 0) return true;
            p.say(Research.ringOpen(r) ? "You opened " + r.name + " research."
                    : "Added " + FrameCard.num(in) + " " + Research.stockName(r) + ".", Misc.getPositiveHighlightColor());
            Global.getSoundPlayer().playUISound("ui_button_pressed", 1f, 1f);
        } else if ("rring_prev".equals(a)) {
            firstRing = Math.max(0, firstRing - 1);
        } else if ("rring_next".equals(a)) {
            firstRing++;
        } else {
            return false;
        }
        return true;
    }
}
