package fromzero.flotilla;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import fromzero.req.Requirements;

/**
 * Module types, families and synergies from data/config/from_zero/modules.json. Read once when the game starts; a
 * broken file stops the game with the reason.
 *
 * <p>0.4.0 (FZ-18): every module has a shape of square cells. Turned by 90 degrees clockwise {@code rot} times; no
 * mirroring (every shape is its own mirror image).
 */
public final class Modules {

    public static final String PATH = "data/config/from_zero/modules.json";

    /** What a family's modules add up to. */
    public static final String CARGO = "cargo";
    public static final String FUEL = "fuel";
    public static final String CREW = "crew";
    public static final String HOUSING = "housing";

    public static final String SET = "set";
    public static final String TOUCH = "touch";
    public static final String FLEET = "fleet";

    public static final class Family {
        public String id;
        public String name;
        public String effect;
        public String desc;
    }

    public static final class Type {
        public String id;
        public String name;
        public String family;
        public int weight;
        /** Embarked crew units for 100% strength. 0 means it needs nobody. */
        public int crew;
        /** What it adds at 100%: cargo, fuel or crew space, or embarked crew units housed. */
        public float amount;
        /** Crew-days of work to build. */
        public float work;
        public String art;
        public Requirements cost = Requirements.NONE;
        /** The cells as drawn, unturned: {x, y} from the top left. */
        public int[][] shape;
        /** Columns and rows of the shape as drawn. */
        public int w, h;

        /** The cells turned {@code rot} times by 90 degrees clockwise, from the top left of the turned shape. */
        public int[][] cells(int rot) {
            int r = ((rot % 4) + 4) % 4;
            int[][] out = new int[shape.length][];
            for (int i = 0; i < shape.length; i++) {
                int x = shape[i][0];
                int y = shape[i][1];
                int cw = w;
                int ch = h;
                for (int k = 0; k < r; k++) {
                    // Clockwise on screen (y grows downwards): (x, y) in a cw x ch box goes to (ch - 1 - y, x).
                    int nx = ch - 1 - y;
                    int ny = x;
                    x = nx;
                    y = ny;
                    int t = cw;
                    cw = ch;
                    ch = t;
                }
                out[i] = new int[] {x, y};
            }
            return out;
        }

        public int width(int rot) {
            return (rot & 1) == 0 ? w : h;
        }

        public int height(int rot) {
            return (rot & 1) == 0 ? h : w;
        }

        public int size() {
            return shape.length;
        }
    }

    public static final class Synergy {
        public String id;
        public String name;
        public String scope;
        public String desc;
        public float bonus;
        public int minModules;
        public int minFrames;
        /** The family it lifts (touch, fleet). */
        public String family;
        /** Touch: the family it needs next to it, and how many of them. */
        public String touching;
        public int atLeast = 1;
    }

    /** A module of the starting flotilla and where it sits. */
    public static final class Placed {
        public String type;
        public int bay, x, y, rot;
    }

    public final Map<String, Family> families = new LinkedHashMap<>();
    public final Map<String, Type> types = new LinkedHashMap<>();
    public final List<Synergy> synergies = new ArrayList<>();
    public float cellsPerHousing;
    public float salaryShare;
    public String startFrame;
    public final List<Placed> startModules = new ArrayList<>();
    public int startEmbarked;

    private static Modules current;

    public static Modules get() {
        if (current == null) throw new IllegalStateException("From Zero: the module catalog is not loaded");
        return current;
    }

    public static void set(Modules m) {
        current = m;
    }

    public Type type(String id) {
        return id == null ? null : types.get(id);
    }

    public Family family(String id) {
        return families.get(id);
    }

    public List<Type> allTypes() {
        return Collections.unmodifiableList(new ArrayList<>(types.values()));
    }

