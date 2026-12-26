package fromzero.frames;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import fromzero.req.Requirements;

/**
 * Frame models, their tiers, properties and the trait table, from data/config/from_zero/frames.json and
 * frame_traits.json. Read once when the game starts; a broken file stops the game with the reason.
 */
public final class Catalog {

    public static final String FRAMES_PATH = "data/config/from_zero/frames.json";
    public static final String TRAITS_PATH = "data/config/from_zero/frame_traits.json";

    /** Grades from worst to best: index 0 is F, 7 is S+. */
    public static final String[] GRADES = {"F", "E", "D", "C", "B", "A", "S", "S+"};
    public static final int MAX_GRADE = GRADES.length - 1;

    public static final String WEIGHT = "weight";
    /** 0.4.0: fuel per light-year and sensor profile per point of weight follow these grades. */
    public static final String FUEL = "fuel";
    public static final String STEALTH = "stealth";
    /** 0.5.0 (FZ-45); 0.7.0: the frame's own supplies per month (its tier's supplies) follow this grade. */
    public static final String MAINTENANCE = "maintenance";
    /** 0.7.0: the frame's push in the drive bubble (its tier's weight x fleet frameThrust) follows this grade. */
    public static final String ENGINES = "engines";

    public static final class Property {
        public String id;
        public String name;
        public String desc;
    }

    public static final class Tier {
        public int tier;
        public float weight;
        /** 0.7.0: supplies per month at Maintenance grade C. */
        public float supplies;
        /** 0.19.2 (FZ-93): sensor profile at Stealth grade C, like a base game civilian hull of the size. */
        public float profile;
        /** Days an order of this tier takes. */
        public int days;
        /** What a merchant asks on top of the price. */
        public Requirements buy = Requirements.NONE;
        /** What an order at your colony takes on top of its credits. */
        public Requirements order = Requirements.NONE;
        /** 0.19.0 (FZ-91): false from tier V up: an order takes only its materials, no credits. */
        public boolean credits = true;
        /** 0.27.0 (FZ-110): what {@link #order}'s goods come to at the base game's prices. */
        public float orderWorth;
    }

    /** 0.28.0 (FZ-106): what makes a frame one of a kind: its rule, its guards and where it drifts (Uniques, Guards). */
    public static final class Unique {
        public String rule;
        public String guard;
        public String place;
        /** The rule's number: a share, cells a month or days. */
        public float amount;
        /** Cells open at the start, for one that grows. */
        public int start;
    }

    public static final class Model {
        public String id;
        public String name;
        public int tier;
        /**
         * 0.19.0 (FZ-91, the author: "Tier III+ is just an upgraded version of tier III, unlocked by unlocking the next
         * tier"): shown as III+, never sold by merchants, unlocked by the next tier's research node.
         */
        public boolean plus;
        /** A merchant's price; an order's credits are a share of it. From tier V, where neither takes credits, what it costs. */
        public float price;
        /** 0.27.0 (FZ-110): this many times the tier's goods for an order (plus frames from tier V). */
        public float orderMult = 1f;
        public String desc;
        /** Sprite key in the "fz_frames" graphics category (data/config/settings.json). */
        public String art;
        public final Map<String, Integer> grades = new HashMap<>();
        /** 0.4.0: the cells on its picture. */
        public Layout grid;
        /** 0.28.0 (FZ-106): set on a frame that exists once a campaign. Never sold, ordered or researched. */
        public Unique unique;

        public int grade(String property) {
            Integer g = grades.get(property);
            return g == null ? 3 : g;
        }
    }

    public static final class Trait {
        public String id;
        public String name;
        public boolean good;
        public String desc;
        public final Map<String, Integer> shifts = new HashMap<>();
        /** 0.9.2 (FZ-60): by module family, a share more (or less) that its modules on this frame give. */
        public final Map<String, Float> families = new HashMap<>();
        /** 0.9.2: embarked crew the frame houses on top of its own. */
        public int housing;

        /** 0.9.2: what the trait touches (properties, module families, housing): two traits never touch the same thing. */
        public java.util.Set<String> touches() {
            java.util.Set<String> out = new java.util.HashSet<>(shifts.keySet());
            for (String f : families.keySet()) out.add("family:" + f);
            if (housing != 0) out.add("housing");
            return out;
        }
    }

    /** 0.5.0 (FZ-15): what a frame ordered at a colony with this industry gets. */
    public static final class YardBonus {
        public String industry;
        /** Every grade goes up this much. */
        public int grades;
        /** This many good traits are rolled. */
        public int goodTraits;
    }

