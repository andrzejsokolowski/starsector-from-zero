package fromzero.frames;

import java.util.ArrayList;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * A frame model's grid (0.4.0, FZ-11): cells laid on its picture, in bays. Positions and cell sizes are in pixels of the
 * picture drawn 384 tall, so the picture file can be any size. A module sits inside one bay, and only modules in the
 * same bay touch. 0.5.0: each bay may have its own cell width and height ({@code cw}, {@code ch}, or {@code cell}), so
 * the cells match the squares painted on the picture.
 */
public final class Layout {

    /** The height the positions are measured at. */
    public static final float REF_HEIGHT = 384f;

    public static final class Bay {
        public float x;
        public float y;
        public int cols;
        public int rows;
        /** A cell's width and height in this bay. */
        public float cw;
        public float ch;
        /** open[row][col]: true where there is a cell. */
        public boolean[][] open;

        public boolean has(int col, int row) {
            return col >= 0 && row >= 0 && col < cols && row < rows && open[row][col];
        }

        public int cells() {
            int n = 0;
            for (boolean[] r : open) for (boolean b : r) if (b) n++;
            return n;
        }
    }

    /** The cell side for bays without their own. */
    public float cell;
    public final List<Bay> bays = new ArrayList<>();

    /** The smallest cell side of any bay, for sizing the picture. */
    public float smallestCell() {
        float s = Float.MAX_VALUE;
        for (Bay b : bays) s = Math.min(s, Math.min(b.cw, b.ch));
        return s == Float.MAX_VALUE ? cell : s;
    }

    public int cells() {
        int n = 0;
        for (Bay b : bays) n += b.cells();
        return n;
    }

    public Bay bay(int i) {
        return i >= 0 && i < bays.size() ? bays.get(i) : null;
    }

    /** 0.28.0 (FZ-106): the layouts {@link #opened} made, by how many cells are open. */
    private final java.util.Map<Integer, Layout> opened = new java.util.HashMap<>();

    /** The same bays with only the {@code n} cells nearest to the middle of the frame open. */
    Layout opened(int n) {
        if (n >= cells()) return this;
        return opened.computeIfAbsent(n, k -> {
            float cx = 0f;
            float cy = 0f;
            List<float[]> all = new ArrayList<>();
            for (int i = 0; i < bays.size(); i++) {
                Bay b = bays.get(i);
                for (int r = 0; r < b.rows; r++) for (int c = 0; c < b.cols; c++) {
                    if (!b.open[r][c]) continue;
                    float x = b.x + (c + 0.5f) * b.cw;
                    float y = b.y + (r + 0.5f) * b.ch;
                    cx += x;
                    cy += y;
                    all.add(new float[] {x, y, i, r, c});
                }
            }
            float mx = cx / all.size();
            float my = cy / all.size();
            // Whole units: cells equally far from the middle stay in reading order.
            all.sort(java.util.Comparator.comparingInt((float[] p) -> Math.round((float) Math.hypot(p[0] - mx, p[1] - my))));
            Layout l = new Layout();
            l.cell = cell;
            for (Bay b : bays) {
                Bay o = new Bay();
                o.x = b.x;
                o.y = b.y;
                o.cols = b.cols;
                o.rows = b.rows;
                o.cw = b.cw;
                o.ch = b.ch;
                o.open = new boolean[b.rows][b.cols];
                l.bays.add(o);
            }
            for (float[] p : all.subList(0, k)) l.bays.get((int) p[2]).open[(int) p[3]][(int) p[4]] = true;
            return l;
        });
    }

    static Layout parse(JSONObject o, String where) throws JSONException {
        Layout l = new Layout();
        l.cell = (float) o.getDouble("cell");
        if (l.cell <= 0f) throw new JSONException(where + ".cell: must be above 0");
        JSONArray bays = o.getJSONArray("bays");
        if (bays.length() == 0) throw new JSONException(where + ".bays: at least one bay");
        for (int i = 0; i < bays.length(); i++) {
            JSONObject b = bays.getJSONObject(i);
            String w = where + ".bays[" + i + "]";
            Bay bay = new Bay();
            bay.x = (float) b.getDouble("x");
            bay.y = (float) b.getDouble("y");
            bay.cols = b.getInt("cols");
            bay.rows = b.getInt("rows");
            if (bay.cols <= 0 || bay.rows <= 0) throw new JSONException(w + ": cols and rows must be above 0");
            float side = (float) b.optDouble("cell", l.cell);
            bay.cw = (float) b.optDouble("cw", side);
            bay.ch = (float) b.optDouble("ch", side);
            if (bay.cw <= 0f || bay.ch <= 0f) throw new JSONException(w + ": cell sizes must be above 0");
            bay.open = new boolean[bay.rows][bay.cols];
            JSONArray mask = b.optJSONArray("mask");
            if (mask != null && mask.length() != bay.rows) throw new JSONException(w + ".mask: one line per row");
            for (int r = 0; r < bay.rows; r++) {
                String line = mask == null ? null : mask.getString(r);
                if (line != null && line.length() != bay.cols) throw new JSONException(w + ".mask: one mark per column");
                for (int c = 0; c < bay.cols; c++) bay.open[r][c] = line == null || line.charAt(c) == '#';
            }
            if (bay.cells() == 0) throw new JSONException(w + ": no cells");
            l.bays.add(bay);
        }
        return l;
    }
}
