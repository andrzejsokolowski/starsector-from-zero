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
 * A frame's picture with its cells and modules (0.4.0, FZ-18), drawn at a given cell size so every frame's cells are
 * the same size on a page. Geometry in panel coordinates.
 */
final class GridView {

    static final Color CELL = new Color(8, 14, 20, 150);
    static final Color CELL_EDGE = new Color(120, 200, 170, 90);
    static final Color GOOD = new Color(80, 230, 120, 255);
    static final Color BAD = new Color(240, 80, 70, 255);
    static final Color HOVER = new Color(255, 220, 120, 255);

    final Frame frame;
    final Catalog.Model model;
    final Layout grid;
    /** Screen pixels per cell. */
    final float cell;
    /** Where the picture is drawn. */
    final float x, y, w, h;

    private GridView(Frame frame, Catalog.Model model, float x, float y, float cell) {
        this.frame = frame;
        this.model = model;
        this.grid = model.grid;
        this.cell = cell;
        float k = cell / grid.cell;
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

    /** The cell size at which the picture fits in a w x h box. */
    static float fitCell(Catalog.Model m, float boxW, float boxH) {
        float hCells = Layout.REF_HEIGHT / m.grid.cell;
        float wCells = refWidth(m) / m.grid.cell;
        return Math.min(boxH / hCells, boxW / wCells);
    }

    /**
     * The largest cell size at which every frame the player owns fits in a w x h box: one size for all of them, as big
     * as the biggest one allows.
     */
    static float pageCell(float boxW, float boxH) {
        float c = Float.MAX_VALUE;
        for (Frame f : fromzero.frames.Frames.owned()) {
            if (f.model() != null) c = Math.min(c, fitCell(f.model(), boxW, boxH));
        }
        if (c == Float.MAX_VALUE) c = 40f;
        return (float) Math.floor(Math.max(12f, Math.min(56f, c)));
    }

    /** A model's empty grid in a dark box, as large as fits (the merchant's and the Yard's pictures). */
    static GridView preview(Canvas c, Catalog.Model m, float x, float y, float w, float h) {
        c.box(x, y, w, h);
        Frame f = new Frame();
        f.model = m.id;
        float cell = (float) Math.floor(fitCell(m, w - 16f, h - 16f));
        GridView v = at(f, x + 8f, y + 8f, w - 16f, cell);
        if (v != null) v.addPicture(c);
        return v;
    }

    /** Laid out with its top centred in a box {@code boxW} wide. */
    static GridView at(Frame f, float boxX, float boxY, float boxW, float cell) {
        Catalog.Model m = f.model();
        if (m == null || m.grid == null) return null;
        GridView probe = new GridView(f, m, 0f, 0f, cell);
        return new GridView(f, m, boxX + Math.max(0f, (boxW - probe.w) / 2f), boxY, cell);
    }

    float scale() {
        return cell / grid.cell;
    }

    float cellX(int bay, int col) {
        return x + (grid.bays.get(bay).x * scale()) + col * cell;
    }

    float cellY(int bay, int row) {
        return y + (grid.bays.get(bay).y * scale()) + row * cell;
    }

    /** The cell under a point as {bay, col, row}, or null. */
    int[] cellAt(float px, float py) {
        for (int b = 0; b < grid.bays.size(); b++) {
            Layout.Bay bay = grid.bays.get(b);
            int col = (int) Math.floor((px - cellX(b, 0)) / cell);
            int row = (int) Math.floor((py - cellY(b, 0)) / cell);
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
            float dx = Math.max(Math.max(bx - px, 0f), px - (bx + bay.cols * cell));
            float dy = Math.max(Math.max(by - py, 0f), py - (by + bay.rows * cell));
            float d = dx * dx + dy * dy;
            if (d < bestD) {
                bestD = d;
                best = b;
            }
        }
        if (best < 0 || bestD > cell * cell * 1.2f) return null;
        float left = px - t.width(rot) * cell / 2f;
        float top = py - t.height(rot) * cell / 2f;
        int sx = Math.round((left - cellX(best, 0)) / cell);
        int sy = Math.round((top - cellY(best, 0)) / cell);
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

    void drawCells(Canvas c, float alpha) {
        for (int b = 0; b < grid.bays.size(); b++) {
            Layout.Bay bay = grid.bays.get(b);
            for (int r = 0; r < bay.rows; r++) {
                for (int col = 0; col < bay.cols; col++) {
                    if (!bay.has(col, r)) continue;
                    float cx = cellX(b, col);
                    float cy = cellY(b, r);
                    c.quad(cx + 1f, cy + 1f, cell - 2f, cell - 2f, CELL, alpha);
                    c.frame(cx + 1f, cy + 1f, cell - 2f, cell - 2f, CELL_EDGE, alpha);
                }
            }
        }
    }

    /** Every module on the frame but {@code skip} (one being dragged), with its crew icons. */
    void drawModules(Canvas c, float alpha, Module skip) {
        for (Module m : frame.modules()) {
            if (m == skip || m.type() == null) continue;
            drawModule(c, m.type(), m.rot, cellX(m.bay, m.x), cellY(m.bay, m.y), cell, alpha, null);
            drawCrew(c, m, alpha);
        }
    }

    static SpriteAPI art(Modules.Type t) {
        try {
            return Global.getSettings().getSprite("fz_modules", t.art);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** A module's picture over its turned shape, with (left, top) the top left of the shape. */
    static void drawModule(Canvas c, Modules.Type t, int rot, float left, float top, float cell, float alpha,
            Color tint) {
        float fw = t.width(rot) * cell;
        float fh = t.height(rot) * cell;
        // Turned clockwise on screen, which is a negative angle for the game's sprites.
        c.drawSprite(art(t), left + fw / 2f, top + fh / 2f, t.w * cell, t.h * cell, -90f * (rot & 3), tint, alpha);
    }

    static SpriteAPI crewIcon() {
        try {
            return Global.getSettings().getSprite("fz_ui", "crew");
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** One crew icon per place in the module, lit when staffed, along the bottom of its first cell's row. */
    void drawCrew(Canvas c, Module m, float alpha) {
        Modules.Type t = m.type();
        if (t == null || t.crew <= 0) return;
        int[][] cells = m.cells();
        int[] first = cells[0];
        for (int[] p : cells) if (p[1] > first[1] || (p[1] == first[1] && p[0] < first[0])) first = p;
        float size = Math.max(10f, Math.min(22f, cell * 0.55f));
        float sx = cellX(m.bay, first[0]) + 2f;
        float sy = cellY(m.bay, first[1]) + cell - size - 1f;
        SpriteAPI icon = crewIcon();
        for (int i = 0; i < t.crew; i++) {
            boolean lit = i < m.assigned;
            c.drawSprite(icon, sx + size * 0.4f + i * size * 0.62f, sy + size / 2f, size, size, 0f,
                    lit ? Color.WHITE : new Color(90, 90, 90), alpha * (lit ? 1f : 0.55f));
        }
    }

    /** An outline around the outer edges of a module's cells. */
    void outline(Canvas c, Module m, Color col, float alpha) {
        outlineCells(c, m.bay, m.cells(), col, alpha);
    }

    void outlineCells(Canvas c, int bay, int[][] cells, Color col, float alpha) {
        for (int[] p : cells) {
            float cx = cellX(bay, p[0]);
            float cy = cellY(bay, p[1]);
            if (!has(cells, p[0], p[1] - 1)) c.quad(cx, cy, cell, 2f, col, alpha);
            if (!has(cells, p[0], p[1] + 1)) c.quad(cx, cy + cell - 2f, cell, 2f, col, alpha);
            if (!has(cells, p[0] - 1, p[1])) c.quad(cx, cy, 2f, cell, col, alpha);
            if (!has(cells, p[0] + 1, p[1])) c.quad(cx + cell - 2f, cy, 2f, cell, col, alpha);
        }
    }

    /** Filled cells for where a dragged module would go. */
    void ghost(Canvas c, int bay, int[][] cells, boolean ok, float alpha) {
        Color col = ok ? GOOD : BAD;
        Layout.Bay b = grid.bay(bay);
        for (int[] p : cells) {
            if (b == null || !b.has(p[0], p[1])) continue;
            c.quad(cellX(bay, p[0]) + 1f, cellY(bay, p[1]) + 1f, cell - 2f, cell - 2f,
                    new Color(col.getRed(), col.getGreen(), col.getBlue(), 70), alpha);
        }
        outlineCells(c, bay, cells, col, alpha);
    }

    /** Hover outlines: the module in yellow, the ones it shares a synergy with in green. */
    void highlight(Canvas c, Module m, float alpha) {
        outline(c, m, GOOD, alpha);
        List<Module> partners = Flotilla.partners(frame, m);
        for (Module o : partners) outline(c, o, GOOD, alpha * 0.8f);
    }

    private static boolean has(int[][] cells, int x, int y) {
        for (int[] p : cells) if (p[0] == x && p[1] == y) return true;
        return false;
    }
}