    public final Map<String, Property> properties = new LinkedHashMap<>();
    public final Map<Integer, Tier> tiers = new HashMap<>();
    public final Map<String, Model> models = new LinkedHashMap<>();
    public final Map<String, Trait> traits = new LinkedHashMap<>();
    public float[] weightMult = new float[GRADES.length];
    /** 0.4.0: fuel use and sensor profile per weight, by the Fuel efficiency and Stealth grades. */
    public float[] useMult = new float[GRADES.length];
    public float fuelPerWeight;
    /** 0.7.0: the frame's push by Engines grade. */
    public float[] engineMult = new float[GRADES.length];

    // Shop
    public float shopRefreshDays;
    public int shopMinSize;
    public final Map<Integer, Integer> shopMaxTierBySize = new HashMap<>();
    /** 0.19.0 (FZ-91): the top tier on markets where AI cores are legal (Tri-Tachyon and the like), 0 for none. */
    public int shopAiMarketTier;
    /**
     * 0.19.1 (FZ-91 Changes): Fractal Fragments for an Omega-type ship: its fleet points divided by this (at least 1, at
     * most fragmentsMax); Omega-type by hull tag, base hull id or faction.
     */
    public float fragmentsPerFleetPoints;
    public int fragmentsMax;
    public final List<String> fragmentTags = new ArrayList<>();
    public final List<String> fragmentHulls = new ArrayList<>();
    public final List<String> fragmentFactions = new ArrayList<>();
    public static final String FRAGMENT = "fz_fractal_fragment";
    /** 0.26.0 (FZ-105): derelict frames by tier, and what getting one running, repairing and stripping it comes to. */
    public final Map<Integer, Integer> derelictTiers = new java.util.TreeMap<>();
    public float derelictPlus;
    public float derelictModule;
    public float derelictRare;
    public float derelictFix;
    public float derelictStrip;
    public float derelictSell = 1f;
    public final List<String> derelictBasics = new ArrayList<>();
    public float traitPriceStep;
    public float sellFraction;

    // Yards
    public int yardBasicMaxTier;
    public int yardAdvancedMaxTier;
    public final List<String> advancedIndustries = new ArrayList<>();
    public final List<String> advancedItems = new ArrayList<>();
    public float orderPriceMult;
    /** 0.5.0: frame models you can order from the start. */
    public final List<String> startBlueprints = new ArrayList<>();
    /** 0.5.0: by industry id, best first as listed. */
    public final Map<String, YardBonus> yardBonus = new LinkedHashMap<>();
    /** 0.22.0: how fast a colony's yard builds, by its heavy industry's id (order days divided by it; 1 if not listed). */
    public final Map<String, Float> yardSpeed = new LinkedHashMap<>();

    // 0.5.0: the fleet's rules (FZ-30 drive bubble burn, FZ-52 other mods). 0.9.2 (FZ-61): burn is the slowest ship's
    // plus 1 for every burnStep of thrust over weight. 0.23.0: no tugs (the author: "Remove the tug stuff completely").
    public float frameThrust;
    public float maxBurn;
    /** 0.11.1 (FZ-61 Changes): the base burn every fleet starts from (research and skills add to it). */
    public float baseBurn;
    /**
     * 0.22.0 (FZ-81 Changes 3): extra burn +1 for each step thrust over weight reaches (1.2, 1.65, 2, ...), the same
     * steps downward for weight over thrust, at most {@link #maxBurnLoss}.
     */
    public float[] burnSteps = new float[0];
    public int maxBurnLoss;
    /** 0.22.0: frames a fleet may have (owned plus on order) before research. */
    public int frameLimit = 4;
    public final List<String> logisticsTags = new ArrayList<>();
    public final List<String> logisticsMods = new ArrayList<>();
    public final List<String> keepMults = new ArrayList<>();

    /** Trait rolls: chance of none, one and two traits. */
    public float rollNone;
    public float rollOne;

    private static Catalog current;

    public static Catalog get() {
        if (current == null) throw new IllegalStateException("From Zero: the frame catalog is not loaded");
        return current;
    }

    public static void set(Catalog c) {
        current = c;
    }

    public static String grade(int g) {
        return GRADES[Math.max(0, Math.min(MAX_GRADE, g))];
    }

