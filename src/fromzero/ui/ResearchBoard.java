package fromzero.ui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.util.Misc;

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
    private static final float CARD_W = 270f;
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
            p.text("No research: put crew in a lab.", Misc.getNegativeHighlightColor(), ix, y, iw);
        }
        p.tip(ix, y, iw, 20f, "Each scientist (embarked crew in a lab) earns research every day.",
                "Labs: the Research category on the Modules page.");
        y += 26f;

        List<ResearchJob> q = Research.queue();
        p.text("Queue", Canvas.GOLD, ix, y, iw);
        y += 20f;
        if (q.isEmpty()) {
            p.text("Empty.", Misc.getGrayColor(), ix, y, iw);
            y += 20f;
        }
        for (int i = 0; i < q.size(); i++) {
            if (y + 44f > height - 150f) {
                p.text("And " + (q.size() - i) + " more.", Misc.getGrayColor(), ix, y, iw);
                y += 20f;
                break;
            }
            ResearchJob j = q.get(i);
            float total = Research.points(j);
            p.box(ix, y, iw, 40f, Canvas.ROW, Canvas.CARD_EDGE);
            float frac = Math.max(0f, Math.min(1f, j.progress / total));
            if (frac > 0f) p.box(ix + 1f, y + 36f, (iw - 2f) * frac, 3f, Misc.getPositiveHighlightColor(), null);
            p.text(Research.name(j), i == 0 ? Misc.getTextColor() : Misc.getGrayColor(), ix + 6f, y + 2f, iw - 40f);
            int days = Research.daysLeft(j);
            String when = days < 0 ? "stopped" : days + (days == 1 ? " day" : " days");
            p.text(FrameCard.num(j.progress) + " / " + FrameCard.num(total) + ", " + when, Misc.getGrayColor(),
                    ix + 6f, y + 18f, iw - 40f);
            p.button("rcancel:" + i, "x", ix + iw - 28f, y + 8f, 24f, 24f, true);
            p.tip(ix + iw - 28f, y + 8f, 24f, 24f, j.progress <= 0f ? "Cancel: everything paid comes back."
                    : "Cancel: the progress and what was paid are lost.");
            y += 44f;
        }

        // The next ring and how it opens.
        ResearchDefs.Ring next = Research.nextRing();
        y = Math.max(y + 8f, height - 150f);
        if (next != null && !Research.ringKnown(next)) {
            // 0.11.1 (FZ-37): a hidden ring shows its hint, not its gate. A study shows its item only when you have one.
            p.text("Opens " + UNKNOWN, Misc.getGrayColor(), ix, y, iw);
            y += 20f;
            boolean met = next.feat.isEmpty() || next.feat.met(GamePlayer.INSTANCE);
            com.fs.starfarer.api.ui.LabelAPI h = p.text(next.hint.isEmpty() ? UNKNOWN : next.hint,
                    met ? Misc.getPositiveHighlightColor() : Misc.getHighlightColor(), ix, y, iw);
            y += Math.max(20f, h.autoSizeToWidth(iw).getHeight()) + 4f;
            if ((met || next.either) && next.needsStudy()) {
                ResearchJob studying = Research.queued(ResearchJob.STUDY, next.id);
                if (studying != null) {
                    p.text("Studying, in the queue.", Misc.getGrayColor(), ix, y, iw);
                } else {
                    for (int k = 0; k < next.studies.size() && y + 28f < height; k++) {
                        ResearchDefs.Study s = next.studies.get(k);
                        if (Research.have(s) < 1) continue;
                        String why = Research.cannotStudy(next, s);
                        p.button("rstudy:" + next.id + ":" + k, "Study " + Research.studyLabel(s), ix, y, iw, 26f,
                                why == null);
                        p.tip(ix, y, iw, 26f, "Takes " + FrameCard.num(next.points) + " research and uses up "
                                + Research.studyName(s) + ".", why == null ? Canvas.green("Ready.") : Canvas.red(why));
                        y += 30f;
                    }
                }
            }
        } else if (next != null) {
            p.text("Opens " + next.name, next.color, ix, y, iw);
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
                    p.text("Studying, in the queue.", Misc.getGrayColor(), ix, y, iw);
                    y += 20f;
                } else {
                    for (int k = 0; k < next.studies.size() && y + 28f < height; k++) {
                        ResearchDefs.Study s = next.studies.get(k);
                        String why = Research.cannotStudy(next, s);
                        p.button("rstudy:" + next.id + ":" + k, "Study " + Research.studyLabel(s), ix, y, iw, 26f,
                                why == null);
                        p.tip(ix, y, iw, 26f, "Takes " + FrameCard.num(next.points) + " research and uses up "
                                + Research.studyName(s) + " (" + Research.have(s) + " in your cargo).",
                                why == null ? Canvas.green("Ready.") : Canvas.red(why));
                        y += 30f;
                    }
                }
            }
        } else {
            p.text("Every ring is open.", Canvas.GOLD, ix, y, iw);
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
            p.text("Not known yet.", Misc.getGrayColor(), kx, cy, kw);
            cy += 22f;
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
            cy += 6f;
            p.marked(Canvas.yellow(FrameCard.num(node.points)) + " research points", Misc.getTextColor(), kx, cy, kw);
            cy += 22f;
            if (!Research.ringOpen(r)) {
                p.text(r.name + " is not open yet.", Misc.getNegativeHighlightColor(), kx, cy, kw);
                cy += 22f;
            }
            if (Research.isDone(node.id)) {
                p.text("Researched.", Canvas.GOLD, kx, cy, kw);
            } else {
                cy += FrameCard.costIcons(p, node.cost, GamePlayer.INSTANCE, kx, cy, kw) + 6f;
                ResearchJob in = Research.queued(ResearchJob.NODE, node.id);
                if (in != null) {
                    p.text("In the queue.", Misc.getPositiveHighlightColor(), kx, cy, kw);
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
        for (ResearchDefs.Branch b : defs.branches) {
            int m = defs.lines(b.id);
            most[b.index] = m;
            total += m;
        }
        int branches = defs.branches.size();
        float nodeH = Math.min(NODE_H, (rowsH - branches * 12f) / Math.max(1, total) - NODE_GAP);
        // 0.11.1 (FZ-37): when every line would be too thin, lines keep NODE_MIN and the tree scrolls by lines (the
        // wheel over the tree, or ^ and v under the branch names).
        scrolls = nodeH < NODE_MIN;
        int skipLeft = 0;
        if (scrolls) {
            nodeH = NODE_MIN;
            rowsH -= 30f;
            int lines = (int) ((rowsH - branches * 12f) / (nodeH + NODE_GAP));
            firstLine = Math.max(0, Math.min(firstLine, total - Math.max(1, lines)));
            skipLeft = firstLine;
            p.button("rlines_up", "^", tx, height - 26f, 28f, 24f, firstLine > 0);
            p.button("rlines_down", "v", tx + 32f, height - 26f, 28f, 24f, firstLine + lines < total);
        } else {
            firstLine = 0;
        }
        treeTop = ry;
        treeLeft = tx;
        float bottom = scrolls ? height - 30f : height;
        for (ResearchDefs.Branch b : defs.branches) {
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
                float nx = tx + BRANCH_W + c * colW + 4f;
                for (ResearchDefs.Node n : cell) {
                    if (n.line < from || n.line >= from + lines) continue;
                    float ny = ry + 4f + (n.line - from) * (nodeH + NODE_GAP);
                    nodeBox(n, r, nx, ny, colW - 8f, nodeH);
                }
            }
            ry += rowH + 4f;
        }
    }

    private static final float NODE_MIN = 24f;
    static final String UNKNOWN = "???";
    /** 0.11.1: the first node line shown when the tree is taller than the page. */
    private static int firstLine;
    private boolean scrolls;
    private float treeTop;
    private float treeLeft;

    /** The mouse wheel over the tree moves it a line. */
    boolean onScroll(int dir, float x, float y) {
        if (!scrolls || y < treeTop || x < treeLeft) return false;
        firstLine = Math.max(0, firstLine - dir);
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
            p.tip(x, y, w, h, r.hint.isEmpty() ? new String[] {UNKNOWN} : new String[] {UNKNOWN, r.hint});
            return;
        }
        Color c = done ? Canvas.GOLD : in != null ? Misc.getPositiveHighlightColor()
                : open ? (ready ? Misc.getTextColor() : new Color(180, 180, 180)) : Misc.getGrayColor();
        p.label(n.name, c, x + 3f, y, w - 6f, h, Alignment.MID, Fonts.DEFAULT_SMALL);
        if (in != null) {
            float frac = Math.max(0f, Math.min(1f, in.progress / n.points));
            p.box(x + 2f, y + h - 4f, (w - 4f) * Math.max(0.03f, frac), 2f, Misc.getPositiveHighlightColor(), null);
        }
        List<String> tip = new ArrayList<>();
        tip.add(Canvas.yellow(n.name));
        tip.addAll(Research.effectLines(n));
        tip.add(done ? Canvas.yellow("Researched.") : in != null ? "In the queue." : FrameCard.num(n.points) + " research points.");
        p.tip(x, y, w, h, tip.toArray(new String[0]));
    }

    private static String[] ringTip(ResearchDefs.Ring r) {
        List<String> out = new ArrayList<>();
        if (!Research.ringKnown(r)) {
            out.add(UNKNOWN);
            if (!r.hint.isEmpty()) out.add(r.hint);
            return out.toArray(new String[0]);
        }
        out.add(r.name + (Research.ringOpen(r) ? ": open." : ": not open yet."));
        if (r.index == 0) return out.toArray(new String[0]);
        if (!r.feat.isEmpty()) {
            for (Requirement q : r.feat.list()) out.add("Needs " + q.text(GamePlayer.INSTANCE));
        }
        if (r.needsStudy()) {
            StringBuilder sb = new StringBuilder("Study ");
            for (int i = 0; i < r.studies.size(); i++) {
                if (i > 0) sb.append(" or ");
                sb.append(Research.studyName(r.studies.get(i)));
            }
            out.add(sb + ": " + FrameCard.num(r.points) + " research, the item is used up.");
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
                p.say("Queued: " + n.name + ".", Misc.getPositiveHighlightColor());
                Global.getSoundPlayer().playUISound("ui_button_pressed", 1f, 1f);
            }
        } else if (a.startsWith("rcancel:")) {
            int i = Integer.parseInt(a.substring(8));
            List<ResearchJob> q = Research.queue();
            if (i >= 0 && i < q.size()) {
                ResearchJob j = q.get(i);
                boolean back = j.progress <= 0f;
                Research.cancel(j);
                p.say(back ? "Cancelled. Everything paid is back." : "Cancelled.", Misc.getPositiveHighlightColor());
            }
        } else if (a.startsWith("rstudy:")) {
            String[] parts = a.split(":");
            ResearchDefs.Ring r = ResearchDefs.get().ring(parts[1]);
            int k = Integer.parseInt(parts[2]);
            if (r != null && k >= 0 && k < r.studies.size() && Research.startStudy(r, r.studies.get(k))) {
                p.say("Queued: study of " + Research.studyName(r.studies.get(k)) + ".", Misc.getPositiveHighlightColor());
            }
        } else if ("rring_prev".equals(a)) {
            firstRing = Math.max(0, firstRing - 1);
        } else if ("rring_next".equals(a)) {
            firstRing++;
        } else if ("rlines_up".equals(a)) {
            firstLine = Math.max(0, firstLine - 1);
        } else if ("rlines_down".equals(a)) {
            firstLine++;
        } else {
            return false;
        }
        return true;
    }
}
