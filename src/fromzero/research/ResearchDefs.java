package fromzero.research;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import fromzero.req.Requirements;

/**
 * 0.10.0 (FZ-36 to FZ-39): data/config/from_zero/research.json, the research tree: rings (tech tiers) with their gates,
 * branches, and nodes with their cost and effects. A broken file stops the game at startup with the reason.
 */
public final class ResearchDefs {

    public static final String PATH = "data/config/from_zero/research.json";

    /** Bonus stats a node can raise. */
    public static final Set<String> STATS = new HashSet<>(Arrays.asList("thrust", "crewPay", "profile",
            "supplies", "modules", "research", "fabricate", "orderWeight", "burn",
            // 0.22.0: the frame limit (+1 frame each) and the fleet's stability.
            "frames", "stability",
            // 0.14.0 (FZ-26): Trading Posts' monthly amount, the tariff the stores pay when they buy, their sale price.
            "tradeCap", "buyTariff", "sellShare",
            // 0.17.0 (FZ-79): furniture power added up (+25%, +25%, +50%, ...); (FZ-80) storage modules may take AI cores.
            "cabinPower", "storageCores",
            // 0.18.0 (FZ-82): above 0, the Production page is open.
            "production",
            // 0.24.0 (FZ-100, research.Perks): build refund share, courier range in light-years, Silent hulls, Silent
            // drive, Grown modules (a share a month), Abyssal siphons, food and domestic goods share, Black holds, Ghost
            // brokers, Phase holds, Tesseract logic, build and order speed (2: three times as fast).
            "buildRefund", "remoteTrade", "silentHulls", "silentDrive", "grown", "abyss", "rations", "blackHolds",
            "hostileTrade", "phaseHolds", "coreUp", "buildSpeed",
            // 0.25.0 (FZ-101): Field refits, Drone-assisted crews, Overflow holds (share of capacity), Officer school,
            // Autonomous decks, Machine discipline, Core recovery, Parallel scheduling (share), Twin assembly, Scrap
            // converters, Harvester swarms (share of rest days cut), Fabricator feedback (share), Swarm sentries.
            "fieldRefits", "droneCrews", "overflow", "officerSchool", "autonomous", "discipline", "coreRecovery",
            "parallel", "twinAssembly", "scrapConvert", "harvest", "forgeFeedback", "sentries",
            // 0.27.0 (FZ-110), production modules: Two shifts (share), Closed loops (share of the goods used), Production
            // lines (share for each other one on the frame), Replicator works (Works levels), Substrate hands, Fractal
            // works; Colony item sockets.
            "works", "worksUses", "worksLines", "worksLevel", "worksCrew", "worksTwice", "colonyItems",
            // 1.1.0 (FZ-123): Handshake protocol and Symbiosis (share more from good synergies; over corners too).
            "synergies", "corners",
            // 1.14.0 (FZ-155): days more an AI core lasts in a lab, and forever.
            "labCoreDays", "labCoresLast"));

    /** One way to open a ring: study an item (used up) or a weapon with a tag. */
    public static final class Study {
        public String item;
        public String weaponTag;
        /** For a weapon tag: what the player reads, such as "an Omega weapon". */
        public String name;
        /** 0.17.0: how many it uses up. */
        public int amount = 1;
        /** 0.17.0 (FZ-79): a commodity (such as alpha_core) instead of a special item. */
        public String commodity;
    }

    /** 1.1.0 (FZ-124): goods put into a ring bit by bit until it opens. */
    public static final class Stock {
        public String commodity;
        public int amount;
    }

    public static final class Ring {
        public String id;
        public String name;
        public Color color;
        public int index;
        /** Points a study takes. */
        public float points;
        /** What must be true first (a feat), or none. */
        public Requirements feat = Requirements.NONE;
        public final List<Study> studies = new ArrayList<>();
        /** 1.1.0 (FZ-124): what opens it instead of a study, or null. */
        public Stock stock;
        /** 0.11.1 (FZ-37): what to do, shown in place of the gate while the ring is hidden. */
        public String hint = "";
        /** 0.17.0 (FZ-79): the feat or a study opens it (otherwise the feat and a study). */
        public boolean either;

        public boolean needsStudy() {
            return !studies.isEmpty();
        }
    }

    public static final class Branch {
        public String id;
        public String name;
        public int index;
    }

