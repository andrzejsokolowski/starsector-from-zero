package fromzero.ui;

import java.awt.Color;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.graphics.SpriteAPI;

import fromzero.flotilla.Flotilla;
import fromzero.flotilla.Module;
import fromzero.flotilla.Modules;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Layout;

/**
 * A frame's picture with its cells and modules (0.4.0, FZ-18). 0.5.0: drawn as large as its box allows, one frame at a
 * time; every bay has its own cell size, matching the squares painted on the picture. Geometry in panel coordinates.
 */
final class GridView {

    static final Color CELL = new Color(8, 14, 20, 150);
    static final Color CELL_EDGE = new Color(120, 200, 170, 90);
    static final Color GOOD = new Color(80, 230, 120, 255);
    static final Color BAD = new Color(240, 80, 70, 255);
    static final Color HOVER = new Color(255, 220, 120, 255);
    /** 0.5.0: modules a drop would push off to Your modules. */
    static final Color PUSHED = new Color(255, 150, 40, 255);

    final Frame frame;
    final Catalog.Model model;
    final Layout grid;
    /** Screen pixels per unit of the picture drawn 384 tall. */
    final float k;
    /** Where the picture is drawn. */
    final float x, y, w, h;

    private GridView(Frame frame, Catalog.Model model, float x, float y, float k) {
        this.frame = frame;
        this.model = model;
        this.grid = fromzero.flotilla.Grid.layout(frame);
        this.k = k;
        this.h = Layout.REF_HEIGHT * k;
        this.w = refWidth(model) * k;
        this.x = x;
        this.y = y;
    }

    /** The picture's width in the units the grid is measured in (the picture drawn 384 tall). */
    static float refWidth(Catalog.Model m) {
        SpriteAPI s = FrameCard.art(m);
        if (s == null || s.getHeight() <= 0f) return Layout.REF_HEIGHT * 0.6f;
        return s.getWidth() / s.getHeight() * Layout.REF_HEIGHT;
    }

    /** Pixels per unit at which the picture fits in a w x h box. */
    static float fit(Catalog.Model m, float boxW, float boxH) {
        return Math.min(boxH / Layout.REF_HEIGHT, boxW / refWidth(m));
    }

    /** A model's empty grid in a dark box, as large as fits (the merchant's and the order pictures). */
    static GridView preview(Canvas c, Catalog.Model m, float x, float y, float w, float h) {
        c.box(x, y, w, h);
        Frame f = new Frame();
        f.model = m.id;
        GridView v = at(f, x + 8f, y + 8f, w - 16f, h - 16f);
        if (v != null) v.addPicture(c);
        return v;
    }

    /** As large as fits in the box, centred across it, at its top. */
    static GridView at(Frame f, float boxX, float boxY, float boxW, float boxH) {
        Catalog.Model m = f.model();
        if (m == null || m.grid == null) return null;
        float k = fit(m, boxW, boxH);
        float pw = refWidth(m) * k;
        return new GridView(f, m, boxX + Math.max(0f, (boxW - pw) / 2f), boxY, k);
    }

    /**
     * 0.18.1 (FZ-85, the author: "scroll and drag the image of the frame in /modules so bigger frames can be more
     * precisely managed"): {@code zoom} times the size that fits, moved by (panX, panY) from where it fits.
     */
    static GridView at(Frame f, float boxX, float boxY, float boxW, float boxH, float zoom, float panX, float panY) {
        Catalog.Model m = f.model();
        if (m == null || m.grid == null) return null;
        float k = fit(m, boxW, boxH) * zoom;
        float pw = refWidth(m) * k;
        return new GridView(f, m, boxX + (boxW - pw) / 2f + panX, boxY + panY, k);
    }

    /** 0.18.1: the frame's picture drawn every frame (so moving it needs no rebuild). */
    void drawPicture(Canvas c, float alpha) {
        c.drawSprite(FrameCard.art(model), x + w / 2f, y + h / 2f, w, h, 0f, null, alpha);
    }

    float cw(int bay) {
        return grid.bays.get(bay).cw * k;
    }

    float ch(int bay) {
        return grid.bays.get(bay).ch * k;
    }

    /** A comfortable square size for modules away from the frame (the stock list, a module being dragged). */
    float typicalCell() {
        float sum = 0f;
        int n = 0;
        for (Layout.Bay b : grid.bays) {
            sum += (b.cw + b.ch) / 2f * b.cells();
            n += b.cells();
        }
        return n == 0 ? grid.cell * k : sum / n * k;
    }

    float cellX(int bay, int col) {
        return x + grid.bays.get(bay).x * k + col * cw(bay);
    }

    float cellY(int bay, int row) {
        return y + grid.bays.get(bay).y * k + row * ch(bay);
    }

