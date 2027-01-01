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
    /** 0.5.0 (FZ-50): builds modules, worked by its crew. */
    public static final String FABRICATE = "fabricate";
    /** 0.7.0: sensor range for the fleet (no module has it yet). */
    public static final String SENSOR = "sensor";
    /** 0.10.0 (FZ-36): research points a day, worked by its crew (scientists). */
    public static final String RESEARCH = "research";
    /** 0.11.0 (FZ-25): room in the frames' own stores. */
    public static final String STORES = "stores";
    /** 0.11.0 (FZ-25): sells stock above its maximum while docked, units a month at full crew. */
    public static final String TRADE = "trade";
    /** 0.11.0 (FZ-25, FZ-29): a production module: its uses, makes and tools do the work. */
    public static final String PRODUCE = "produce";
    /** 0.17.0 (FZ-32): mines ore and rare ore from planets and asteroids near the fleet, each once a while. */
    public static final String MINE = "mine";
    /** 0.17.0 (FZ-75): draws volatiles from gas giants and nebulae (the Omega one also hyperspace clouds). */
    public static final String SIPHON = "siphon";
    /**
     * 0.18.0 (FZ-82): builds ships, weapons and fighter wings on the Production page; its amount is thousands of credits'
     * worth of work a day at full crew.
     */
    public static final String NANOFORGE = "nanoforge";
    /** 0.20.0 (FZ-84): Entertainment Decks: stability points. */
    public static final String STABILITY = "stability";
    /** 0.20.0 (FZ-34): fleet support, in percent: fewer supplies a month and less fuel per light-year for every ship and frame. */
    public static final String MAINTENANCE = "maintenance";
    public static final String RECYCLE = "recycle";
    /** 0.20.0 (FZ-34): percent more thrust from the frames' engines. */
    public static final String MIXTURE = "mixture";
    /** 0.20.0 (FZ-34): percent more salvage (derelicts, debris and battles). */
    public static final String SALVAGE = "salvage";
    /** 0.26.0 (FZ-104): a rare module that does nothing but its rule (see {@link Rares}). */
    public static final String RULE = "rule";
    /** 0.26.0 (FZ-108): counts as a Vaults of Knowledge Research Facility. */
    public static final String COLONIAL = "colonial";

    /**
     * 0.17.0 (FZ-32, FZ-75): what mining and suction modules get from one visit at full strength, and how long each place
     * then rests (modules.json "extraction").
     */
    public static final class Extract {
        /** How far past a planet's surface the fleet may be. */
        public float range = 300f;
        public float planetDays = 30f;
        public float beltDays = 30f;
        public float nebulaDays = 30f;
        public float cloudDays = 5f;
        /** By planet condition id: ore_sparse to ore_ultrarich, rare_ore_*, volatiles_*. */
        public final Map<String, Float> ore = new LinkedHashMap<>();
        public final Map<String, Float> rareOre = new LinkedHashMap<>();
        public final Map<String, Float> volatiles = new LinkedHashMap<>();
        /** Asteroid belts and fields: ore and rare ore. */
        public final Map<String, Float> belt = new LinkedHashMap<>();
        public final Map<String, Float> field = new LinkedHashMap<>();
        /** Volatiles from a gas giant with none of the volatiles conditions, a nebula, and hyperspace clouds. */
        public float gasGiant;
        public float nebula;
        public float clouds;
        /** 0.24.0 (FZ-100, Abyssal siphons): what suction devices draw in deep hyperspace, and how often. */
        public final Map<String, Float> abyss = new LinkedHashMap<>();
        public float abyssDays = 5f;
        /** 0.27.2 (FZ-110): what one visit to a place gives the whole fleet at most, by commodity id. */
        public final Map<String, Float> most = new LinkedHashMap<>();
    }

    public Extract extract = new Extract();

    public static final String SMALL = "small";
    public static final String MEDIUM = "medium";
    /** 0.8.0: set bonus level 3; modules of this size since 0.16.0 (FZ-72). */
    public static final String LARGE = "large";
    /** 0.16.0 (FZ-72): set bonus level 4. */
    public static final String XL = "xl";
    private static final String[] SIZES = {SMALL, MEDIUM, LARGE, XL};
    /** 0.17.0 (FZ-79, the author: "standardize the sizes of modules into letters ... S -> M -> L -> XL"). */
    private static final String[] SIZE_NAMES = {"S", "M", "L", "XL"};

    /** A Build list category button. */
    public static final class Category {
        public String id;
        public String name;
        /** The commodity whose cargo icon is drawn on the button. */
        public String icon;
    }

    /** 0 for small, 1 for medium, 2 for large, 3 for xl (-1 for anything else): a fabricator builds sizes up to its own. */
    public static int sizeRank(String size) {
        for (int i = 0; i < SIZES.length; i++) if (SIZES[i].equals(size)) return i;
        return -1;
    }

    /** "Small", "Medium", "Large" or "XL", as the module cards write it. */
    public static String sizeName(String size) {
        int r = sizeRank(size);
        return r < 0 ? String.valueOf(size) : SIZE_NAMES[r];
    }

    /** 0.18.7 (FZ-92): how many module sizes there are; set bonus levels go from 1 to this. */
    public static int sizeCount() {
        return SIZES.length;
    }

    /** 0.18.7 (FZ-92): "S", "M", "L" or "XL" by size rank. */
    public static String sizeLetter(int rank) {
        return SIZE_NAMES[Math.max(0, Math.min(SIZE_NAMES.length - 1, rank))];
    }

    /**
     * 0.16.0 (FZ-72): a fabricator builds modules up to its own size, and the fabricator one size up (so the first
     * Medium Fabricator can be built by a Small one; before this nothing could build it).
     */
    public static boolean fabricatorBuilds(Type fab, Type t) {
        return fabricatorBuilds(fab, t, 0);
    }

    /** 1.14.0 (FZ-150): the same with the sizes {@code bigger} it builds on this frame (Scrapjaw Nyx). */
    public static boolean fabricatorBuilds(Type fab, Type t, int bigger) {
        // 0.26.0 (FZ-104, the author: "No possibility of making them yourself"): no Module Fab builds a rare module.
        if (fab == null || fab.builds == null || t == null || t.rare) return false;
        int r = Math.min(SIZES.length - 1, sizeRank(fab.builds) + bigger);
        return r >= sizeRank(t.size) || (t.isFabricator() && sizeRank(t.size) == r + 1);
    }

    /** What a fabricator builds, for its card: "Builds S and M modules and the Module Fab (L)". */
    public String buildsLine(Type fab) {
        return buildsLine(fab, 0);
    }

    public String buildsLine(Type fab, int bigger) {
        int r = Math.min(SIZES.length - 1, sizeRank(fab.builds) + bigger);
        String sizes = r <= 0 ? "Builds S modules" : r == 1 ? "Builds S and M modules"
                : r >= SIZES.length - 1 ? "Builds modules of every size" : "Builds S, M and L modules";
        for (Type t : allTypes()) {
            if (!t.rare && t.isFabricator() && sizeRank(t.size) == r + 1) return sizes + " and the " + t.name;
        }
        return sizes;
    }

    public static final String SET = "set";
    public static final String TOUCH = "touch";
    public static final String FLEET = "fleet";
    /** 1.1.0 (FZ-123, Clear signal): no module shares an edge with it. */
    public static final String ALONE = "alone";

    public static final class Family {
        public String id;
        public String name;
        public String effect;
        public String desc;
        /** The Build list category it shows under; null for the rare modules that belong to none (0.26.0). */
        public String category;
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
        /** small or medium. */
        public String size = SMALL;
        /** For a fabricator: the largest size it builds; null for other modules. */
        public String builds;

        public boolean isFabricator() {
            return builds != null;
        }

        /** 0.26.0: the size rank of Nanoforge it builds as: its own size, or modules.json "forges". */
        public int forgeRank() {
            return sizeRank(forges == null ? size : forges);
        }

        /** 0.26.0: what it does at full crew, to compare modules of one family: mining by its take, a Module Fab by its work. */
        public float output() {
            return amount * yield * (isFabricator() ? crew : 1);
        }
        public Requirements cost = Requirements.NONE;

        /** 1.10.0 (FZ-140): what building it takes now, with the rules of Rule Book - Renewed on it. */
        public Requirements cost() {
            return fromzero.RuleHooks.cost(cost);
        }

        /** 1.10.0 (FZ-140): crew-days of work it takes now, with the rules on it. */
        public float work() {
            return fromzero.RuleHooks.work(work);
        }

        /** 0.17.0: for mining and suction modules, their take as a multiple of modules.json "extraction". */
        public float yield = 1f;
        /** 0.17.0 (FZ-75): a suction module that also draws from hyperspace clouds. */
        public boolean clouds;
        /** 0.18.0 (FZ-82): a Nanoforge (its family's effect is {@link #NANOFORGE}). */
        public boolean nanoforge;
        /** 0.18.0 (FZ-82): what a Nanoforge charges for an item, times its base value (the XL 0.75). */
        public float costMult = 1f;
        /**
         * 0.11.0 (FZ-25, the design: every module uses up goods, makes goods and needs goods in stock): by commodity id,
         * units a month at 100% strength. Tools are needed in the stores and not used up.
         */
        public final Map<String, Float> uses = new LinkedHashMap<>();
        public final Map<String, Float> makes = new LinkedHashMap<>();
        public final Map<String, Float> tools = new LinkedHashMap<>();
        /** 1.9.0 (FZ-138): what it uses and makes while it is switched over ({@link Module#alt}). Empty: it has no switch. */
        public final Map<String, Float> altUses = new LinkedHashMap<>();
        public final Map<String, Float> altMakes = new LinkedHashMap<>();

        /** 1.9.0 (FZ-138): a module with two kinds of goods, one at a time: a refinery makes metals or transplutonics. */
        public boolean switches() {
            return !altMakes.isEmpty();
        }

        public Map<String, Float> uses(boolean alt) {
            return alt && switches() ? altUses : uses;
        }

        public Map<String, Float> makes(boolean alt) {
            return alt && switches() ? altMakes : makes;
        }
        /** 0.26.0 (FZ-104): found, never built: no blueprint, no cost, no scrapping. */
        public boolean rare;
        /** 0.26.0: what a rare module does to the modules around it (one of {@link Rares#RULES}), or null. */
        public String rule;
        /** 0.26.0: the rule as its card says it, or null. */
        public String ruleText;
        /** 0.26.0: what a rare module costs as an item. */
        public float value;
        /**
         * 0.26.0 (FZ-104 Changes 2, the author: "They should have improved effects, efficiency or the same effects but at a
         * smaller landprint"): the buildable module this rare one does the work of, or null, and how many of them.
         */
        public String like;
        public int likeCount = 1;
        /** 0.26.0: the size of Nanoforge it builds as, when that is not its own size; or null. */
        public String forges;
        /** 0.26.0 (FZ-108): only with this mod on (null: always). */
        public String mod;
        /** The cells as drawn, unturned: {x, y} from the top left. */
        public int[][] shape;
        /** Columns and rows of the shape as drawn. */
        public int w, h;

        /** The cells turned {@code rot} times by 90 degrees clockwise, from the top left of the turned shape. */
        public int[][] cells(int rot) {
            int[][] t = turned(rot);
            int[][] out = new int[t.length][];
            for (int i = 0; i < t.length; i++) out[i] = t[i].clone();
            return out;
        }

        /** 1.13.3: the four turned shapes, worked out once. */
        private final int[][][] turned = new int[4][][];

        /** The same cells without a copy: only to read. */
        int[][] turned(int rot) {
            int r = ((rot % 4) + 4) % 4;
            if (turned[r] == null) turned[r] = turn(r);
            return turned[r];
        }

        private int[][] turn(int r) {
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
        /** 0.7.0: added to the module's amount, such as 1 more embarked crew housed. */
        public float flat;
        public int minModules;
        public int minFrames;
        /** The family it lifts (touch, fleet). */
        public String family;
        /** Touch: the family it needs next to it, and how many of them. */
        public String touching;
        /** 0.8.0, fleet: only frames with this specialization count towards minFrames. */
        public String specialization;
        public int atLeast = 1;
        /** 1.1.0 (FZ-123), touch: next to the unique module with this rule ({@link Rares}) instead of a family. */
        public String touchingRule;
        /** 1.1.0 (FZ-123), touch: the module next to it must itself be next to one of this family. */
        public String through;

        /** It helps; a bad one takes something away. */
        public boolean good() {
            return bonus + flat >= 0f;
        }
    }

    /**
     * 0.7.0 (FZ-55, the author: "let's call it specializations"): a frame whose modules are all of one category is
     * specialized, and every module on it gets the bonus.
     */
    public static final class Specialization {
        public String id;
        public String name;
        public String category;
        /** 0.8.0: the bonus at each level, level 1 first. */
        public float[] levels = new float[0];
        /** What the bonus lifts, for the text: "cargo", "fabricator speed". */
        public String effect;
        /** Which modules count, for the text: "Storage modules". */
        public String desc;

        /** The bonus at a level (1 is the first), the top one past the end. */
        public float bonus(int level) {
            if (levels.length == 0 || level < 1) return 0f;
            return levels[Math.min(levels.length, level) - 1];
        }
    }

    /** A module of the starting flotilla and where it sits. */
    public static final class Placed {
        public String type;
        public int bay, x, y, rot;
    }

    /** 0.26.0 (FZ-104): where rare modules turn up: a chance, and the modules by weight. */
    public static final class Find {
        /** For one place explored or one ship destroyed. */
        public float chance;
        public final Map<String, Float> modules = new LinkedHashMap<>();
    }

    /** By source, see {@link RareFinds}: a place (research, habitat, mining, ruins_vast) or a ship's kind and size. */
    public final Map<String, Find> finds = new LinkedHashMap<>();

    /** 0.26.0 (FZ-108): takes out the module types of mods that are off. */
    public void keepMods(java.util.function.Predicate<String> on) {
        types.values().removeIf(t -> t.mod != null && !on.test(t.mod));
    }

    public final Map<String, Family> families = new LinkedHashMap<>();
    public final Map<String, Type> types = new LinkedHashMap<>();
    public final List<Synergy> synergies = new ArrayList<>();
    public final List<Specialization> specializations = new ArrayList<>();
    public int specializationMinModules = 2;
    /** 0.8.0: the share of a frame's cells other categories may take without breaking its specialization. */
    public float specializationSlack = 0.1f;
    /** 0.27.2 (FZ-110): cells of working production modules the whole fleet can run at full speed. */
    public float productionCells = 180f;
    public float cellsPerHousing;
    public float salaryShare;
    public String startFrame;
    public final List<Placed> startModules = new ArrayList<>();
    /** 0.5.0: the blueprints a new game knows. */
    public final List<String> startBlueprints = new ArrayList<>();
    /** 0.11.0: more starting frames: {model id, List of Placed}. */
    public final List<Object[]> startMoreFrames = new ArrayList<>();
    /** 0.21.8: modules a new game starts with in Your modules (built, on no frame), by type id. */
    public final List<String> startSpare = new ArrayList<>();
    /** 0.11.0 (FZ-25): what one embarked crew unit uses up a month, by commodity id (12 : 4 : 1, the author). */
    public final Map<String, Float> people = new LinkedHashMap<>();
    /**
     * 0.26.0 (FZ-107, the author: "miners need drugs because they're all addicted"): what one crew unit working in a
     * Mining Drone Bay uses a month, and the share of the mining lost with none of it.
     */
    public final Map<String, Float> minerGoods = new LinkedHashMap<>();
    public float minerShort;
    public final Map<String, Float> startStock = new LinkedHashMap<>();
    public final Map<String, Float> startMin = new LinkedHashMap<>();
    /** What a Trading Post gets for a unit, as a share of what the market would pay you. */
    public float sellShare = 0.6f;
    public float stabilityBase = 5f;
    public float stabilityMax = 10f;
    /** Stability lost while a good people use runs short, by commodity id. */
    public final Map<String, Float> shortStability = new LinkedHashMap<>();
    public final List<Category> categories = new ArrayList<>();
    /** 0.12.0 (FZ-27): production and research per point of stability above or below the base. */
    public float stabilityStep = 0.05f;
    public float mutinyChancePerDay = 0.02f;
    public float mutinyMaxChance = 0.6f;
    public float mutinyCrewLostMin = 0.1f;
    public float mutinyCrewLostMax = 0.25f;
    public int mutinyFrameAfterDays = 30;
    public float mutinyFrameChance = 0.25f;
    /** 0.20.0 (FZ-84): stability each embarked crew unit takes. */
    public float crewStability = 0.1f;
    /**
     * 0.20.1 (FZ-34 Changes, the author: "can we not cap these values for fleet support, but make diminishing returns?"):
     * up to where a fleet support effect counts in full, by effect (modules.json "supportFull"). Past it, diminishing returns.
     */
    public final Map<String, Float> supportFull = new LinkedHashMap<>();

    /**
     * 0.28.0 (FZ-116): up to where one module's bonuses count in full, as a share (modules.json "bonusFull"). Past it,
     * diminishing returns ({@code Flotilla.lift}).
     */
    public float bonusFull = Float.MAX_VALUE;

    /** 1.2.0 (FZ-125): how many modules a frame merchant sells, which, and for how much (modules.json "merchants"). */
    public float merchantPriceMult = 1.25f;
    public int merchantListings = 4;
    public int merchantPerSize = 2;
    public int merchantMost = 10;
    public final Map<Integer, String> merchantMaxSize = new LinkedHashMap<>();
    public final java.util.Set<String> merchantNever = new java.util.HashSet<>();

    /** Up to where a fleet support effect counts in full (always, when the file names none). */
    public float supportFull(String effect) {
        Float v = supportFull.get(effect);
        return v == null ? Float.MAX_VALUE : v;
    }

    /** 0.20.1: what the fleet support modules' sum gives after diminishing returns. */
    public float diminish(String effect, float raw) {
        Float full = supportFull.get(effect);
        if (full == null) return raw;
        return diminish(MAINTENANCE.equals(effect) || RECYCLE.equals(effect), full, raw);
    }

    /**
     * 0.20.1: in full up to {@code full}, smooth past it, never a wall. A bonus (sensor range, thrust, salvage) grows with
     * the log: full x (1 + ln(raw / full)), each doubling adds about 0.7 x full. A cut in percent (supplies, fuel use)
     * comes ever closer to 100 and never gets there: 100 - (100 - full)^2 / (100 - 2 full + raw), so what is left
     * shrinks like 1 / raw. Both meet the straight line at {@code full} with the same slope: no jump, and no module
     * counts more than the one before it.
     */
    public static float diminish(boolean cut, float full, float raw) {
        if (raw <= full || full <= 0f) return raw;
        if (cut) {
            float left = 100f - full;
            return 100f - left * left / (left + raw - full);
        }
        return full * (1f + (float) Math.log(raw / full));
    }

    /** 0.12.0 (FZ-67): an AI core a lab or production module can take. */
    public static final class Core {
        public String id;
        /** Multipliers: goods a production module uses and makes, a lab's research. */
        public float uses = 1f;
        public float makes = 1f;
        public float research = 1f;
        /** 1.4.0 (FZ-126): the most research a day it adds to a lab. */
        public float researchMax = Float.MAX_VALUE;
        /**
         * 0.17.0 (FZ-80): in a storage module (cargo, fuel, stores) after Spatial quantum compression: its room plus
         * {@code storageFlat}, times {@code storage}. 0 means it cannot go into storage modules.
         */
        public float storage;
        public float storageFlat;
        /** Only with this mod on (null: always). */
        public String mod;
    }

    /** 0.17.0 (FZ-80): modules that hold goods: cargo, fuel and the frames' stores. */
    public boolean isStorage(Type t) {
        Family f = t == null ? null : family(t.family);
        return f != null && (CARGO.equals(f.effect) || FUEL.equals(f.effect) || STORES.equals(f.effect));
    }

    public final List<Core> cores = new ArrayList<>();
    /** 1.4.0 (FZ-126): days of research after which an AI core in a lab burns out. */
    public int labCoreDays = 90;

    public Core core(String id) {
        if (id == null) return null;
        for (Core c : cores) if (c.id.equals(id)) return c;
        return null;
    }

    /**
     * 0.24.0 (FZ-100, Tesseract logic): the core a module's core works as: the next one up in the cores list (gamma as
     * beta, beta as alpha, alpha as Omega while the Omega core is in the list), or itself without the node.
     */
    public Core effectiveCore(String id) {
        Core c = core(id);
        if (c == null || fromzero.research.Research.bonus("coreUp") <= 0f) return c;
        int i = cores.indexOf(c);
        return i >= 0 && i + 1 < cores.size() ? cores.get(i + 1) : c;
    }

    /** 0.27.0 (FZ-110): a colony item production or gathering modules can hold (see {@link ColonyItems}). */
    public static final class ColonyItem {
        public String id;
        public final List<String> families = new ArrayList<>();
        /** Multiplies what every module of those families on the frame makes. */
        public float makes = 1f;
    }

    public final List<ColonyItem> colonyItems = new ArrayList<>();

    public ColonyItem colonyItem(String id) {
        if (id == null) return null;
        for (ColonyItem c : colonyItems) if (c.id.equals(id)) return c;
        return null;
    }

    /** Whether this is a production module. */
    public boolean produces(Type t) {
        Family f = t == null ? null : family(t.family);
        return f != null && PRODUCE.equals(f.effect);
    }

    /** 1.4.0: whether this is a lab. */
    public boolean isLab(Type t) {
        Family f = t == null ? null : family(t.family);
        return f != null && RESEARCH.equals(f.effect);
    }

    /** 0.12.0 (FZ-67): labs and production modules take an AI core. */
    public boolean takesCore(Type t) {
        if (t == null) return false;
        // 0.26.0 (FZ-104): the Nexus Relay holds a core for the modules touching it.
        if (Rares.SHARE_CORE.equals(t.rule)) return true;
        Family f = family(t.family);
        if (f != null && (RESEARCH.equals(f.effect) || PRODUCE.equals(f.effect))) return true;
        // 0.17.0 (FZ-80): storage modules once Spatial quantum compression is researched.
        return isStorage(t) && storageCoresOn();
    }

    /** 0.17.0 (FZ-80): Spatial quantum compression is done (false where no game is running). */
    public static boolean storageCoresOn() {
        try {
            return fromzero.research.Research.bonus("storageCores") > 0f;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The specialization of a category, or null. */
    public Specialization specialization(String category) {
        for (Specialization s : specializations) if (s.category.equals(category)) return s;
        return null;
    }

    public Category category(String id) {
        for (Category c : categories) if (c.id.equals(id)) return c;
        return null;
    }

    /** The category a module type shows under. */
    public String categoryOf(Type t) {
        Family f = family(t.family);
        return f == null ? null : f.category;
    }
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
                    && !HOUSING.equals(fam.effect) && !FABRICATE.equals(fam.effect) && !SENSOR.equals(fam.effect)
                    && !RESEARCH.equals(fam.effect) && !STORES.equals(fam.effect) && !TRADE.equals(fam.effect)
                    && !PRODUCE.equals(fam.effect) && !MINE.equals(fam.effect) && !SIPHON.equals(fam.effect)
                    && !NANOFORGE.equals(fam.effect) && !STABILITY.equals(fam.effect) && !MAINTENANCE.equals(fam.effect)
                    && !RECYCLE.equals(fam.effect) && !MIXTURE.equals(fam.effect) && !SALVAGE.equals(fam.effect)
                    && !RULE.equals(fam.effect) && !COLONIAL.equals(fam.effect)) {
                throw new JSONException("families[" + i + "]: unknown effect " + fam.effect);
            }
            fam.category = f.optString("category", "storage");
            if (fam.category.isEmpty()) fam.category = null;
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
            type.size = t.has("size") && !t.isNull("size") ? t.getString("size") : SMALL;
            if (sizeRank(type.size) < 0) throw new JSONException(where + ": size is small, medium, large or xl");
            type.builds = t.has("builds") && !t.isNull("builds") ? t.getString("builds") : null;
            if (type.builds != null && sizeRank(type.builds) < 0) {
                throw new JSONException(where + ": builds is small, medium, large or xl");
            }
            boolean fab = FABRICATE.equals(m.families.get(type.family).effect);
            if (fab != (type.builds != null)) throw new JSONException(where + ": a fabricator, and only a fabricator, has builds");
            if (fab && type.crew <= 0) throw new JSONException(where + ": a fabricator needs crew");
            type.cost = Requirements.parse(t.optJSONArray("cost"), where + ".cost");
            // 0.17.0 (FZ-32, FZ-75): a mining or suction module's take, and whether it also works hyperspace clouds.
            type.yield = (float) t.optDouble("yield", 1);
            type.clouds = t.optBoolean("clouds", false);
            // 0.18.0 (FZ-82): Nanoforges need crew; the XL builds cheaper.
            type.nanoforge = NANOFORGE.equals(m.families.get(type.family).effect);
            type.costMult = (float) t.optDouble("costMult", 1);
            if (type.nanoforge && type.crew <= 0) throw new JSONException(where + ": a Nanoforge needs crew");
            if (type.costMult <= 0f) throw new JSONException(where + ": costMult must be above 0");
            goods(t.optJSONObject("uses"), type.uses, where + ".uses");
            goods(t.optJSONObject("makes"), type.makes, where + ".makes");
            goods(t.optJSONObject("tools"), type.tools, where + ".tools");
            goods(t.optJSONObject("altUses"), type.altUses, where + ".altUses");
            goods(t.optJSONObject("altMakes"), type.altMakes, where + ".altMakes");
            if (type.altUses.isEmpty() != type.altMakes.isEmpty() || type.switches() && type.makes.isEmpty()) {
                throw new JSONException(where + ": altUses and altMakes go together, next to makes");
            }
            // 0.26.0 (FZ-104, FZ-108): rare modules and their rules, and modules of other mods.
            type.rare = t.optBoolean("rare", false);
            type.rule = t.has("rule") && !t.isNull("rule") ? t.getString("rule") : null;
            type.ruleText = t.has("ruleText") && !t.isNull("ruleText") ? t.getString("ruleText") : null;
            type.value = (float) t.optDouble("value", 0);
            type.mod = t.has("mod") && !t.isNull("mod") ? t.getString("mod") : null;
            type.like = t.has("like") && !t.isNull("like") ? t.getString("like") : null;
            type.likeCount = t.optInt("likeCount", 1);
            type.forges = t.has("forges") && !t.isNull("forges") ? t.getString("forges") : null;
            if (type.forges != null && (!type.nanoforge || sizeRank(type.forges) < 0)) {
                throw new JSONException(where + ": forges is a size, and only for a Nanoforge");
            }
            if (type.like != null && !type.rare) throw new JSONException(where + ": like is for rare modules");
            if (type.rule != null && !Rares.RULES.contains(type.rule)) throw new JSONException(where + ": no rule " + type.rule);
            if ((type.rule == null) != (type.ruleText == null)) throw new JSONException(where + ": rule and ruleText go together");
            if (RULE.equals(m.families.get(type.family).effect) && type.rule == null) {
                throw new JSONException(where + ": needs a rule");
            }
            if (type.rare && (type.value <= 0f || !type.cost.isEmpty())) {
                throw new JSONException(where + ": a rare module has a value and no cost");
            }
            parseShape(type, t.getJSONArray("shape"), where + ".shape");
            if (type.weight <= 0 || type.crew < 0 || type.work <= 0) throw new JSONException(where + ": bad numbers");
            if (m.types.put(type.id, type) != null) throw new JSONException(where + ": module id " + type.id + " twice");
        }
        for (Type t : m.types.values()) {
            if (t.like == null) continue;
            Type other = m.types.get(t.like);
            if (other == null || other.rare || !other.family.equals(t.family)) {
                throw new JSONException(t.id + ": like is a buildable module of its family");
            }
        }
        JSONObject finds = o.optJSONObject("finds");
        if (finds != null) {
            for (java.util.Iterator<?> it = finds.keys(); it.hasNext();) {
                String source = (String) it.next();
                JSONObject s = finds.getJSONObject(source);
                Find find = new Find();
                find.chance = (float) s.getDouble("chance");
                goods(s.getJSONObject("modules"), find.modules, "finds." + source + ".modules");
                for (String id : find.modules.keySet()) {
                    Type t = m.types.get(id);
                    if (t == null || !t.rare) throw new JSONException("finds." + source + ": no rare module " + id);
                }
                m.finds.put(source, find);
            }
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
            y.bonus = (float) s.optDouble("bonus", 0);
            y.flat = (float) s.optDouble("flat", 0);
            y.minModules = s.optInt("minModules", 0);
            y.minFrames = s.optInt("minFrames", 0);
            y.family = s.has("family") && !s.isNull("family") ? s.getString("family") : null;
            y.touching = s.has("touching") && !s.isNull("touching") ? s.getString("touching") : null;
            y.specialization = s.has("specialization") && !s.isNull("specialization") ? s.getString("specialization") : null;
            y.atLeast = Math.max(1, s.optInt("atLeast", 1));
            y.touchingRule = s.has("touchingRule") && !s.isNull("touchingRule") ? s.getString("touchingRule") : null;
            y.through = s.has("through") && !s.isNull("through") ? s.getString("through") : null;
            if (!y.desc.contains("{n}")) throw new JSONException(where + ": desc needs {n} for what it gives");
            if (SET.equals(y.scope)) {
                if (y.minModules < 1) throw new JSONException(where + ": a set synergy needs minModules");
            } else if (TOUCH.equals(y.scope)) {
                if (y.family == null || !m.families.containsKey(y.family)) {
                    throw new JSONException(where + ": a touch synergy needs a family");
                }
                if (y.touchingRule != null ? y.touching != null || !Rares.RULES.contains(y.touchingRule)
                        : y.touching == null || !m.families.containsKey(y.touching)) {
                    throw new JSONException(where + ": a touch synergy needs a touching family or a touchingRule");
                }
                if (y.through != null && !m.families.containsKey(y.through)) {
                    throw new JSONException(where + ": no family " + y.through);
                }
            } else if (ALONE.equals(y.scope)) {
                if (y.family == null || !m.families.containsKey(y.family)) {
                    throw new JSONException(where + ": an alone synergy needs a family");
                }
            } else if (FLEET.equals(y.scope)) {
                if (y.family == null || !m.families.containsKey(y.family)) {
                    throw new JSONException(where + ": a fleet synergy needs a family");
                }
            } else {
                throw new JSONException(where + ": scope must be set, touch, alone or fleet");
            }
            m.synergies.add(y);
        }
        m.specializationMinModules = Math.max(1, o.optInt("specializationMinModules", 2));
        m.specializationSlack = (float) Math.max(0.0, o.optDouble("specializationSlack", 0.1));
        m.productionCells = (float) o.optDouble("productionCells", 180);
        if (m.productionCells <= 0) throw new JSONException("productionCells: above 0");
        JSONArray specs = o.optJSONArray("specializations");
        if (specs != null) {
            for (int i = 0; i < specs.length(); i++) {
                JSONObject s = specs.getJSONObject(i);
                Specialization sp = new Specialization();
                sp.id = s.getString("id");
                sp.name = s.getString("name");
                sp.category = s.getString("category");
                JSONArray lv = s.getJSONArray("levels");
                sp.levels = new float[lv.length()];
                for (int k = 0; k < lv.length(); k++) sp.levels[k] = (float) lv.getDouble(k);
                if (sp.levels.length == 0) throw new JSONException("specialization " + sp.id + ": no levels");
                sp.effect = s.getString("effect");
                sp.desc = s.getString("desc");
                m.specializations.add(sp);
            }
        }
        m.cellsPerHousing = (float) o.getDouble("cellsPerHousing");
        if (m.cellsPerHousing < 0f) throw new JSONException("cellsPerHousing: 0 (frames house nobody) or more");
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
        // 0.11.0 (the author: "build a second starting frame as well, and just have defaulted ... a trading post on it"):
        // more frames with their modules.
        JSONArray extra = start.optJSONArray("moreFrames");
        if (extra != null) {
            for (int i = 0; i < extra.length(); i++) {
                JSONObject ef = extra.getJSONObject(i);
                String model = ef.getString("frame");
                if (frameModels != null && !frameModels.contains(model)) {
                    throw new JSONException("start.moreFrames[" + i + "]: no frame model " + model);
                }
                List<Placed> list = new ArrayList<>();
                JSONArray onIt = ef.getJSONArray("modules");
                for (int k = 0; k < onIt.length(); k++) {
                    JSONObject p = onIt.getJSONObject(k);
                    Placed pl = new Placed();
                    pl.type = p.getString("module");
                    if (!m.types.containsKey(pl.type)) {
                        throw new JSONException("start.moreFrames[" + i + "]: no module " + pl.type);
                    }
                    pl.bay = p.getInt("bay");
                    pl.x = p.getInt("x");
                    pl.y = p.getInt("y");
                    pl.rot = p.optInt("rot", 0);
                    list.add(pl);
                }
                m.startMoreFrames.add(new Object[] {model, list});
            }
        }
        JSONArray spare = start.optJSONArray("stock");
        if (spare != null) {
            for (int i = 0; i < spare.length(); i++) {
                String id = spare.getString(i);
                if (!m.types.containsKey(id)) throw new JSONException("start.stock[" + i + "]: no module " + id);
                m.startSpare.add(id);
            }
        }
        // 0.11.0 (FZ-25): what people use up, trading, and the stores at the start.
        JSONObject stores = o.optJSONObject("stores");
        if (stores != null) {
            goods(stores.optJSONObject("people"), m.people, "stores.people");
            // 0.26.0 (FZ-107): the miners' drugs.
            goods(stores.optJSONObject("miners"), m.minerGoods, "stores.miners");
            m.minerShort = (float) stores.optDouble("minersShort", 0);
            goods(stores.optJSONObject("startStock"), m.startStock, "stores.startStock");
            goods(stores.optJSONObject("startMin"), m.startMin, "stores.startMin");
            m.sellShare = (float) stores.optDouble("sellShare", 0.6);
            m.stabilityBase = (float) stores.optDouble("stabilityBase", 5);
            m.stabilityMax = (float) stores.optDouble("stabilityMax", 10);
            goods(stores.optJSONObject("shortStability"), m.shortStability, "stores.shortStability");
            // 0.12.0 (FZ-27): what stability does, and mutinies at 0.
            m.stabilityStep = (float) stores.optDouble("stabilityStep", 0.05);
            m.crewStability = (float) stores.optDouble("crewStability", m.crewStability);
            if (m.crewStability < 0) throw new JSONException("stores.crewStability: 0 or more");
            JSONObject mu = stores.optJSONObject("mutiny");
            if (mu != null) {
                m.mutinyChancePerDay = (float) mu.optDouble("chancePerDay", m.mutinyChancePerDay);
                m.mutinyMaxChance = (float) mu.optDouble("maxChance", m.mutinyMaxChance);
                JSONArray lost = mu.optJSONArray("crewLost");
                if (lost != null) {
                    m.mutinyCrewLostMin = (float) lost.getDouble(0);
                    m.mutinyCrewLostMax = (float) lost.getDouble(1);
                    if (m.mutinyCrewLostMin < 0 || m.mutinyCrewLostMax < m.mutinyCrewLostMin || m.mutinyCrewLostMax > 1) {
                        throw new JSONException("stores.mutiny.crewLost: two shares from 0 to 1, the first the smaller");
                    }
                }
                m.mutinyFrameAfterDays = mu.optInt("frameAfterDays", m.mutinyFrameAfterDays);
                m.mutinyFrameChance = (float) mu.optDouble("frameChance", m.mutinyFrameChance);
            }
        }
        // 0.20.1 (FZ-34 Changes): where each fleet support effect stops counting in full.
        if (o.has("bonusFull")) m.bonusFull = (float) o.getDouble("bonusFull");
        if (m.bonusFull <= 0f) throw new JSONException("bonusFull: above 0");
        // 1.2.0 (FZ-125): the modules frame merchants sell.
        JSONObject mer = o.getJSONObject("merchants");
        m.merchantPriceMult = (float) mer.getDouble("priceMult");
        if (m.merchantPriceMult <= 0f) throw new JSONException("merchants.priceMult: above 0");
        m.merchantListings = mer.getInt("listings");
        m.merchantPerSize = mer.getInt("perSize");
        m.merchantMost = mer.getInt("most");
        JSONObject bySize = mer.getJSONObject("maxSize");
        for (java.util.Iterator<?> it = bySize.keys(); it.hasNext();) {
            String k = (String) it.next();
            if (sizeRank(bySize.getString(k)) < 0) throw new JSONException("merchants.maxSize: small, medium, large or xl");
            m.merchantMaxSize.put(Integer.parseInt(k), bySize.getString(k));
        }
        JSONArray noFamilies = mer.getJSONArray("neverFamilies");
        for (int i = 0; i < noFamilies.length(); i++) {
            if (!m.families.containsKey(noFamilies.getString(i))) {
                throw new JSONException("merchants.neverFamilies: no family " + noFamilies.getString(i));
            }
            for (Type t : m.types.values()) if (t.family.equals(noFamilies.getString(i))) m.merchantNever.add(t.id);
        }
        JSONArray no = mer.getJSONArray("never");
        for (int i = 0; i < no.length(); i++) {
            if (!m.types.containsKey(no.getString(i))) throw new JSONException("merchants.never: no module " + no.getString(i));
            m.merchantNever.add(no.getString(i));
        }
        JSONObject sup = o.optJSONObject("supportFull");
        if (sup != null) {
            java.util.Iterator<?> keys = sup.keys();
            while (keys.hasNext()) {
                String k = (String) keys.next();
                if (!SENSOR.equals(k) && !MAINTENANCE.equals(k) && !RECYCLE.equals(k) && !MIXTURE.equals(k)
                        && !SALVAGE.equals(k)) {
                    throw new JSONException("supportFull." + k + ": not a fleet support effect");
                }
                float v = (float) sup.getDouble(k);
                if (v <= 0) throw new JSONException("supportFull." + k + ": above 0");
                if ((MAINTENANCE.equals(k) || RECYCLE.equals(k)) && v > 90) {
                    throw new JSONException("supportFull." + k + ": at most 90 (percent less)");
                }
                m.supportFull.put(k, v);
            }
        }
        // 0.17.0 (FZ-32, FZ-75): mining and suction.
        JSONObject ex = o.optJSONObject("extraction");
        if (ex != null) {
            Extract e = m.extract;
            e.range = (float) ex.optDouble("range", e.range);
            e.planetDays = (float) ex.optDouble("planetDays", e.planetDays);
            e.beltDays = (float) ex.optDouble("beltDays", e.beltDays);
            e.nebulaDays = (float) ex.optDouble("nebulaDays", e.nebulaDays);
            e.cloudDays = (float) ex.optDouble("cloudDays", e.cloudDays);
            goods(ex.optJSONObject("ore"), e.ore, "extraction.ore");
            goods(ex.optJSONObject("rareOre"), e.rareOre, "extraction.rareOre");
            goods(ex.optJSONObject("volatiles"), e.volatiles, "extraction.volatiles");
            goods(ex.optJSONObject("belt"), e.belt, "extraction.belt");
            goods(ex.optJSONObject("field"), e.field, "extraction.field");
            e.gasGiant = (float) ex.optDouble("gasGiant", 0);
            e.nebula = (float) ex.optDouble("nebula", 0);
            e.clouds = (float) ex.optDouble("clouds", 0);
            goods(ex.optJSONObject("abyss"), e.abyss, "extraction.abyss");
            e.abyssDays = (float) ex.optDouble("abyssDays", e.abyssDays);
            goods(ex.optJSONObject("most"), e.most, "extraction.most");
            if (e.range < 0 || e.planetDays <= 0 || e.beltDays <= 0 || e.nebulaDays <= 0 || e.cloudDays <= 0
                    || e.abyssDays <= 0) {
                throw new JSONException("extraction: range 0 or more, rest days above 0");
            }
        }
        m.labCoreDays = o.optInt("labCoreDays", m.labCoreDays);
        if (m.labCoreDays < 1) throw new JSONException("labCoreDays must be 1 or more");
        // 0.12.0 (FZ-67): AI cores in labs and production modules.
        JSONArray cores = o.optJSONArray("cores");
        if (cores != null) {
            for (int i = 0; i < cores.length(); i++) {
                JSONObject c = cores.getJSONObject(i);
                Core core = new Core();
                core.id = c.getString("id");
                core.uses = (float) c.optDouble("uses", 1);
                core.makes = (float) c.optDouble("makes", 1);
                core.research = (float) c.optDouble("research", 1);
                core.researchMax = (float) c.optDouble("researchMax", Float.MAX_VALUE);
                core.storage = (float) c.optDouble("storage", 0);
                core.storageFlat = (float) c.optDouble("storageFlat", 0);
                core.mod = c.isNull("mod") ? null : c.optString("mod", null);
                if (core.uses < 0 || core.makes < 0 || core.research < 0 || core.researchMax < 0) {
                    throw new JSONException("cores[" + i + "]: uses, makes, research and researchMax must be 0 or more");
                }
                m.cores.add(core);
            }
        }
        JSONArray items = o.optJSONArray("colonyItems");
        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                JSONObject c = items.getJSONObject(i);
                ColonyItem item = new ColonyItem();
                item.id = c.getString("id");
                item.makes = (float) c.getDouble("makes");
                JSONArray kinds = c.getJSONArray("families");
                for (int k = 0; k < kinds.length(); k++) {
                    if (!m.families.containsKey(kinds.getString(k))) {
                        throw new JSONException("colonyItems[" + i + "]: no family " + kinds.getString(k));
                    }
                    item.families.add(kinds.getString(k));
                }
                if (item.makes < 1f) throw new JSONException("colonyItems[" + i + "]: makes must be 1 or more");
                m.colonyItems.add(item);
            }
        }
        m.startEmbarked = start.getInt("embarked");
        JSONArray bps = start.getJSONArray("blueprints");
        for (int i = 0; i < bps.length(); i++) {
            String id = bps.getString(i);
            if (!m.types.containsKey(id)) throw new JSONException("start.blueprints: no module " + id);
            m.startBlueprints.add(id);
        }
        JSONArray cats = o.getJSONArray("categories");
        for (int i = 0; i < cats.length(); i++) {
            JSONObject c = cats.getJSONObject(i);
            Category cat = new Category();
            cat.id = c.getString("id");
            cat.name = c.getString("name");
            cat.icon = c.getString("icon");
            m.categories.add(cat);
        }
        for (Family f : m.families.values()) {
            // 0.26.0 (FZ-104): the rare rule modules show under no category and count for no set bonus.
            if (f.category == null && RULE.equals(f.effect)) continue;
            if (m.category(f.category) == null) throw new JSONException("family " + f.id + ": no category " + f.category);
        }
        for (Specialization sp : m.specializations) {
            if (m.category(sp.category) == null) {
                throw new JSONException("specialization " + sp.id + ": no category " + sp.category);
            }
        }
        return m;
    }

    private static void goods(JSONObject o, Map<String, Float> into, String where) throws JSONException {
        if (o == null) return;
        for (java.util.Iterator<?> it = o.keys(); it.hasNext(); ) {
            String id = (String) it.next();
            float v = (float) o.getDouble(id);
            if (v < 0f) throw new JSONException(where + "." + id + ": below 0");
            into.put(id, v);
        }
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