    public static Modules parse(JSONObject o, java.util.Set<String> frameModels) throws JSONException {
        Modules m = new Modules();
        JSONArray fams = o.getJSONArray("families");
        for (int i = 0; i < fams.length(); i++) {
            JSONObject f = fams.getJSONObject(i);
            Family fam = new Family();
            fam.id = f.getString("id");
            fam.name = f.getString("name");
            fam.effect = f.getString("effect");
            fam.desc = f.getString("desc");
            if (!CARGO.equals(fam.effect) && !FUEL.equals(fam.effect) && !CREW.equals(fam.effect)
                    && !HOUSING.equals(fam.effect)) {
                throw new JSONException("families[" + i + "]: unknown effect " + fam.effect);
            }
            m.families.put(fam.id, fam);
        }
        JSONArray mods = o.getJSONArray("modules");
        for (int i = 0; i < mods.length(); i++) {
            JSONObject t = mods.getJSONObject(i);
            String where = "modules[" + i + "]";
            Type type = new Type();
            type.id = t.getString("id");
            type.name = t.getString("name");
            type.family = t.getString("family");
            if (!m.families.containsKey(type.family)) throw new JSONException(where + ": no family " + type.family);
            type.weight = t.getInt("weight");
            type.crew = t.getInt("crew");
            type.amount = (float) t.getDouble("amount");
            type.work = (float) t.getDouble("work");
            type.art = t.getString("art");
            type.cost = Requirements.parse(t.optJSONArray("cost"), where + ".cost");
            parseShape(type, t.getJSONArray("shape"), where + ".shape");
            if (type.weight <= 0 || type.crew < 0 || type.work <= 0) throw new JSONException(where + ": bad numbers");
            if (m.types.put(type.id, type) != null) throw new JSONException(where + ": module id " + type.id + " twice");
        }
        JSONArray syn = o.getJSONArray("synergies");
        for (int i = 0; i < syn.length(); i++) {
            JSONObject s = syn.getJSONObject(i);
            String where = "synergies[" + i + "]";
            Synergy y = new Synergy();
            y.id = s.getString("id");
            y.name = s.getString("name");
            y.scope = s.getString("scope");
            y.desc = s.getString("desc");
            y.bonus = (float) s.getDouble("bonus");
            y.minModules = s.optInt("minModules", 0);
            y.minFrames = s.optInt("minFrames", 0);
            y.family = s.has("family") && !s.isNull("family") ? s.getString("family") : null;
            y.touching = s.has("touching") && !s.isNull("touching") ? s.getString("touching") : null;
            y.atLeast = Math.max(1, s.optInt("atLeast", 1));
            if (SET.equals(y.scope)) {
                if (y.minModules < 1) throw new JSONException(where + ": a set synergy needs minModules");
            } else if (TOUCH.equals(y.scope)) {
                if (y.family == null || !m.families.containsKey(y.family)) {
                    throw new JSONException(where + ": a touch synergy needs a family");
                }
                if (y.touching == null || !m.families.containsKey(y.touching)) {
                    throw new JSONException(where + ": a touch synergy needs a touching family");
                }
            } else if (FLEET.equals(y.scope)) {
                if (y.family == null || !m.families.containsKey(y.family)) {
                    throw new JSONException(where + ": a fleet synergy needs a family");
                }
            } else {
                throw new JSONException(where + ": scope must be set, touch or fleet");
            }
            m.synergies.add(y);
        }
        m.cellsPerHousing = (float) o.getDouble("cellsPerHousing");
        if (m.cellsPerHousing <= 0f) throw new JSONException("cellsPerHousing: must be above 0");
        m.salaryShare = (float) o.getDouble("salaryShare");
        JSONObject start = o.getJSONObject("start");
        m.startFrame = start.getString("frame");
        if (frameModels != null && !frameModels.contains(m.startFrame)) {
            throw new JSONException("start.frame: no frame model " + m.startFrame);
        }
        JSONArray placed = start.getJSONArray("modules");
        for (int i = 0; i < placed.length(); i++) {
            JSONObject p = placed.getJSONObject(i);
            Placed pl = new Placed();
            pl.type = p.getString("module");
            if (!m.types.containsKey(pl.type)) throw new JSONException("start.modules[" + i + "]: no module " + pl.type);
            pl.bay = p.getInt("bay");
            pl.x = p.getInt("x");
            pl.y = p.getInt("y");
            pl.rot = p.optInt("rot", 0);
            m.startModules.add(pl);
        }
        m.startEmbarked = start.getInt("embarked");
        return m;
    }

    private static void parseShape(Type type, JSONArray rows, String where) throws JSONException {
        if (rows.length() == 0) throw new JSONException(where + ": no rows");
        List<int[]> cells = new ArrayList<>();
        int w = -1;
        for (int y = 0; y < rows.length(); y++) {
            String line = rows.getString(y);
            if (w < 0) w = line.length();
            if (line.length() != w || w == 0) throw new JSONException(where + ": every row as long as the first");
            for (int x = 0; x < w; x++) {
                char ch = line.charAt(x);
                if (ch == '#') cells.add(new int[] {x, y});
                else if (ch != '.') throw new JSONException(where + ": use # and . only");
            }
        }
        if (cells.isEmpty()) throw new JSONException(where + ": no cells");
        type.shape = cells.toArray(new int[0][]);
        type.w = w;
        type.h = rows.length();
    }
}