    private static final String[] ROMAN = {"0", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    /** 0.15.0 (FZ-31, the author: "change to roman numerals"): a frame tier as I to X. */
    public static String roman(int tier) {
        return tier >= 0 && tier < ROMAN.length ? ROMAN[tier] : String.valueOf(tier);
    }

    /** 0.19.0 (FZ-91): a model's tier as players read it: III, or III+ for a plus frame. */
    public static String tierName(Model m) {
        return m == null ? "" : roman(m.tier) + (m.plus ? "+" : "");
    }

    public Model model(String id) {
        return models.get(id);
    }

    public Trait trait(String id) {
        return traits.get(id);
    }

    public Tier tier(int t) {
        return tiers.get(t);
    }

    /** The frames of a tier without the unique one: what is sold, ordered, researched and found damaged. */
    public List<Model> modelsOfTier(int tier) {
        List<Model> out = new ArrayList<>();
        for (Model m : models.values()) if (m.tier == tier && m.unique == null) out.add(m);
        return out;
    }

    /** 1.8.1 (FZ-136): the model whose research a frame found in space needs: its own, or a plain one of its tier for a unique one. */
    public Model researchedAs(Model m) {
        if (m == null || m.unique == null) return m;
        for (Model x : modelsOfTier(m.tier)) if (!x.plus) return x;
        return null;
    }

    /** 1.5.0 (FZ-128): whether some frame merchant sells this model: every frame up to their top tier, but no unique one. */
    public boolean sold(Model m) {
        int top = shopAiMarketTier;
        for (int t : shopMaxTierBySize.values()) top = Math.max(top, t);
        return m != null && m.unique == null && m.tier <= top;
    }

    public int maxTier() {
        int max = 0;
        for (Integer t : tiers.keySet()) max = Math.max(max, t);
        return max;
    }

    /** Every frame but the unique ones. */
    public List<Model> allModels() {
        List<Model> out = new ArrayList<>();
        for (Model m : models.values()) if (m.unique == null) out.add(m);
        return Collections.unmodifiableList(out);
    }

    /** 0.28.0 (FZ-106): the unique frames, lowest tier first. */
    public List<Model> uniqueModels() {
        List<Model> out = new ArrayList<>();
        for (Model m : models.values()) if (m.unique != null) out.add(m);
        out.sort(java.util.Comparator.comparingInt(m -> m.tier));
        return out;
    }

    // ---- Reading ----

    public static Catalog parse(JSONObject frames, JSONObject traitFile) throws JSONException {
        Catalog c = new Catalog();
        JSONArray props = frames.getJSONArray("properties");
        for (int i = 0; i < props.length(); i++) {
            JSONObject o = props.getJSONObject(i);
            Property p = new Property();
            p.id = o.getString("id");
            p.name = o.getString("name");
            p.desc = o.getString("desc");
            c.properties.put(p.id, p);
        }
        for (String need : new String[] {WEIGHT, FUEL, STEALTH, MAINTENANCE, ENGINES}) {
            if (!c.properties.containsKey(need)) throw new JSONException("properties: " + need + " is needed");
        }
        c.weightMult = floats(frames.getJSONArray("weightMult"), "weightMult");
        c.useMult = floats(frames.getJSONArray("useMult"), "useMult");
        c.fuelPerWeight = (float) frames.getDouble("fuelPerWeight");
        c.engineMult = floats(frames.getJSONArray("engineMult"), "engineMult");

        JSONArray tiers = frames.getJSONArray("tiers");
        for (int i = 0; i < tiers.length(); i++) {
            JSONObject o = tiers.getJSONObject(i);
            Tier t = new Tier();
            t.tier = o.getInt("tier");
            String where = "tiers[" + i + "]";
            t.weight = (float) o.getDouble("weight");
            t.supplies = (float) o.getDouble("supplies");
            t.profile = (float) o.getDouble("profile");
            t.days = o.getInt("days");
            t.buy = Requirements.parse(o.optJSONArray("buy"), where + ".buy");
            t.order = Requirements.parse(o.optJSONArray("order"), where + ".order");
            t.credits = o.optBoolean("credits", true);
            t.orderWorth = (float) o.getDouble("orderWorth");
            if (c.tiers.put(t.tier, t) != null) throw new JSONException(where + ": tier " + t.tier + " twice");
        }

        JSONArray models = frames.getJSONArray("models");
        for (int i = 0; i < models.length(); i++) {
            JSONObject o = models.getJSONObject(i);
            String where = "models[" + i + "]";
            Model m = new Model();
            m.id = o.getString("id");
            m.name = o.getString("name");
            m.tier = o.getInt("tier");
            m.plus = o.optBoolean("plus", false);
            m.price = (float) o.getDouble("price");
            m.orderMult = (float) o.optDouble("orderMult", 1);
            // 0.22.0 (the author: "I don't like the flavour texts ... Get rid of all of them"): no model has one now.
            m.desc = o.optString("desc", "");
            m.art = o.getString("art");
            if (!c.tiers.containsKey(m.tier)) throw new JSONException(where + ": no tier " + m.tier);
            JSONObject g = o.getJSONObject("grades");
            for (String p : c.properties.keySet()) {
                if (!g.has(p)) throw new JSONException(where + " (" + m.id + "): no grade for " + p);
                m.grades.put(p, gradeIndex(g.getString(p), where + ".grades." + p));
            }
            m.grid = Layout.parse(o.getJSONObject("grid"), where + " (" + m.id + ").grid");
            m.unique = unique(o.optJSONObject("unique"), m, where + " (" + m.id + ").unique");
            if (c.models.put(m.id, m) != null) throw new JSONException(where + ": model id " + m.id + " twice");
        }
        for (Integer t : c.tiers.keySet()) {
            if (c.modelsOfTier(t).isEmpty()) throw new JSONException("tier " + t + " has no models");
        }

        JSONObject shop = frames.getJSONObject("shop");
        c.shopRefreshDays = (float) shop.getDouble("refreshDays");
        c.shopMinSize = shop.getInt("minSize");
        JSONObject bySize = shop.getJSONObject("maxTierBySize");
        for (java.util.Iterator<?> it = bySize.keys(); it.hasNext(); ) {
            String k = (String) it.next();
            c.shopMaxTierBySize.put(Integer.parseInt(k), bySize.getInt(k));
        }
        c.shopAiMarketTier = shop.optInt("aiMarketTier", 0);
        JSONObject frag = frames.optJSONObject("fragments");
        if (frag != null) {
            c.fragmentsPerFleetPoints = (float) frag.getDouble("perFleetPoints");
            c.fragmentsMax = frag.getInt("max");
            strings(frag.getJSONArray("tags"), c.fragmentTags);
            strings(frag.getJSONArray("hulls"), c.fragmentHulls);
            strings(frag.getJSONArray("factions"), c.fragmentFactions);
        }
        JSONObject der = frames.optJSONObject("derelicts");
        if (der != null) {
            JSONObject byTier = der.getJSONObject("tiers");
            for (java.util.Iterator<?> it = byTier.keys(); it.hasNext();) {
                String k = (String) it.next();
                if (c.tier(Integer.parseInt(k)) == null) throw new JSONException("derelicts.tiers: no tier " + k);
                c.derelictTiers.put(Integer.parseInt(k), byTier.getInt(k));
            }
            c.derelictPlus = (float) der.getDouble("plusChance");
            c.derelictModule = (float) der.getDouble("moduleChance");
            c.derelictRare = (float) der.getDouble("rareModuleChance");
            c.derelictFix = (float) der.getDouble("fixShare");
            c.derelictStrip = (float) der.getDouble("stripShare");
            c.derelictSell = (float) der.getDouble("sellShare");
            strings(der.getJSONArray("basics"), c.derelictBasics);
        }
        c.traitPriceStep = (float) shop.getDouble("traitPriceStep");
        c.sellFraction = (float) shop.getDouble("sellFraction");

        JSONObject fleet = frames.getJSONObject("fleet");
        c.frameThrust = (float) fleet.getDouble("frameThrust");
        JSONArray steps = fleet.getJSONArray("burnSteps");
        c.burnSteps = new float[steps.length()];
        for (int i = 0; i < steps.length(); i++) {
            c.burnSteps[i] = (float) steps.getDouble(i);
            if (c.burnSteps[i] <= 1f || (i > 0 && c.burnSteps[i] <= c.burnSteps[i - 1])) {
                throw new JSONException("fleet.burnSteps: above 1 and rising");
            }
        }
        c.maxBurnLoss = fleet.getInt("maxBurnLoss");
        c.frameLimit = fleet.getInt("frameLimit");
        if (c.frameLimit < 1) throw new JSONException("fleet.frameLimit: at least 1");
        c.maxBurn = (float) fleet.getDouble("maxBurn");
        c.baseBurn = (float) fleet.getDouble("baseBurn");
        strings(fleet.getJSONArray("logisticsTags"), c.logisticsTags);
        strings(fleet.getJSONArray("logisticsMods"), c.logisticsMods);
        strings(fleet.getJSONArray("keepMults"), c.keepMults);

        JSONObject yard = frames.getJSONObject("yard");
        c.yardBasicMaxTier = yard.getInt("basicMaxTier");
        c.yardAdvancedMaxTier = yard.getInt("advancedMaxTier");
        strings(yard.getJSONArray("advancedIndustries"), c.advancedIndustries);
        JSONObject speed = yard.optJSONObject("speed");
        if (speed != null) {
            for (java.util.Iterator<?> it = speed.keys(); it.hasNext(); ) {
                String id = (String) it.next();
                float v = (float) speed.getDouble(id);
                if (v <= 0f) throw new JSONException("yard.speed." + id + ": above 0");
                c.yardSpeed.put(id, v);
            }
        }
        strings(yard.getJSONArray("advancedItems"), c.advancedItems);
        c.orderPriceMult = (float) yard.getDouble("orderPriceMult");
        strings(yard.getJSONArray("startBlueprints"), c.startBlueprints);
        for (String id : c.startBlueprints) {
            if (!c.models.containsKey(id)) throw new JSONException("yard.startBlueprints: no model " + id);
        }
        JSONObject bonus = yard.optJSONObject("bonus");
        if (bonus != null) {
            for (java.util.Iterator<?> it = bonus.keys(); it.hasNext(); ) {
                String k = (String) it.next();
                JSONObject o = bonus.getJSONObject(k);
                YardBonus b = new YardBonus();
                b.industry = k;
                b.grades = o.optInt("grades", 0);
                b.goodTraits = o.optInt("goodTraits", 0);
                c.yardBonus.put(k, b);
            }
        }

        JSONArray traits = traitFile.getJSONArray("traits");
        for (int i = 0; i < traits.length(); i++) {
            JSONObject o = traits.getJSONObject(i);
            String where = "frame_traits.json traits[" + i + "]";
            Trait t = new Trait();
            t.id = o.getString("id");
            t.name = o.getString("name");
            t.good = o.getBoolean("good");
            t.desc = o.getString("desc");
            if (o.has("grades") && !o.isNull("grades")) {
                JSONObject g = o.getJSONObject("grades");
                for (java.util.Iterator<?> it = g.keys(); it.hasNext(); ) {
                    String p = (String) it.next();
                    if (!c.properties.containsKey(p)) throw new JSONException(where + ": no property " + p);
                    t.shifts.put(p, g.getInt(p));
                }
            }
            if (o.has("families") && !o.isNull("families")) {
                JSONObject g = o.getJSONObject("families");
                for (java.util.Iterator<?> it = g.keys(); it.hasNext(); ) {
                    String fam = (String) it.next();
                    t.families.put(fam, (float) g.getDouble(fam));
                }
            }
            t.housing = o.optInt("housing", 0);
            if (c.traits.put(t.id, t) != null) throw new JSONException(where + ": trait id " + t.id + " twice");
        }
        JSONObject roll = traitFile.getJSONObject("roll");
        c.rollNone = (float) roll.getDouble("none");
        c.rollOne = (float) roll.getDouble("one");
        return c;
    }

    private static Unique unique(JSONObject o, Model m, String where) throws JSONException {
        if (o == null) return null;
        Unique u = new Unique();
        u.rule = o.getString("rule");
        u.guard = o.getString("guard");
        u.place = o.getString("place");
        u.amount = (float) o.optDouble("amount", 0);
        u.start = o.optInt("start", 0);
        if (!Uniques.RULES.contains(u.rule)) throw new JSONException(where + ".rule: no rule " + u.rule);
        if (!Guards.KINDS.contains(u.guard)) throw new JSONException(where + ".guard: no guards " + u.guard);
        if (!Uniques.PLACES.contains(u.place)) throw new JSONException(where + ".place: no place " + u.place);
        if (m.desc.isEmpty()) throw new JSONException(where + ": the frame's desc says what the rule does");
        boolean counts = Uniques.VARIETY.equals(u.rule) || Uniques.GROWS.equals(u.rule) || Uniques.RETURNS.equals(u.rule);
        if (counts && u.amount <= 0f) throw new JSONException(where + ".amount: above 0");
        if (Uniques.GROWS.equals(u.rule) && (u.start < 1 || u.start >= m.grid.cells())) {
            throw new JSONException(where + ".start: at least 1 and less than its cells");
        }
        return u;
    }

    private static int gradeIndex(String g, String where) throws JSONException {
        for (int i = 0; i < GRADES.length; i++) if (GRADES[i].equals(g)) return i;
        throw new JSONException(where + ": \"" + g + "\" is not a grade (F, E, D, C, B, A, S, S+)");
    }

    private static float[] floats(JSONArray a, String where) throws JSONException {
        if (a.length() != GRADES.length) throw new JSONException(where + ": needs " + GRADES.length + " numbers");
        float[] f = new float[a.length()];
        for (int i = 0; i < f.length; i++) f[i] = (float) a.getDouble(i);
        return f;
    }

    private static void strings(JSONArray a, List<String> out) throws JSONException {
        for (int i = 0; i < a.length(); i++) out.add(a.getString(i));
    }
}