    public static final class Effect {
        public final List<String> frames = new ArrayList<>();
        public final List<String> blueprints = new ArrayList<>();
        public int cabinTier;
        public int cabinSlots;
        public String bonus;
        public float amount;
        /** 0.12.0 (FZ-67): an AI core (commodity id) production modules may take from now on (1.4.0: labs always). */
        public String core;
        /** 0.13.0 (FZ-46): fittings (fittings.json ids) frames may take from now on. */
        public final List<String> fittings = new ArrayList<>();
        /**
         * 0.19.3 (FZ-94, the author: "research that reduces/improves previous frames retroactively"): {@code steps} grades
         * on the frame property {@code grade} for every frame up to tier {@code maxTier}, frames already owned too.
         */
        public String grade;
        public int steps;
        public int maxTier;
        /** 1.14.0 (FZ-153): the grade only on frames with a captain. */
        public boolean captain;
    }

    /** The frame properties a research effect may shift (frames.json properties). */
    static final Set<String> GRADES = new HashSet<>(Arrays.asList(fromzero.frames.Catalog.WEIGHT,
            fromzero.frames.Catalog.FUEL, fromzero.frames.Catalog.STEALTH, fromzero.frames.Catalog.MAINTENANCE,
            fromzero.frames.Catalog.ENGINES));

    public static final class Node {
        public String id;
        public String name;
        public String desc;
        public String branch;
        public String ring;
        public float points;
        public Requirements cost = Requirements.NONE;

        /** 1.10.0 (FZ-140): the goods it takes now, with the rules of Rule Book - Renewed on them. */
        public Requirements cost() {
            return fromzero.RuleHooks.scaled(cost, fromzero.RuleHooks.researchGoods(), true);
        }

        public final List<String> needs = new ArrayList<>();
        public final List<Effect> effects = new ArrayList<>();
        /** 0.12.0: the node exists only with this mod on (null: always). */
        public String mod;
        /** 0.17.0 (FZ-79, the author: "Can we make some lore for all our research?"). */
        public String lore = "";
        /** 0.21.8 (the author: "the raft and crate research should be researched by default"): done in a new game. */
        public boolean startDone;
        /**
         * 0.17.0 (FZ-79, the author: "keep research that is similar on the same line"): the row inside its branch, the
         * same row in every ring for one line of research.
         */
        public int line = -1;
    }

    /** 0.17.0: rows in a branch: one more than its highest line. */
    public int lines(String branch) {
        int most = 0;
        for (Node n : nodes.values()) if (n.branch.equals(branch)) most = Math.max(most, n.line + 1);
        return Math.max(1, most);
    }

    /** 0.12.0: takes out the nodes whose mod is not on (and anything that needs them). */
    public void keepMods(java.util.function.Predicate<String> enabled) {
        boolean removed = true;
        while (removed) {
            removed = false;
            for (java.util.Iterator<Node> it = nodes.values().iterator(); it.hasNext();) {
                Node n = it.next();
                boolean gone = n.mod != null && !enabled.test(n.mod);
                for (String need : n.needs) if (!nodes.containsKey(need)) gone = true;
                if (gone) {
                    it.remove();
                    removed = true;
                }
            }
        }
    }

    public final List<Ring> rings = new ArrayList<>();
    public final List<Branch> branches = new ArrayList<>();
    public final Map<String, Node> nodes = new LinkedHashMap<>();

    public Ring ring(String id) {
        for (Ring r : rings) if (r.id.equals(id)) return r;
        return null;
    }

    public Branch branch(String id) {
        for (Branch b : branches) if (b.id.equals(id)) return b;
        return null;
    }

    private List<Node> gradeNodes;

    /** The few nodes that change a frame's grades: looked at for every grade of every frame. */
    public List<Node> gradeNodes() {
        if (gradeNodes == null) {
            List<Node> out = new ArrayList<>();
            for (Node n : nodes.values()) for (Effect e : n.effects) if (e.grade != null && !out.contains(n)) out.add(n);
            gradeNodes = out;
        }
        return gradeNodes;
    }

    public Node node(String id) {
        return id == null ? null : nodes.get(id);
    }

    /** The nodes of one ring and branch, in file order. */
    public List<Node> at(String ring, String branch) {
        List<Node> out = new ArrayList<>();
        for (Node n : nodes.values()) if (n.ring.equals(ring) && n.branch.equals(branch)) out.add(n);
        return out;
    }

    private static ResearchDefs current = new ResearchDefs();

    public static ResearchDefs get() {
        return current;
    }

    public static void set(ResearchDefs defs) {
        current = defs;
    }

