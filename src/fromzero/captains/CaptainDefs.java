package fromzero.captains;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * 0.11.0 (FZ-28): data/config/from_zero/captains.json: three skill grades (Piloting, Operations, Charisma), random
 * traits, and the price. A broken file stops the game at startup with the reason.
 */
public final class CaptainDefs {

    public static final String PATH = "data/config/from_zero/captains.json";

    public static final String PILOTING = "piloting";
    public static final String OPERATIONS = "operations";
    public static final String CHARISMA = "charisma";

    /** 1.11.0 (FZ-142): a share more or less from the modules of some families on their frame, by grade. */
    public static final class Work {
        /** The modules in the skill's tooltip, such as "Module Fabs". */
        public String name;
        /** What there is more or less of, such as "speed". */
        public String unit;
        public final java.util.Set<String> families = new java.util.HashSet<>();
        public float[] share;
    }

    public static final class Skill {
        public String id;
        public String name;
        public String desc;
        /** The frame properties its grade shifts, each with its steps by grade. */
        public final Map<String, int[]> steps = new LinkedHashMap<>();
        public final List<Work> work = new ArrayList<>();
        /** Stability of the frame's people, by grade; or null. */
        public float[] stability;
    }

    public static final class Trait {
        public String id;
        public String name;
        public boolean good;
        public String desc;
        public final Map<String, Integer> grades = new HashMap<>();
        public final Map<String, Float> families = new HashMap<>();
        public float modules;
        public float crRecovery;
        public float pay;
    }

    public int forHire = 4;
    public float refreshDays = 30f;
    public String faction = "independent";
    /** Grade letters, worst first. A save keeps a grade as its place in this list, so a place never moves. */
    public final List<String> grades = new ArrayList<>();
    /** How often each grade is rolled. 1.7.2 (FZ-134): 0 is a grade no captain has anymore (E). */
    public float[] gradeWeights;
    public final Map<String, Skill> skills = new LinkedHashMap<>();
    /** How often a captain has 0, 1, 2, ... traits. */
    public float[] traitCounts;
    public float goodChance = 0.5f;
    public float payBase = 300f;
    public float payGrowth = 1.1f;
    public float traitScore = 2f;
    public float feeMonths = 12f;
    public final Map<String, Trait> traits = new LinkedHashMap<>();

    public String letter(int grade) {
        return grades.get(Math.max(0, Math.min(grades.size() - 1, grade)));
    }

    /** 1.7.2 (FZ-134): this grade, or the next one up when no captain has it anymore. */
    public int settle(int grade) {
        int g = Math.max(0, grade);
        while (g < gradeWeights.length - 1 && gradeWeights[g] <= 0f) g++;
        return Math.min(g, gradeWeights.length - 1);
    }

    /** 1.10.0 (FZ-140): the grade this many steps up (or down, below 0), counting only grades captains can have. */
    public int shifted(int grade, int by) {
        int g = grade;
        for (int left = Math.abs(by); left > 0; left--) {
            int next = g + (by > 0 ? 1 : -1);
            while (next >= 0 && next < gradeWeights.length && gradeWeights[next] <= 0f) next += by > 0 ? 1 : -1;
            if (next < 0 || next >= gradeWeights.length) return g;
            g = next;
        }
        return g;
    }