    /** The cell under a point as {bay, col, row}, or null. */
    int[] cellAt(float px, float py) {
        for (int b = 0; b < grid.bays.size(); b++) {
            Layout.Bay bay = grid.bays.get(b);
            int col = (int) Math.floor((px - cellX(b, 0)) / cw(b));
            int row = (int) Math.floor((py - cellY(b, 0)) / ch(b));
            if (bay.has(col, row)) return new int[] {b, col, row};
        }
        return null;
    }

    /**
     * Where a dragged shape snaps when its centre is at (px, py): {bay, x, y}, in the bay nearest to the point, or null
     * when the point is far from every bay.
     */
    int[] snap(Modules.Type t, int rot, float px, float py) {
        int best = -1;
        float bestD = Float.MAX_VALUE;
        for (int b = 0; b < grid.bays.size(); b++) {
            Layout.Bay bay = grid.bays.get(b);
            float bx = cellX(b, 0);
            float by = cellY(b, 0);
            float dx = Math.max(Math.max(bx - px, 0f), px - (bx + bay.cols * cw(b)));
            float dy = Math.max(Math.max(by - py, 0f), py - (by + bay.rows * ch(b)));
            float d = dx * dx + dy * dy;
            if (d < bestD) {
                bestD = d;
                best = b;
            }
        }
        if (best < 0) return null;
        float c = Math.max(cw(best), ch(best));
        if (bestD > c * c * 1.2f) return null;
        float left = px - t.width(rot) * cw(best) / 2f;
        float top = py - t.height(rot) * ch(best) / 2f;
        int sx = Math.round((left - cellX(best, 0)) / cw(best));
        int sy = Math.round((top - cellY(best, 0)) / ch(best));
        return new int[] {best, sx, sy};
    }

    /** The module covering the point, or null. */
    Module moduleAt(float px, float py) {
        int[] c = cellAt(px, py);
        return c == null ? null : fromzero.flotilla.Grid.at(frame, c[0], c[1], c[2]);
    }

    // ---- Drawing ----

    void addPicture(Canvas c) {
        c.picture(FrameCard.art(model), x, y, w, h);
    }

    /** The empty cells (Show placement). */
    void drawCells(Canvas c, float alpha) {
        for (int b = 0; b < grid.bays.size(); b++) {
            Layout.Bay bay = grid.bays.get(b);
            float cw = cw(b);
            float ch = ch(b);
            for (int r = 0; r < bay.rows; r++) {
                for (int col = 0; col < bay.cols; col++) {
                    if (!bay.has(col, r)) continue;
                    float cx = cellX(b, col);
                    float cy = cellY(b, r);
                    c.quad(cx + 1f, cy + 1f, cw - 2f, ch - 2f, CELL, alpha);
                    c.frame(cx + 1f, cy + 1f, cw - 2f, ch - 2f, CELL_EDGE, alpha);
                }
            }
        }
    }

    private static final Color SHUT = new Color(26, 10, 12, 225);
    private static final Color SHUT_EDGE = new Color(110, 40, 44, 200);

    /** 0.28.0 (FZ-106): covers over the cells a growing frame has not opened yet. */
    private void drawShut(Canvas c, float alpha) {
        if (grid == model.grid) return;
        for (int b = 0; b < grid.bays.size(); b++) {
            Layout.Bay all = model.grid.bays.get(b);
            for (int r = 0; r < all.rows; r++) for (int col = 0; col < all.cols; col++) {
                if (!all.has(col, r) || grid.bays.get(b).has(col, r)) continue;
                c.quad(cellX(b, col), cellY(b, r), cw(b), ch(b), SHUT_EDGE, alpha);
                c.quad(cellX(b, col) + 1f, cellY(b, r) + 1f, cw(b) - 2f, ch(b) - 2f, SHUT, alpha);
            }
        }
    }

    /** Every module on the frame but {@code skip} (one being dragged), with its crew icons. */
    void drawModules(Canvas c, float alpha, Module skip) {
        drawShut(c, alpha);
        for (Module m : frame.modules()) {
            if (m == skip || m.type() == null || grid.bay(m.bay) == null) continue;
            drawModule(c, m.type(), m.rot, cellX(m.bay, m.x), cellY(m.bay, m.y), cw(m.bay), ch(m.bay), alpha, null);
            drawCrew(c, m, alpha);
            if (m.type().isFabricator()) drawWork(c, m, alpha);
            if (m.core != null) drawCore(c, m, alpha);
        }
    }

    /** 0.26.0 (FZ-105): the modules alone, on a frame that is not yours yet. */
    void drawBare(Canvas c, float alpha) {
        drawShut(c, alpha);
        for (Module m : frame.modules()) {
            if (m.type() == null || grid.bay(m.bay) == null) continue;
            drawModule(c, m.type(), m.rot, cellX(m.bay, m.x), cellY(m.bay, m.y), cw(m.bay), ch(m.bay), alpha, null);
        }
    }

