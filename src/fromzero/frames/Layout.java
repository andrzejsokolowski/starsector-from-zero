package fromzero.frames;

import java.util.ArrayList;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * A frame model's grid (0.4.0, FZ-11): square cells laid on its picture, in bays. Positions and the cell side are in
 * pixels of the picture drawn 384 tall, so the picture file can be any size. A module sits inside one bay, and only
 * modules in the same bay touch.
 */
public final class Layout {

    /** The height the positions are measured at. */
    public static final float REF_HEIGHT = 384f;

    public static final class Bay {
        public float x;
        public float y;
        public int cols;
        public int rows;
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

    public float cell;
    public final List<Bay> bays = new ArrayList<>();

    public int cells() {
        int n = 0;
        for (Bay b : bays) n += b.cells();
        return n;
    }

    public Bay bay(int i) {
        return i >= 0 && i < bays.size() ? bays.get(i) : null;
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