    /** The letters captains can have, worst first. */
    public List<String> letters() {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < grades.size(); i++) if (gradeWeights[i] > 0f) out.add(grades.get(i));
        return out;
    }

    public Skill skill(String id) {
        return skills.get(id);
    }

    public Trait trait(String id) {
        return id == null ? null : traits.get(id);
    }

    private static CaptainDefs current = new CaptainDefs();

    public static CaptainDefs get() {
        return current;
    }

    public static void set(CaptainDefs d) {
        current = d;
    }

    private static float[] floats(JSONArray a) throws JSONException {
        if (a == null) return null;
        float[] out = new float[a.length()];
        for (int i = 0; i < out.length; i++) out[i] = (float) a.getDouble(i);
        return out;
    }

    /** {@code properties} are the frame properties a trait may shift, {@code families} the module families. */
    public static CaptainDefs parse(JSONObject o, Set<String> properties, Set<String> families) throws JSONException {
        CaptainDefs d = new CaptainDefs();
        d.forHire = Math.max(1, o.optInt("forHire", 4));
        d.refreshDays = (float) Math.max(1.0, o.optDouble("refreshDays", 30));
        d.faction = o.optString("faction", "independent");
        JSONArray gs = o.getJSONArray("grades");
        for (int i = 0; i < gs.length(); i++) d.grades.add(gs.getString(i));
        int n = d.grades.size();
        if (n == 0) throw new JSONException("captains.json: no grades");
        d.gradeWeights = floats(o.getJSONArray("gradeWeights"));
        if (d.gradeWeights.length != n) throw new JSONException("captains.json: a gradeWeight for every grade");
        JSONArray sk = o.getJSONArray("skills");
        for (int i = 0; i < sk.length(); i++) {
            JSONObject s = sk.getJSONObject(i);
            String where = "captains.json skills[" + i + "]";
            Skill skill = new Skill();
            skill.id = s.getString("id");
            skill.name = s.getString("name");
            skill.desc = s.getString("desc");
            JSONObject props = s.optJSONObject("properties");
            if (props != null) {
                for (java.util.Iterator<?> it = props.sortedKeys(); it.hasNext(); ) {
                    String p = (String) it.next();
                    if (!properties.contains(p)) throw new JSONException(where + ": no property " + p);
                    JSONArray a = props.getJSONArray(p);
                    if (a.length() != n) throw new JSONException(where + ": one number for every grade");
                    int[] steps = new int[n];
                    for (int k = 0; k < n; k++) steps[k] = a.getInt(k);
                    skill.steps.put(p, steps);
                }
            }
            JSONArray effects = s.optJSONArray("effects");
            for (int k = 0; effects != null && k < effects.length(); k++) {
                JSONObject e = effects.getJSONObject(k);
                Work w = new Work();
                w.name = e.getString("name");
                w.unit = e.getString("unit");
                JSONArray fs = e.getJSONArray("families");
                for (int q = 0; q < fs.length(); q++) {
                    if (!families.contains(fs.getString(q))) {
                        throw new JSONException(where + ": no module family " + fs.getString(q));
                    }
                    w.families.add(fs.getString(q));
                }
                w.share = floats(e.getJSONArray("share"));
                if (w.share.length != n) throw new JSONException(where + ": one number for every grade");
                skill.work.add(w);
            }
            skill.stability = floats(s.optJSONArray("stability"));
            if (skill.stability != null && skill.stability.length != n) {
                throw new JSONException(where + ": one number for every grade");
            }
            d.skills.put(skill.id, skill);
        }
        for (String id : new String[] {PILOTING, OPERATIONS, CHARISMA}) {
            if (!d.skills.containsKey(id)) throw new JSONException("captains.json: no skill " + id);
        }
        d.traitCounts = floats(o.getJSONArray("traitCounts"));
        d.goodChance = (float) o.getDouble("goodChance");
        d.payBase = (float) o.getDouble("payBase");
        d.payGrowth = (float) o.getDouble("payGrowth");
        d.traitScore = (float) o.getDouble("traitScore");
        d.feeMonths = (float) o.getDouble("feeMonths");
        JSONArray ts = o.getJSONArray("traits");
        for (int i = 0; i < ts.length(); i++) {
            JSONObject t = ts.getJSONObject(i);
            String where = "captains.json traits[" + i + "]";
            Trait tr = new Trait();
            tr.id = t.getString("id");
            tr.name = t.getString("name");
            tr.good = t.getBoolean("good");
            tr.desc = t.getString("desc");
            JSONObject g = t.optJSONObject("grades");
            if (g != null) {
                for (java.util.Iterator<?> it = g.keys(); it.hasNext(); ) {
                    String p = (String) it.next();
                    if (!properties.contains(p)) throw new JSONException(where + ": no property " + p);
                    tr.grades.put(p, g.getInt(p));
                }
            }
            JSONObject f = t.optJSONObject("families");
            if (f != null) {
                for (java.util.Iterator<?> it = f.keys(); it.hasNext(); ) {
                    String fam = (String) it.next();
                    if (!families.contains(fam)) throw new JSONException(where + ": no module family " + fam);
                    tr.families.put(fam, (float) f.getDouble(fam));
                }
            }
            tr.modules = (float) t.optDouble("modules", 0);
            tr.crRecovery = (float) t.optDouble("crRecovery", 0);
            tr.pay = (float) t.optDouble("pay", 0);
            if (tr.grades.isEmpty() && tr.families.isEmpty() && tr.modules == 0 && tr.crRecovery == 0 && tr.pay == 0) {
                throw new JSONException(where + ": does nothing");
            }
            if (d.traits.put(tr.id, tr) != null) throw new JSONException(where + ": trait id " + tr.id + " twice");
        }
        return d;
    }
}