    /**
     * Reads the file. {@code models} and {@code modules} are the known frame models and module types, so a node that
     * unlocks one that does not exist is refused.
     */
    public static ResearchDefs parse(JSONObject o, Set<String> models, Set<String> modules) throws JSONException {
        ResearchDefs d = new ResearchDefs();
        JSONArray rings = o.getJSONArray("rings");
        for (int i = 0; i < rings.length(); i++) {
            JSONObject r = rings.getJSONObject(i);
            String where = "research.json rings[" + i + "]";
            Ring ring = new Ring();
            ring.id = r.getString("id");
            ring.name = r.getString("name");
            ring.index = i;
            JSONArray c = r.getJSONArray("color");
            ring.color = new Color(c.getInt(0), c.getInt(1), c.getInt(2));
            ring.points = (float) r.optDouble("points", 0);
            ring.hint = r.isNull("hint") ? "" : r.optString("hint", "");
            // 0.17.0 (FZ-79, the author: "Remnant: Destroy 3 remnant capital ships OR study 3 alpha cores"): the feat or a
            // study opens it, not both.
            ring.either = r.optBoolean("either", false);
            if (r.has("feat") && !r.isNull("feat")) {
                JSONArray one = new JSONArray();
                one.put(r.getJSONObject("feat"));
                ring.feat = Requirements.parse(one, where + ".feat");
            }
            JSONArray studies = r.optJSONArray("studies");
            if (studies != null) {
                for (int k = 0; k < studies.length(); k++) {
                    JSONObject s = studies.getJSONObject(k);
                    Study st = new Study();
                    st.item = s.has("item") && !s.isNull("item") ? s.getString("item") : null;
                    st.weaponTag = s.has("weaponTag") && !s.isNull("weaponTag") ? s.getString("weaponTag") : null;
                    st.commodity = s.has("commodity") && !s.isNull("commodity") ? s.getString("commodity") : null;
                    st.name = s.has("name") && !s.isNull("name") ? s.getString("name") : null;
                    int kinds = (st.item != null ? 1 : 0) + (st.weaponTag != null ? 1 : 0) + (st.commodity != null ? 1 : 0);
                    if (kinds != 1) throw new JSONException(where + ".studies[" + k + "]: one of item, weaponTag, commodity");
                    // 0.17.0 (FZ-79): a study may use up several items (Remnant: 3 Alpha cores).
                    st.amount = Math.max(1, s.optInt("amount", 1));
                    if (st.weaponTag != null && st.name == null) throw new JSONException(where + ": a weaponTag needs a name");
                    ring.studies.add(st);
                }
            }
            JSONObject stock = r.optJSONObject("stock");
            if (stock != null) {
                ring.stock = new Stock();
                ring.stock.commodity = stock.getString("commodity");
                ring.stock.amount = stock.getInt("amount");
                if (ring.stock.amount <= 0) throw new JSONException(where + ".stock: amount must be above 0");
                if (!ring.needsStudy()) throw new JSONException(where + ".stock: only next to a study");
            }
            if (ring.needsStudy() && ring.points <= 0) throw new JSONException(where + ": a study needs points");
            if (i == 0 && (ring.needsStudy() || !ring.feat.isEmpty())) throw new JSONException(where + ": the first ring is open");
            if (d.ring(ring.id) != null) throw new JSONException(where + ": ring id " + ring.id + " twice");
            d.rings.add(ring);
        }
        JSONArray branches = o.getJSONArray("branches");
        for (int i = 0; i < branches.length(); i++) {
            JSONObject b = branches.getJSONObject(i);
            Branch br = new Branch();
            br.id = b.getString("id");
            br.name = b.getString("name");
            br.index = i;
            d.branches.add(br);
        }
        JSONArray nodes = o.getJSONArray("nodes");
        for (int i = 0; i < nodes.length(); i++) {
            JSONObject n = nodes.getJSONObject(i);
            String where = "research.json nodes[" + i + "]";
            Node node = new Node();
            node.id = n.getString("id");
            node.name = n.getString("name");
            // 0.17.0 (FZ-79): what a node unlocks is written from its effects ("Unlock: ..."); desc says the rest.
            node.desc = n.optString("desc", "");
            node.lore = n.optString("lore", "");
            node.startDone = n.optBoolean("startDone", false);
            node.line = n.optInt("line", -1);
            node.branch = n.getString("branch");
            node.ring = n.getString("ring");
            node.points = (float) n.getDouble("points");
            node.mod = n.isNull("mod") ? null : n.optString("mod", null);
            if (d.branch(node.branch) == null) throw new JSONException(where + ": no branch " + node.branch);
            if (d.ring(node.ring) == null) throw new JSONException(where + ": no ring " + node.ring);
            if (node.points <= 0) throw new JSONException(where + ": points must be above 0");
            node.cost = Requirements.parse(n.optJSONArray("cost"), where + ".cost");
            JSONArray needs = n.optJSONArray("needs");
            if (needs != null) for (int k = 0; k < needs.length(); k++) node.needs.add(needs.getString(k));
            JSONArray effects = n.getJSONArray("effects");
            for (int k = 0; k < effects.length(); k++) {
                JSONObject e = effects.getJSONObject(k);
                Effect ef = new Effect();
                JSONArray fr = e.optJSONArray("frames");
                if (fr != null) {
                    for (int j = 0; j < fr.length(); j++) {
                        String m = fr.getString(j);
                        if (!models.contains(m)) throw new JSONException(where + ": no frame model " + m);
                        ef.frames.add(m);
                    }
                }
                JSONArray bp = e.optJSONArray("blueprints");
                if (bp != null) {
                    for (int j = 0; j < bp.length(); j++) {
                        String m = bp.getString(j);
                        if (!modules.contains(m)) throw new JSONException(where + ": no module " + m);
                        ef.blueprints.add(m);
                    }
                }
                ef.cabinTier = e.optInt("cabinTier", 0);
                ef.cabinSlots = e.optInt("cabinSlots", 0);
                if (e.has("bonus") && !e.isNull("bonus")) {
                    ef.bonus = e.getString("bonus");
                    if (!STATS.contains(ef.bonus)) throw new JSONException(where + ": no bonus stat " + ef.bonus);
                    ef.amount = (float) e.getDouble("amount");
                }
                ef.core = e.isNull("core") ? null : e.optString("core", null);
                JSONArray ft = e.optJSONArray("fittings");
                if (ft != null) for (int j = 0; j < ft.length(); j++) ef.fittings.add(ft.getString(j));
                if (e.has("grade")) {
                    ef.grade = e.getString("grade");
                    if (!GRADES.contains(ef.grade)) throw new JSONException(where + ": no frame property " + ef.grade);
                    ef.steps = e.getInt("steps");
                    ef.maxTier = e.getInt("maxTier");
                    ef.captain = e.optBoolean("captain", false);
                    if (ef.steps == 0) throw new JSONException(where + ": grade " + ef.grade + " needs steps");
                    if (ef.maxTier < 1) throw new JSONException(where + ": grade " + ef.grade + " needs maxTier 1 or more");
                }
                if (ef.frames.isEmpty() && ef.blueprints.isEmpty() && ef.cabinTier == 0 && ef.cabinSlots == 0
                        && ef.bonus == null && ef.core == null && ef.fittings.isEmpty() && ef.grade == null) {
                    throw new JSONException(where + ".effects[" + k + "]: does nothing");
                }
                node.effects.add(ef);
            }
            if (d.nodes.put(node.id, node) != null) throw new JSONException(where + ": node id " + node.id + " twice");
        }
        // Every node it needs exists, in the same ring or an earlier one.
        for (Node node : d.nodes.values()) {
            for (String need : node.needs) {
                Node n = d.node(need);
                if (n == null) throw new JSONException("research.json node " + node.id + ": needs " + need + ", no such node");
                if (d.ring(n.ring).index > d.ring(node.ring).index) {
                    throw new JSONException("research.json node " + node.id + ": needs " + need + " from a later ring");
                }
            }
        }
        // 0.17.0 (FZ-79): a node without a line takes the first free row of its cell; two nodes never share a row in one
        // cell.
        for (Ring r : d.rings) {
            for (Branch b : d.branches) {
                java.util.Set<Integer> taken = new java.util.HashSet<>();
                List<Node> cell = d.at(r.id, b.id);
                for (Node n : cell) {
                    if (n.line < 0) continue;
                    if (!taken.add(n.line)) {
                        throw new JSONException("research.json: two nodes on line " + n.line + " in " + r.id + ", " + b.id);
                    }
                }
                int next = 0;
                for (Node n : cell) {
                    if (n.line >= 0) continue;
                    while (taken.contains(next)) next++;
                    n.line = next;
                    taken.add(next);
                }
            }
        }
        return d;
    }
}
