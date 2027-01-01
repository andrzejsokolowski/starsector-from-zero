package fromzero.captains;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * 1.14.0 (FZ-150): the frame captains of data/config/from_zero/captains.json. A broken file stops the game at startup with
 * the reason.
 */
public final class CaptainDefs {

    public static final String PATH = "data/config/from_zero/captains.json";

    /** What the two effects are called everywhere (the author's words). */
    public static final String PILOT = "Piloted Frame effect:";
    public static final String FLEET = "Fleet-wide effect:";

    /** One captain as captains.json describes them. */
    public static final class Def {
        public String id;
        public String first;
        public String last;
        /** How they are called, such as "Old Ione"; empty for first and last name. */
        public String title;
        public String gender;
        public final List<String> markets = new ArrayList<>();
        public final List<String> names = new ArrayList<>();
        /** Credits, paid once. */
        public float hire;
        public String pitch;
        /** The Piloted Frame effect and the Fleet-wide effect. */
        public String pilot;
        public String fleet;
        /** One more line, or empty. */
        public String note;
        public final Map<String, Float> numbers = new HashMap<>();
        public boolean ngpCarry;
        /** Only with this mod on, or null. */
        public String mod;

        public String name() {
            if (!title.isEmpty()) return title;
            return (first + " " + last).trim();
        }

        /** A number of their effects; a name captains.json lacks is a mistake in the code. */
        public float n(String key) {
            Float v = numbers.get(key);
            if (v == null) throw new IllegalStateException("captains.json " + id + ": no number " + key);
            return v;
        }

        /** Both effects, as tooltips and the hire option show them. */
        public String text() {
            return PILOT + "\n" + pilot + "\n\n" + FLEET + "\n" + fleet + (note.isEmpty() ? "" : "\n\n" + note);
        }
    }

    private static CaptainDefs current;

    private final Map<String, Def> defs = new LinkedHashMap<>();

    private CaptainDefs() {
    }

    public static CaptainDefs get() {
        if (current == null) throw new IllegalStateException("captains.json is not loaded");
        return current;
    }

    public static void set(CaptainDefs d) {
        current = d;
    }

    public Def def(String id) {
        return id == null ? null : defs.get(id);
    }

    public List<Def> all() {
        return Collections.unmodifiableList(new ArrayList<>(defs.values()));
    }

    /** Takes out the captains of mods that are off. */
    public void keepMods(Predicate<String> on) {
        defs.values().removeIf(d -> d.mod != null && !on.test(d.mod));
    }

    public static CaptainDefs parse(JSONObject o) throws JSONException {
        CaptainDefs out = new CaptainDefs();
        JSONArray list = o.getJSONArray("captains");
        for (int i = 0; i < list.length(); i++) {
            JSONObject c = list.getJSONObject(i);
            Def d = new Def();
            d.id = c.getString("id");
            String where = "captains.json " + d.id;
            d.first = c.getString("first");
            d.last = text(c, "last");
            d.title = text(c, "title");
            d.gender = c.optString("gender", "any");
            JSONArray m = c.getJSONArray("markets");
            for (int k = 0; k < m.length(); k++) d.markets.add(m.getString(k));
            JSONArray n = c.optJSONArray("names");
            if (n != null) for (int k = 0; k < n.length(); k++) d.names.add(n.getString(k));
            d.hire = (float) c.getDouble("hire");
            d.pitch = c.getString("pitch");
            d.pilot = c.getString("pilot");
            d.fleet = c.getString("fleet");
            d.note = text(c, "note");
            JSONObject numbers = c.getJSONObject("numbers");
            for (Iterator<?> it = numbers.keys(); it.hasNext(); ) {
                String k = (String) it.next();
                d.numbers.put(k, (float) numbers.getDouble(k));
            }
            d.ngpCarry = c.optBoolean("ngpCarry", false);
            d.mod = c.has("mod") && !c.isNull("mod") ? c.getString("mod") : null;
            if (d.hire <= 0f) throw new JSONException(where + ": hire must be above 0");
            if (out.defs.put(d.id, d) != null) throw new JSONException(where + ": listed twice");
        }
        return out;
    }

    private static String text(JSONObject o, String key) {
        return o.isNull(key) ? "" : o.optString(key, "");
    }
}
