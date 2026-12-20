package fromzero.req;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * A list of requirements and costs, shared by everything that costs something in From Zero: frames, frame-wright
 * work and, later, modules, research, the drive bubble and the leader ship tree. Paying is all or nothing.
 *
 * <p>JSON: a list of objects, one per line:
 * {@code {"credits": 15000}}, {@code {"commodity": "metals", "amount": 200}}, {@code {"item": "corrupted_nanoforge",
 * "count": 1}}, {@code {"ship": "radiant", "count": 1}} (base hull id, given up), {@code {"feat": "systems", "atLeast": 25}},
 * {@code {"flag": "$some_flag", "text": "Finish the Galatia Academy missions"}}, {@code {"level": 10}},
 * {@code {"anyOf": 2, "of": [ ... ]}}. A group holds only kinds that take nothing (feat, flag, level). Story points are
 * refused (0.21.4, the author: "never story points").
 */
public final class Requirements {

    /** A line as shown: indented one step inside a group. */
    public static final class Line {
        public final String text;
        public final boolean met;
        public final int depth;

        Line(String text, boolean met, int depth) {
            this.text = text;
            this.met = met;
            this.depth = depth;
        }
    }

    public static final Requirements NONE = new Requirements(Collections.<Requirement>emptyList());

    private final List<Requirement> list;

    public Requirements(List<Requirement> list) {
        this.list = Collections.unmodifiableList(new ArrayList<>(list));
    }

    public static Requirements of(Requirement... lines) {
        List<Requirement> l = new ArrayList<>();
        for (Requirement r : lines) if (r != null) l.add(r);
        return new Requirements(l);
    }

    public List<Requirement> list() {
        return list;
    }

    public boolean isEmpty() {
        return list.isEmpty();
    }

    /** This list followed by the other one. */
    public Requirements plus(Requirements other) {
        if (other == null || other.isEmpty()) return this;
        List<Requirement> l = new ArrayList<>(list);
        l.addAll(other.list);
        return new Requirements(l);
    }

    /** Every amount times {@code mult}. */
    public Requirements scaled(float mult) {
        List<Requirement> l = new ArrayList<>();
        for (Requirement r : list) l.add(r.scaled(mult));
        return new Requirements(l);
    }

    public boolean met(Player p) {
        for (Requirement r : list) if (!r.met(p)) return false;
        return true;
    }

    /** The credits this list takes, for button captions. */
    public float credits() {
        float c = 0f;
        for (Requirement r : list) if (r instanceof Requirement.Credits) c += ((Requirement.Credits) r).amount;
        return c;
    }

    public List<Line> lines(Player p) {
        List<Line> out = new ArrayList<>();
        for (Requirement r : list) {
            out.add(new Line(r.text(p), r.met(p), 0));
            if (r instanceof Requirement.Group) {
                for (Requirement in : ((Requirement.Group) r).of) out.add(new Line(in.text(p), in.met(p), 1));
            }
        }
        return out;
    }

    /** Checks the whole list, then takes everything it costs. False, with nothing taken, when it is not met. */
    public boolean pay(Player p) {
        if (!met(p)) return false;
        for (Requirement r : list) if (r.pays()) r.pay(p);
        return true;
    }

    /** Gives back what {@link #pay} took, except story points. */
    public void refund(Player p) {
        for (Requirement r : list) if (r.pays()) r.refund(p);
    }

    // ---- JSON ----

    /** Reads a list. {@code where} names the place in the file for error messages. */
    public static Requirements parse(JSONArray a, String where) throws JSONException {
        if (a == null) return NONE;
        List<Requirement> l = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) l.add(parseOne(a.getJSONObject(i), where + "[" + i + "]", false));
        return new Requirements(l);
    }

    private static Requirement parseOne(JSONObject o, String where, boolean inGroup) throws JSONException {
        Requirement r;
        if (o.has("credits")) {
            r = new Requirement.Credits((float) o.getDouble("credits"));
        } else if (o.has("commodity")) {
            r = new Requirement.Commodity(o.getString("commodity"), (float) o.getDouble("amount"));
        } else if (o.has("item")) {
            r = new Requirement.Item(o.getString("item"), o.has("count") ? o.getInt("count") : 1);
        } else if (o.has("storyPoints")) {
            throw new JSONException(where + ": From Zero never costs story points");
        } else if (o.has("ship")) {
            r = new Requirement.Ship(o.getString("ship"), o.has("count") ? o.getInt("count") : 1);
        } else if (o.has("feat")) {
            String key = o.getString("feat");
            if (!fromzero.Feats.isKey(key)) throw new JSONException(where + ": unknown feat \"" + key + "\"");
            r = new Requirement.Feat(key, o.getLong("atLeast"));
        } else if (o.has("flag")) {
            r = new Requirement.Flag(o.getString("flag"), o.getString("text"));
        } else if (o.has("level")) {
            r = new Requirement.Level(o.getInt("level"));
        } else if (o.has("anyOf")) {
            if (inGroup) throw new JSONException(where + ": a group inside a group");
            JSONArray of = o.getJSONArray("of");
            List<Requirement> parts = new ArrayList<>();
            for (int i = 0; i < of.length(); i++) {
                parts.add(parseOne(of.getJSONObject(i), where + ".of[" + i + "]", true));
            }
            int need = o.getInt("anyOf");
            if (need < 1 || need > parts.size()) {
                throw new JSONException(where + ": anyOf " + need + " of " + parts.size() + " lines");
            }
            r = new Requirement.Group(need, parts);
        } else {
            throw new JSONException(where + ": no known kind in " + o);
        }
        if (inGroup && r.pays()) throw new JSONException(where + ": a group can only hold feat, flag and level lines");
        return r;
    }
}