    /** 0.12.0 (FZ-67): a module's AI core, its cargo icon in the top right corner of its top row. */
    void drawCore(Canvas c, Module m, float alpha) {
        // Small pictures (the Fleet page's cards) have no room for it.
        if (Math.min(cw(m.bay), ch(m.bay)) < 36f) return;
        SpriteAPI icon;
        try {
            icon = Global.getSettings().getSprite(Global.getSettings().getCommoditySpec(m.core).getIconName());
        } catch (RuntimeException e) {
            return;
        }
        int[][] cells = m.cells();
        int topRow = Integer.MAX_VALUE;
        for (int[] p : cells) topRow = Math.min(topRow, p[1]);
        int right = Integer.MIN_VALUE;
        for (int[] p : cells) if (p[1] == topRow) right = Math.max(right, p[0]);
        float size = Math.max(14f, Math.min(40f, Math.min(cw(m.bay), ch(m.bay)) * 0.55f));
        float cx = cellX(m.bay, right) + cw(m.bay) - size / 2f - 3f;
        float cy = cellY(m.bay, topRow) + size / 2f + 3f;
        c.quad(cx - size / 2f - 1f, cy - size / 2f - 1f, size + 2f, size + 2f, WORK_BG, alpha);
        c.drawSprite(icon, cx, cy, size, size, 0f, null, alpha);
    }

    private static final Color WORK_BG = new Color(0, 0, 0, 190);
    private static final Color WORK = new Color(255, 200, 60, 255);
    private static final Color WORK_IDLE = new Color(140, 140, 140, 255);

    /**
     * 0.7.0 (the author: "I have no idea what adding crews to the small fabricator does"): a working fabricator shows
     * its build's progress along the top of its top row; it fills faster with more crew. 0.25.1 (FZ-103): gray while it
     * does not work (Autonomous decks works with no crew), and a second bar for a second build (Twin assembly).
     */
    void drawWork(Canvas c, Module m, float alpha) {
        java.util.List<fromzero.flotilla.Build> works = new java.util.ArrayList<>();
        for (fromzero.flotilla.Build b : fromzero.State.get().builds()) {
            if (m.id.equals(b.fab) && b.type() != null) works.add(b);
        }
        if (works.isEmpty()) return;
        int[][] cells = m.cells();
        int topRow = Integer.MAX_VALUE;
        for (int[] p : cells) topRow = Math.min(topRow, p[1]);
        int left = Integer.MAX_VALUE;
        int right = Integer.MIN_VALUE;
        for (int[] p : cells) {
            if (p[1] != topRow) continue;
            left = Math.min(left, p[0]);
            right = Math.max(right, p[0]);
        }
        float bx = cellX(m.bay, left) + 4f;
        float bw = cellX(m.bay, right) + cw(m.bay) - 4f - bx;
        float by = cellY(m.bay, topRow) + 4f;
        float bh = Math.max(4f, Math.min(8f, ch(m.bay) * 0.12f));
        Color bar = fromzero.flotilla.Flotilla.strength(m) > 0f ? WORK : WORK_IDLE;
        for (fromzero.flotilla.Build work : works) {
            float done = Math.max(0f, Math.min(1f, work.done / work.type().work));
            c.quad(bx - 1f, by - 1f, bw + 2f, bh + 2f, WORK_BG, alpha);
            c.quad(bx, by, bw * done, bh, bar, alpha);
            by += bh + 3f;
        }
    }

