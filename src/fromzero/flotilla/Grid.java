package fromzero.flotilla;

import java.util.ArrayList;
import java.util.List;

import fromzero.frames.Frame;
import fromzero.frames.Layout;
import fromzero.frames.Uniques;

/**
 * Where modules sit on a frame's cells (0.4.0, FZ-18) as plain math, checked by the runtime check: what fits, what
 * covers a cell, and which modules touch.
 */
public final class Grid {

    private Grid() {
    }

    public static Layout layout(Frame f) {
        return Uniques.layout(f);
    }

    /** True when the shape fits in the bay with nothing else under it ({@code ignore} does not count). */
    public static boolean fits(Frame f, Modules.Type t, int bay, int x, int y, int rot, Module ignore) {
        Layout l = layout(f);
        Layout.Bay b = l == null ? null : l.bay(bay);
        if (b == null || t == null) return false;
        for (int[] c : t.cells(rot)) {
            int cx = c[0] + x;
            int cy = c[1] + y;
            if (!b.has(cx, cy)) return false;
            Module there = at(f, bay, cx, cy);
            if (there != null && there != ignore) return false;
        }
        return true;
    }

    /** True when every cell of the shape is a cell of the bay, whatever sits there. */
    public static boolean inBay(Frame f, Modules.Type t, int bay, int x, int y, int rot) {
        Layout l = layout(f);
        Layout.Bay b = l == null ? null : l.bay(bay);
        if (b == null || t == null) return false;
        for (int[] c : t.cells(rot)) if (!b.has(c[0] + x, c[1] + y)) return false;
        return true;
    }

    /** The modules a shape placed there would cover ({@code ignore} does not count). */
    public static List<Module> under(Frame f, Modules.Type t, int bay, int x, int y, int rot, Module ignore) {
        List<Module> out = new ArrayList<>();
        if (t == null) return out;
        for (int[] c : t.cells(rot)) {
            Module there = at(f, bay, c[0] + x, c[1] + y);
            if (there != null && there != ignore && !out.contains(there)) out.add(there);
        }
        return out;
    }

    /** The module covering a cell, or null. */
    public static Module at(Frame f, int bay, int cx, int cy) {
        for (Module m : f.modules()) {
            Modules.Type t = m.type();
            if (m.bay != bay || t == null) continue;
            for (int[] c : t.turned(m.rot)) if (c[0] + m.x == cx && c[1] + m.y == cy) return m;
        }
        return null;
    }

    /** True when the two share an edge in the same bay. */
    public static boolean touching(Module a, Module b) {
        return meet(a, b, false);
    }

    /**
     * 1.13.3: the two are in the same bay and have cells next to each other: over an edge, or over a corner. Asked for every
     * pair of modules each time the fleet's numbers are added up, so far apart ones are out at once and no cells are copied.
     */
    private static boolean meet(Module a, Module b, boolean corner) {
        if (a == b || a.bay != b.bay) return false;
        Modules.Type s = a.type();
        Modules.Type t = b.type();
        if (s == null || t == null) return false;
        int dx = a.x - b.x;
        int dy = a.y - b.y;
        if (dx > t.width(b.rot) || -dx > s.width(a.rot) || dy > t.height(b.rot) || -dy > s.height(a.rot)) return false;
        int[][] bc = t.turned(b.rot);
        for (int[] p : s.turned(a.rot)) {
            for (int[] q : bc) {
                int x = Math.abs(p[0] + dx - q[0]);
                int y = Math.abs(p[1] + dy - q[1]);
                if (corner ? x == 1 && y == 1 : x + y == 1) return true;
            }
        }
        return false;
    }

    /** True when the two count as touching on this frame: on the Carousel all of them do. */
    public static boolean touching(Frame f, Module a, Module b) {
        return Uniques.is(f, Uniques.ALL_TOUCH) ? a != b : touching(a, b);
    }

    /** 1.1.0 (FZ-123, Symbiosis): the two are in the same bay and meet at a corner. */
    public static boolean corner(Module a, Module b) {
        return meet(a, b, true);
    }

    public static List<Module> neighbours(Frame f, Module m) {
        List<Module> out = new ArrayList<>();
        for (Module o : f.modules()) if (touching(f, m, o)) out.add(o);
        return out;
    }

    public static int cells(Frame f) {
        Layout l = layout(f);
        return l == null ? 0 : l.cells();
    }

    public static int usedCells(Frame f) {
        int n = 0;
        for (Module m : f.modules()) if (m.type() != null) n += m.type().size();
        return n;
    }

    /** The first place in any bay where the shape fits, as {bay, x, y, rot}, or null. Turns are tried in order. */
    public static int[] firstFit(Frame f, Modules.Type t) {
        Layout l = layout(f);
        if (l == null) return null;
        for (int rot = 0; rot < 4; rot++) {
            for (int b = 0; b < l.bays.size(); b++) {
                Layout.Bay bay = l.bays.get(b);
                for (int y = 0; y < bay.rows; y++) {
                    for (int x = 0; x < bay.cols; x++) {
                        if (fits(f, t, b, x, y, rot, null)) return new int[] {b, x, y, rot};
                    }
                }
            }
        }
        return null;
    }

    /** True when every module sits on its own cells inside the grid. */
    public static boolean valid(Frame f) {
        for (Module m : f.modules()) {
            if (!fits(f, m.type(), m.bay, m.x, m.y, m.rot, m)) return false;
        }
        return true;
    }
}
