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
 */
public final class Modules {

    public static final String PATH = "data/config/from_zero/modules.json";

    /** What a family's modules add up to. */
    public static final String CARGO = "cargo";
    public static final String FUEL = "fuel";
    public static final String CREW = "crew";
    public static final String HOUSING = "housing";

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
    }

    public static final class Synergy {
        public String id;
        public String name;
        public String scope;
        public String desc;
        public float bonus;
        public int minModules;
        public int minFrames;
        public String family;
        public final List<String> needs = new ArrayList<>();
        public final List<String> boosts = new ArrayList<>();
    }

    public final Map<String, Family> families = new LinkedHashMap<>();
    public final Map<String, Type> types = new LinkedHashMap<>();
    public final List<Synergy> synergies = new ArrayList<>();
    public float housingPerCapacity;
    public float salaryShare;
    public float removeRefund;
    public String startFrame;
    public final List<String> startModules = new ArrayList<>();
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
        return types.get(id);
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
            strings(s.optJSONArray("needs"), y.needs);
            strings(s.optJSONArray("boosts"), y.boosts);
            for (String f : y.needs) if (!m.families.containsKey(f)) throw new JSONException(where + ": no family " + f);
            for (String f : y.boosts) if (!m.families.containsKey(f)) throw new JSONException(where + ": no family " + f);
            if (!"set".equals(y.scope) && !"frame".equals(y.scope) && !"fleet".equals(y.scope)) {
                throw new JSONException(where + ": scope must be set, frame or fleet");
            }
            if ("fleet".equals(y.scope) && (y.family == null || !m.families.containsKey(y.family))) {
                throw new JSONException(where + ": a fleet synergy needs a family");
            }
            m.synergies.add(y);
        }
        m.housingPerCapacity = (float) o.getDouble("housingPerCapacity");
        m.salaryShare = (float) o.getDouble("salaryShare");
        m.removeRefund = (float) o.getDouble("removeRefund");
        JSONObject start = o.getJSONObject("start");
        m.startFrame = start.getString("frame");
        if (frameModels != null && !frameModels.contains(m.startFrame)) {
            throw new JSONException("start.frame: no frame model " + m.startFrame);
        }
        strings(start.getJSONArray("modules"), m.startModules);
        for (String id : m.startModules) if (!m.types.containsKey(id)) throw new JSONException("start: no module " + id);
        m.startEmbarked = start.getInt("embarked");
        return m;
    }

    private static void strings(JSONArray a, List<String> out) throws JSONException {
        if (a == null) return;
        for (int i = 0; i < a.length(); i++) out.add(a.getString(i));
    }
}