    static SpriteAPI art(Modules.Type t) {
        try {
            return Global.getSettings().getSprite("fz_modules", t.art);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** A module's picture over its turned shape, with (left, top) the top left of the shape and cells cw x ch. */
    static void drawModule(Canvas c, Modules.Type t, int rot, float left, float top, float cw, float ch, float alpha,
            Color tint) {
        float fw = t.width(rot) * cw;
        float fh = t.height(rot) * ch;
        boolean side = (rot & 1) == 1;
        // The sprite is drawn before it is turned: on its side, its width becomes the height on screen.
        float sw = side ? fh : fw;
        float sh = side ? fw : fh;
        // Turned clockwise on screen, which is a negative angle for the game's sprites.
        c.drawSprite(art(t), left + fw / 2f, top + fh / 2f, sw, sh, -90f * (rot & 3), tint, alpha);
    }

    static SpriteAPI crewIcon() {
        try {
            return Global.getSettings().getSprite("fz_ui", "crew");
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * One crew icon per place in the module, lit when staffed, along the bottom of its longest row of cells. 0.5.0:
     * half again as big as 0.4.0's, the figure a little taller than half a cell.
     */
    void drawCrew(Canvas c, Module m, float alpha) {
        Modules.Type t = m.type();
        // 0.25.0 (FZ-101): an autonomous module shows no crew; Drone-assisted crews show the crew it needs.
        if (t == null || t.crew <= 0 || fromzero.research.Perks.autonomous(m)) return;
        int crewShown = fromzero.research.Perks.crewNeeded(t);
        int[][] cells = m.cells();
        int bestRow = cells[0][1];
        int bestCount = 0;
        for (int[] p : cells) {
            int n = 0;
            for (int[] q : cells) if (q[1] == p[1]) n++;
            if (n > bestCount || (n == bestCount && p[1] < bestRow)) {
                bestCount = n;
                bestRow = p[1];
            }
        }
        int left = Integer.MAX_VALUE;
        for (int[] p : cells) if (p[1] == bestRow) left = Math.min(left, p[0]);
        float cw = cw(m.bay);
        float ch = ch(m.bay);
        float size = Math.max(14f, Math.min(48f, Math.min(cw, ch) * 0.8f));
        float rowW = bestCount * cw - 4f;
        float step = crewShown <= 1 ? 0f : Math.min(size * 0.62f, (rowW - size) / (crewShown - 1));
        float sx = cellX(m.bay, left) + 2f;
        float sy = cellY(m.bay, bestRow) + ch - size - 1f;
        SpriteAPI icon = crewIcon();
        for (int i = 0; i < crewShown; i++) {
            boolean lit = i < m.assigned;
            c.drawSprite(icon, sx + size / 2f + i * step, sy + size / 2f, size, size, 0f,
                    lit ? Color.WHITE : new Color(90, 90, 90), alpha * (lit ? 1f : 0.55f));
        }
    }

    /** An outline around the outer edges of a module's cells. */
    void outline(Canvas c, Module m, Color col, float alpha) {
        outlineCells(c, m.bay, m.cells(), col, alpha);
    }

    void outlineCells(Canvas c, int bay, int[][] cells, Color col, float alpha) {
        float cw = cw(bay);
        float ch = ch(bay);
        for (int[] p : cells) {
            float cx = cellX(bay, p[0]);
            float cy = cellY(bay, p[1]);
            if (!has(cells, p[0], p[1] - 1)) c.quad(cx, cy, cw, 2f, col, alpha);
            if (!has(cells, p[0], p[1] + 1)) c.quad(cx, cy + ch - 2f, cw, 2f, col, alpha);
            if (!has(cells, p[0] - 1, p[1])) c.quad(cx, cy, 2f, ch, col, alpha);
            if (!has(cells, p[0] + 1, p[1])) c.quad(cx + cw - 2f, cy, 2f, ch, col, alpha);
        }
    }

    /** Filled cells for where a dragged module would go. */
    void ghost(Canvas c, int bay, int[][] cells, boolean ok, float alpha) {
        Color col = ok ? GOOD : BAD;
        Layout.Bay b = grid.bay(bay);
        for (int[] p : cells) {
            if (b == null || !b.has(p[0], p[1])) continue;
            c.quad(cellX(bay, p[0]) + 1f, cellY(bay, p[1]) + 1f, cw(bay) - 2f, ch(bay) - 2f,
                    new Color(col.getRed(), col.getGreen(), col.getBlue(), 70), alpha);
        }
        outlineCells(c, bay, cells, col, alpha);
    }

    /**
     * Hover outlines. 0.8.0 (the author: "make the base border yellow and make the synergy border green. Unless it's a bad
     * synergy, then make it red"): the module in yellow, each module it shares a synergy with in green, or red when
     * that synergy hurts. Partners are drawn first, so the module's own yellow edge stays on top where they meet.
     */
    void highlight(Canvas c, Module m, float alpha) {
        List<Module> partners = Flotilla.partners(frame, m);
        for (Module o : partners) outline(c, o, hurts(m, o) ? BAD : GOOD, alpha);
        outline(c, m, HOVER, alpha);
    }

    /** True when a touch synergy between the two modules, either way, is a bad one. */
    private static boolean hurts(Module a, Module b) {
        if (a.type() == null || b.type() == null) return false;
        String fa = a.type().family;
        String fb = b.type().family;
        for (Modules.Synergy y : Modules.get().synergies) {
            if (!Modules.TOUCH.equals(y.scope)) continue;
            boolean links = (fa.equals(y.family) && fb.equals(y.touching)) || (fb.equals(y.family) && fa.equals(y.touching));
            if (links && y.bonus + y.flat < 0f) return true;
        }
        return false;
    }

    private static boolean has(int[][] cells, int x, int y) {
        for (int[] p : cells) if (p[0] == x && p[1] == y) return true;
        return false;
    }
}
