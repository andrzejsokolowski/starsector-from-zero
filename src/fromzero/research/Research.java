package fromzero.research;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import com.fs.starfarer.api.util.Misc;

import fromzero.State;
import fromzero.flotilla.Flotilla;
import fromzero.frames.Frames;
import fromzero.req.GamePlayer;
import fromzero.req.Player;

/**
 * 0.10.0 (FZ-36, FZ-38): research. Labs earn points every day; the first entry of the queue gets them. A node's cost is
 * paid when it is queued, a study's item is taken then; both come back if the entry is cancelled before any progress.
 * Finished nodes unlock blueprints and frame models, raise the cabin, and lift stats ({@link #bonus}).
 */
public final class Research {

    private Research() {
    }

    /** For the runtime check, which has no sector: the nodes it pretends are done. */
    public static List<String> testDone;

    private static List<String> done() {
        if (testDone != null) return testDone;
        if (Global.getSector() == null) return Collections.emptyList();
        return State.get().researched();
    }

    private static List<String> cachedFor;
    private static int cachedSize = -1;
    private static Map<String, Float> cached = new HashMap<>();

    /** What every finished node adds to a stat (see {@link ResearchDefs#STATS}). */
    public static float bonus(String stat) {
        List<String> d = done();
        if (d != cachedFor || d.size() != cachedSize) {
            Map<String, Float> sums = new HashMap<>();
            for (String id : d) {
                ResearchDefs.Node n = ResearchDefs.get().node(id);
                if (n == null) continue;
                for (ResearchDefs.Effect e : n.effects) {
                    if (e.bonus != null) sums.merge(e.bonus, e.amount, Float::sum);
                }
            }
            cached = sums;
            cachedFor = d;
            cachedSize = d.size();
        }
        Float v = cached.get(stat);
        return v == null ? 0f : v;
    }

    /**
     * 0.19.3 (FZ-94): grade steps finished nodes give a property on frames of this model's tier (Threat camouflage:
     * Stealth +4 up to tier II). Read live, so frames already owned get them too.
     */
    public static int gradeSteps(fromzero.frames.Catalog.Model m, String property) {
        return gradeSteps(m, property, false);
    }

    /** 1.14.0 (FZ-153): the steps only frames with a captain get. */
    public static int captainSteps(fromzero.frames.Catalog.Model m, String property) {
        return gradeSteps(m, property, true);
    }

    private static int gradeSteps(fromzero.frames.Catalog.Model m, String property, boolean captain) {
        if (m == null) return 0;
        List<String> d = done();
        if (d.isEmpty()) return 0;
        int steps = 0;
        for (ResearchDefs.Node n : ResearchDefs.get().gradeNodes()) {
            if (!d.contains(n.id)) continue;
            for (ResearchDefs.Effect e : n.effects) {
                if (property.equals(e.grade) && e.captain == captain && m.tier <= e.maxTier) steps += e.steps;
            }
        }
        return steps;
    }

    /** Stands in for the save's queue in the runtime check. */
    public static List<ResearchJob> testQueue;

    public static int doneCount() {
        return done().size();
    }

    public static boolean isDone(String nodeId) {
        return done().contains(nodeId);
    }

    /** 0.12.0 (FZ-67): production modules may take this AI core once a finished node names it (1.4.0: labs always). */
    public static boolean coreAllowed(String coreId) {
        if (coreId == null) return false;
        for (String id : done()) {
            ResearchDefs.Node n = ResearchDefs.get().node(id);
            if (n == null) continue;
            for (ResearchDefs.Effect e : n.effects) if (coreId.equals(e.core)) return true;
        }
        return false;
    }

    /** 0.12.0: the node that allows an AI core, or null. */
    public static ResearchDefs.Node coreNode(String coreId) {
        for (ResearchDefs.Node n : ResearchDefs.get().nodes.values()) {
            for (ResearchDefs.Effect e : n.effects) if (coreId.equals(e.core)) return n;
        }
        return null;
    }

    /** 0.13.0 (FZ-46): a fitting no node names is known from the start; else a finished node must name it. */
    public static boolean fittingAllowed(String fittingId) {
        if (fittingNode(fittingId) == null) return true;
        for (String id : done()) {
            ResearchDefs.Node n = ResearchDefs.get().node(id);
            if (n == null) continue;
            for (ResearchDefs.Effect e : n.effects) if (e.fittings.contains(fittingId)) return true;
        }
        return false;
    }

    /** 0.23.0: the node that unlocks a frame model ("Tier N frames"), or null. */
    public static ResearchDefs.Node frameNode(String modelId) {
        for (ResearchDefs.Node n : ResearchDefs.get().nodes.values()) {
            for (ResearchDefs.Effect e : n.effects) if (e.frames.contains(modelId)) return n;
        }
        return null;
    }

    /** The node that names a fitting, or null. */
    public static ResearchDefs.Node fittingNode(String fittingId) {
        for (ResearchDefs.Node n : ResearchDefs.get().nodes.values()) {
            for (ResearchDefs.Effect e : n.effects) if (e.fittings.contains(fittingId)) return n;
        }
        return null;
    }

    public static List<ResearchJob> queue() {
        return testQueue != null ? testQueue : State.get().researchQueue();
    }

    /** The queue entry for a node or a ring's study, or null. */
    public static ResearchJob queued(String kind, String id) {
        for (ResearchJob j : queue()) if (j.kind.equals(kind) && j.id.equals(id)) return j;
        return null;
    }

    /** Research points a day from every lab, with research's own bonus. */
    public static float pointsPerDay() {
        // 0.12.0 (FZ-27): stability speeds research up or slows it down.
        return pointsPerDay(Frames.owned(), fromzero.flotilla.Stores.work());
    }

    /** The labs of these frames with their AI cores; {@code work} is stability's share. */
    public static float pointsPerDay(List<fromzero.frames.Frame> frames, float work) {
        float sum = 0f;
        for (fromzero.frames.Frame f : frames) {
            for (fromzero.flotilla.Module m : f.modules()) {
                if (!fromzero.flotilla.Modules.get().isLab(m.type())) continue;
                float own = labPerDay(f, m, frames, work);
                sum += own + Flotilla.coreResearch(f, m, own);
            }
        }
        // 1.14.0 (FZ-150): Ilse Moravec's Radar Arrays.
        return sum + radarPerDay(frames);
    }

    /** 1.14.0 (FZ-150): the research a day Ilse Moravec gets out of the Radar Arrays; 0 without her. */
    public static float radarPerDay(List<fromzero.frames.Frame> frames) {
        if (!fromzero.captains.Captains.fleetWide(fromzero.captains.Captains.MORAVEC)) return 0f;
        float range = 0f;
        for (fromzero.frames.Frame f : frames) {
            for (fromzero.flotilla.Module m : f.modules()) {
                fromzero.flotilla.Modules.Family fam = m.type() == null ? null
                        : fromzero.flotilla.Modules.get().family(m.type().family);
                if (fam != null && fromzero.flotilla.Modules.SENSOR.equals(fam.effect)) range += Flotilla.effect(f, m, frames);
            }
        }
        return fromzero.captains.Captains.radarResearch(range);
    }

    /** 1.4.0 (FZ-126): what one lab makes a day without its AI core, every other bonus counted. */
    public static float labPerDay(fromzero.frames.Frame f, fromzero.flotilla.Module m, List<fromzero.frames.Frame> all, float work) {
        return pointsPerDay(Flotilla.effect(f, m, all)) * work;
    }

    public static float pointsPerDay(float labs) {
        return labs * Math.max(0f, 1f + bonus("research")) * fromzero.RuleHooks.research();
    }

    // ---- Rings ----

    public static boolean featMet(ResearchDefs.Ring r, Player p) {
        return r.feat.isEmpty() || r.feat.met(p);
    }

    /** A ring is open when the one before it is, its feat is met and its study (if it has one) is done. */
    public static boolean ringOpen(ResearchDefs.Ring r) {
        if (r == null) return false;
        // 1.10.0 (FZ-140): a rule can open the first ones from the start.
        if (r.index == 0 || r.index <= fromzero.RuleHooks.openTiers()) return true;
        ResearchDefs.Ring before = ResearchDefs.get().rings.get(r.index - 1);
        if (!ringOpen(before)) return false;
        // 1.1.1 (FZ-124): or all of its goods are in (a price that went down can already be paid in a save).
        boolean studied = r.needsStudy() && (State.get().studied().contains(r.id) || filled(r));
        // 0.17.0 (FZ-79): an "either" ring opens with its feat or with a study.
        if (r.either) return featMet(r, GamePlayer.INSTANCE) || studied;
        if (!featMet(r, GamePlayer.INSTANCE)) return false;
        return !r.needsStudy() || studied;
    }

    /** The first ring that is not open, or null when all are. */
    /** 0.11.1 (FZ-37): the basic rings (low tech, midline, high tech) every game sees. */
    public static final int BASIC_RINGS = 3;

    /**
     * 0.11.1 (FZ-37): a ring shows its name and nodes when it is one of the basic rings, when it is open, or when the
     * LunaLib setting shows the whole tree. Other rings show "???" and their hint.
     */
    public static boolean ringKnown(ResearchDefs.Ring r) {
        return r == null || r.index < BASIC_RINGS || ringOpen(r) || !fromzero.Settings.researchHidden();
    }

    public static ResearchDefs.Ring nextRing() {
        for (ResearchDefs.Ring r : ResearchDefs.get().rings) if (!ringOpen(r)) return r;
        return null;
    }

    /** 1.12.0 (FZ-144): the storage where the fleet is docked, if any, and the cargo. */
    private static List<CargoAPI> cargos() {
        List<CargoAPI> out = new ArrayList<>();
        CargoAPI storage = GamePlayer.storage();
        if (storage != null) out.add(storage);
        out.add(cargo());
        return out;
    }

    /** How many of this study's item the player has (weapons with the tag, for a weapon study). */
    public static int have(ResearchDefs.Study s) {
        if (s.item != null) return GamePlayer.INSTANCE.items(s.item);
        if (s.commodity != null) return (int) Math.floor(GamePlayer.INSTANCE.held(s.commodity));
        int n = 0;
        for (CargoAPI cargo : cargos()) {
            for (CargoAPI.CargoItemQuantity<String> q : cargo.getWeapons()) {
                WeaponSpecAPI spec = weaponSpec(q.getItem());
                if (spec != null && spec.hasTag(s.weaponTag)) n += q.getCount();
            }
        }
        return n;
    }

    /**
     * 0.17.0 (FZ-79, the author: "put a small "Unlock: " before the thing it unlocks"): what a node does, one line each:
     * "Unlock: Hauler (L) Module, Stores (L) Module", "Unlock: Augmented Drive Field Fitting - ...", then its own text.
     */
    public static List<String> effectLines(ResearchDefs.Node n) {
        List<String> out = new ArrayList<>();
        for (ResearchDefs.Effect e : n.effects) {
            if (!e.blueprints.isEmpty()) {
                List<String> names = new ArrayList<>();
                for (String id : e.blueprints) {
                    fromzero.flotilla.Modules.Type t = fromzero.flotilla.Modules.get().type(id);
                    names.add((t == null ? id : t.name) + " Module");
                }
                out.add("Unlock: " + String.join(", ", names) + ".");
            }
            if (!e.frames.isEmpty()) {
                List<String> names = new ArrayList<>();
                List<String> sold = new ArrayList<>();
                for (String id : e.frames) {
                    fromzero.frames.Catalog.Model m = fromzero.frames.Catalog.get().models.get(id);
                    names.add(m == null ? id : "Tier " + fromzero.frames.Catalog.tierName(m) + " " + m.name);
                    if (fromzero.frames.Catalog.get().sold(m)) sold.add("the " + m.name);
                }
                // 0.23.0 (the author: "research doesn't unlock buying them? ... We need to lock them behind research
                // as well"): it unlocks buying them from merchants and building them in your colonies' yards.
                // 1.5.0 (FZ-128): only what merchants really sell.
                String where = sold.size() == names.size() ? "You can buy them from frame merchants and build them at your colonies."
                        : sold.isEmpty() ? "You can build them at your colonies."
                        : "You can build them at your colonies, and some frame merchants sell " + String.join(" and ", sold) + ".";
                out.add("Unlock: " + String.join(", ", names) + ". " + where);
            }
            for (String id : e.fittings) {
                fromzero.flotilla.Upgrades.Fitting f = null;
                try {
                    f = fromzero.flotilla.Upgrades.get().fittings.get(id);
                } catch (RuntimeException ex) {
                    f = null;
                }
                out.add("Unlock: " + (f == null ? id : f.name) + " Fitting" + (f == null ? "." : " - " + fittingEffect(f) + "."));
            }
            if (e.core != null) out.add("Unlock: " + plural(commodityName(e.core)) + " in production modules.");
            if (e.grade != null) out.add(gradeLine(e));
        }
        if (n.desc != null && !n.desc.isEmpty()) out.add(n.desc);
        return out;
    }

    /** 1.6.0 (FZ-131, the author: "i have no idea what this means"): the node that unlocks colony items lists them all. */
    public static List<String> itemLines(ResearchDefs.Node n) {
        List<String> out = new ArrayList<>();
        for (ResearchDefs.Effect e : n.effects) {
            if (!"colonyItems".equals(e.bonus)) continue;
            for (fromzero.flotilla.Modules.ColonyItem c : fromzero.flotilla.Modules.get().colonyItems) {
                out.add(fromzero.flotilla.ColonyItems.line(c, fromzero.flotilla.ColonyItems.name(c.id)));
            }
        }
        return out;
    }

    /** 0.19.3 (FZ-94): "Tier I and II frames: Stealth +4 grades, also the ones you own." */
    static String gradeLine(ResearchDefs.Effect e) {
        String tiers = e.maxTier == 1 ? "Tier I"
                : "Tier I " + (e.maxTier == 2 ? "and " : "to ") + fromzero.frames.Catalog.roman(e.maxTier);
        String name = e.grade;
        try {
            fromzero.frames.Catalog.Property p = fromzero.frames.Catalog.get().properties.get(e.grade);
            if (p != null) name = p.name;
        } catch (RuntimeException ex) {
            name = e.grade;
        }
        int n = Math.abs(e.steps);
        if (e.captain) {
            return "Frames with a captain: " + name + (e.steps > 0 ? " +" : " -") + n + (n == 1 ? " grade." : " grades.");
        }
        return tiers + " frames: " + name + (e.steps > 0 ? " +" : " -") + n + (n == 1 ? " grade" : " grades")
                + ", also the ones you own.";
    }

    /** 0.17.0: "3 Alpha Cores" for a study of several, else the item's name. */
    public static String studyLabel(ResearchDefs.Study s) {
        return counted(s.amount, studyName(s));
    }

    /** "Alpha Core" for one, "3 Alpha Cores" for several. */
    static String counted(int count, String name) {
        if (count <= 1) return name;
        return count + " " + plural(name);
    }

    /** "Engines +25%": what a fitting does, for its node's line. */
    private static String fittingEffect(fromzero.flotilla.Upgrades.Fitting f) {
        List<String> out = new ArrayList<>();
        for (fromzero.flotilla.Upgrades.Line l : fromzero.flotilla.Upgrades.lines(f.effect, null)) out.add(l.text);
        return String.join(", ", out);
    }

    /** "a Fullerene Spool", "an Autonomous Mantle Bore", "3 Alpha Cores", "Shrouded Substrate". */
    public static String studyPhrase(ResearchDefs.Study s) {
        String label = studyLabel(s);
        if (s.amount > 1 || (s.commodity == null && s.item == null) || "shrouded_substrate".equals(s.item)) return label;
        return ("AEIOU".indexOf(Character.toUpperCase(label.charAt(0))) >= 0 ? "an " : "a ") + label;
    }

    /** "Gamma Cores" for "Gamma Core". */
    private static String plural(String name) {
        return name.endsWith("s") ? name : name + "s";
    }

    public static String studyName(ResearchDefs.Study s) {
        if (s.commodity != null) return commodityName(s.commodity);
        return s.item != null ? GamePlayer.INSTANCE.itemName(s.item) : s.name;
    }

    private static String commodityName(String id) {
        try {
            return Global.getSettings().getCommoditySpec(id).getName();
        } catch (RuntimeException e) {
            return id;
        }
    }

    /** 1.1.0 (FZ-124): how much of a ring's goods is in. */
    public static int stocked(ResearchDefs.Ring r) {
        return r.stock == null ? 0 : Math.min(r.stock.amount, State.get().ringStock().getOrDefault(r.id, 0));
    }

    /** 1.1.1: every one of a ring's goods is in. */
    private static boolean filled(ResearchDefs.Ring r) {
        return r.stock != null && stocked(r) >= r.stock.amount;
    }

    /** What the fleet can put in now: what it has (the stores' spare goods too), up to what is missing. */
    public static int canStock(ResearchDefs.Ring r) {
        if (r.stock == null) return 0;
        return Math.max(0, Math.min((int) Math.floor(GamePlayer.INSTANCE.commodity(r.stock.commodity)),
                r.stock.amount - stocked(r)));
    }

    /**
     * 1.1.0 (FZ-124, the author: "stacking metals into the mid tier, and ... rare metals into the high tier"): puts up to
     * {@code n} of a ring's goods in; the last one opens the ring. Returns how many went in.
     */
    public static int addStock(ResearchDefs.Ring r, int n) {
        if (r.stock == null || r != nextRing() || (!r.either && !featMet(r, GamePlayer.INSTANCE))
                || queued(ResearchJob.STUDY, r.id) != null) return 0;
        int in = Math.min(n, canStock(r));
        if (in <= 0) return 0;
        GamePlayer.INSTANCE.addCommodity(r.stock.commodity, -in);
        int now = stocked(r) + in;
        State.get().ringStock().put(r.id, now);
        if (now >= r.stock.amount && !State.get().studied().contains(r.id)) State.get().studied().add(r.id);
        return in;
    }

    /** "metals", "transplutonics". */
    public static String stockName(ResearchDefs.Ring r) {
        return commodityName(r.stock.commodity).toLowerCase(java.util.Locale.ROOT);
    }

    /** Why a study cannot start now, or null when it can. */
    public static String cannotStudy(ResearchDefs.Ring r, ResearchDefs.Study s) {
        if (r.index == 0 || !r.needsStudy()) return "This tier doesn't need a study.";
        if (State.get().studied().contains(r.id)) return "You've already studied this.";
        if (queued(ResearchJob.STUDY, r.id) != null) return "This is already in the queue.";
        if (!ringOpen(ResearchDefs.get().rings.get(r.index - 1))) return "You have to open the " + ResearchDefs.get().rings.get(r.index - 1).name + " tier first.";
        if (!r.either && !featMet(r, GamePlayer.INSTANCE)) return "You don't meet the other requirements yet.";
        if (have(s) < s.amount) {
            return s.amount > 1 ? "You need " + studyLabel(s) + " (you have " + have(s) + ")."
                    : "You need " + Misc.getAOrAnFor(studyName(s)) + " " + studyName(s) + " " + GamePlayer.where() + ".";
        }
        return null;
    }

    public static boolean startStudy(ResearchDefs.Ring r, ResearchDefs.Study s) {
        if (cannotStudy(r, s) != null) return false;
        ResearchJob j = new ResearchJob();
        j.kind = ResearchJob.STUDY;
        j.id = r.id;
        fromzero.req.Taken taken = GamePlayer.INSTANCE.pay(() -> take(s, j));
        if (taken == null) return false;
        if (!taken.isEmpty()) j.taken = taken;
        queue().add(j);
        return true;
    }

    /** Takes what a study uses up and writes it on the job. */
    private static boolean take(ResearchDefs.Study s, ResearchJob j) {
        if (s.item != null) {
            GamePlayer.INSTANCE.addItems(s.item, -s.amount);
            j.took = s.item;
            j.tookCount = s.amount;
        } else if (s.commodity != null) {
            GamePlayer.INSTANCE.addCommodity(s.commodity, -s.amount);
            j.took = s.commodity;
            j.tookCount = s.amount;
            j.commodity = true;
        } else {
            String w = null;
            for (CargoAPI cargo : cargos()) {
                for (CargoAPI.CargoItemQuantity<String> q : cargo.getWeapons()) {
                    WeaponSpecAPI spec = weaponSpec(q.getItem());
                    if (w == null && spec != null && spec.hasTag(s.weaponTag) && q.getCount() > 0) w = q.getItem();
                }
            }
            if (w == null) return false;
            GamePlayer.INSTANCE.takeWeapon(w);
            j.took = w;
            j.weapon = true;
        }
        return true;
    }

    // ---- Nodes ----

    /** Why a node cannot be queued now, or null when it can. */
    public static String cannotStart(ResearchDefs.Node n) {
        if (isDone(n.id)) return "You've already researched this.";
        if (queued(ResearchJob.NODE, n.id) != null) return "This is already in the queue.";
        if (!shown(n.branch)) return "The leader ship is turned off in LunaLib.";
        ResearchDefs.Ring r = ResearchDefs.get().ring(n.ring);
        if (!ringOpen(r)) return "You haven't opened the " + r.name + " tier yet.";
        String missing = missing(n);
        if (missing != null) return missing;
        if (!n.cost().met(GamePlayer.INSTANCE)) return "You don't have everything on the list.";
        return null;
    }

    /**
     * 1.7.0 (FZ-132, the author: "do I need to research hauler M to get hauler L research available? It should be"): "You have to
     * research Holds (M) first." while a step before this one is neither researched nor in the queue, else null.
     */
    public static String missing(ResearchDefs.Node n) {
        List<String> names = new ArrayList<>();
        for (String need : n.needs) {
            if (!isDone(need) && queued(ResearchJob.NODE, need) == null) names.add(ResearchDefs.get().node(need).name);
        }
        return names.isEmpty() ? null : "You have to research " + String.join(" and ", names) + " first.";
    }

    /**
     * The step before this entry that is ahead of it in the queue, or null. One queued before 1.7.0 without its step before it
     * goes on as it was, so an older save's queue never stops.
     */
    static ResearchDefs.Node waitsFor(ResearchJob j) {
        ResearchDefs.Node n = j.isStudy() ? null : ResearchDefs.get().node(j.id);
        if (n == null) return null;
        for (ResearchJob o : queue()) {
            if (o == j) return null;
            if (!o.isStudy() && n.needs.contains(o.id) && !isDone(o.id)) return ResearchDefs.get().node(o.id);
        }
        return null;
    }

    /** The entries that go when this one is cancelled: later steps behind it in the queue, not begun. */
    public static List<ResearchJob> dependents(ResearchJob j) {
        List<ResearchJob> out = new ArrayList<>();
        if (j.isStudy()) return out;
        List<ResearchJob> q = queue();
        List<String> ids = new ArrayList<>();
        ids.add(j.id);
        for (ResearchJob o : q.subList(Math.max(0, q.indexOf(j)), q.size())) {
            ResearchDefs.Node n = o == j || o.isStudy() ? null : ResearchDefs.get().node(o.id);
            if (n == null || o.progress > 0f || java.util.Collections.disjoint(n.needs, ids)) continue;
            out.add(o);
            ids.add(o.id);
        }
        return out;
    }

    /** 0.25.1 (FZ-103): the Cabin branch does nothing, and is hidden, while the leader ship is off in LunaLib. */
    public static boolean shown(String branch) {
        return !"cabin".equals(branch) || fromzero.Settings.shipHalf();
    }

    public static boolean start(ResearchDefs.Node n) {
        if (cannotStart(n) != null) return false;
        fromzero.req.Taken taken = GamePlayer.INSTANCE.pay(() -> n.cost().pay(GamePlayer.INSTANCE));
        if (taken == null) return false;
        ResearchJob j = new ResearchJob();
        if (!taken.isEmpty()) j.taken = taken;
        j.kind = ResearchJob.NODE;
        j.id = n.id;
        j.goodsChange = fromzero.RuleHooks.researchGoods() - 1f;
        queue().add(j);
        return true;
    }

    /** Points an entry takes in all. */
    public static float points(ResearchJob j) {
        if (j.isStudy()) {
            ResearchDefs.Ring r = ResearchDefs.get().ring(j.id);
            return r == null ? 1f : r.points;
        }
        ResearchDefs.Node n = ResearchDefs.get().node(j.id);
        return n == null ? 1f : n.points;
    }

    public static String name(ResearchJob j) {
        if (j.isStudy()) {
            // Short, to fit one line of the queue; the page says which ring it opens.
            return "Studying " + tookName(j);
        }
        ResearchDefs.Node n = ResearchDefs.get().node(j.id);
        return n == null ? j.id : n.name;
    }

    /** 0.18.7 (FZ-92): "3 Alpha Cores", what a study took, as the Study button writes it. */
    private static String tookName(ResearchJob j) {
        return j.weapon ? weaponName(j.took)
                : counted(Math.max(1, j.tookCount), j.commodity ? commodityName(j.took) : GamePlayer.INSTANCE.itemName(j.took));
    }

    /** 1.13.2 (FZ-147): the studies in the queue whose tier is already open. */
    public static List<ResearchJob> pointless() {
        List<ResearchJob> out = new ArrayList<>();
        for (ResearchJob j : queue()) if (j.isStudy() && ringOpen(ResearchDefs.get().ring(j.id))) out.add(j);
        return out;
    }

    /**
     * 1.13.2 (FZ-147, the author: "It should be auto-cancelled and the alpha cores should return to your inventory"): a tier
     * that opened another way (its feat, a rule) ends its study, and what the study took comes back whatever its progress.
     */
    public static void dropPointless() {
        for (ResearchJob j : pointless()) {
            queue().remove(j);
            com.fs.starfarer.api.campaign.econ.MarketAPI at = GamePlayer.INSTANCE.giveBack(j.taken, () -> refund(j));
            message("You opened " + ResearchDefs.get().ring(j.id).name + " research, so its study was cancelled. You got back "
                    + tookName(j) + "." + GamePlayer.backAt(at) + idle());
        }
    }

    /**
     * Takes an entry off the queue. Before any progress everything paid comes back; after, nothing does. Nodes after it
     * that need it come off too. 1.12.0 (FZ-144): returns the markets whose storage got goods back.
     */
    public static java.util.Set<com.fs.starfarer.api.campaign.econ.MarketAPI> cancel(ResearchJob j) {
        java.util.Set<com.fs.starfarer.api.campaign.econ.MarketAPI> out = new java.util.LinkedHashSet<>();
        List<ResearchJob> q = queue();
        List<ResearchJob> later = dependents(j);
        if (!q.remove(j)) return out;
        if (j.progress <= 0f) {
            com.fs.starfarer.api.campaign.econ.MarketAPI at = GamePlayer.INSTANCE.giveBack(j.taken, () -> refund(j));
            if (at != null) out.add(at);
        }
        // Whatever needed it (a later step, or a node in the ring this study opens) cannot run now.
        for (ResearchJob o : later) out.addAll(cancel(o));
        if (!j.isStudy()) return out;
        for (ResearchJob o : new ArrayList<>(q)) {
            ResearchDefs.Node n = o.isStudy() ? null : ResearchDefs.get().node(o.id);
            if (n != null && n.ring.equals(j.id) && !ringOpen(ResearchDefs.get().ring(n.ring))) out.addAll(cancel(o));
        }
        return out;
    }

    private static void refund(ResearchJob j) {
        if (j.isStudy()) {
            if (j.weapon) GamePlayer.INSTANCE.addWeapon(j.took);
            else if (j.commodity) GamePlayer.INSTANCE.addCommodity(j.took, Math.max(1, j.tookCount));
            else GamePlayer.INSTANCE.addItems(j.took, Math.max(1, j.tookCount));
            return;
        }
        ResearchDefs.Node n = ResearchDefs.get().node(j.id);
        if (n != null) fromzero.RuleHooks.scaled(n.cost, 1f + j.goodsChange, true).refund(GamePlayer.INSTANCE);
    }

    /** Days until an entry is done at today's points (everything before it first), or -1 with no points. */
    public static int daysLeft(ResearchJob upTo) {
        float rate = pointsPerDay();
        if (rate <= 0f) return -1;
        float left = 0f;
        for (ResearchJob j : queue()) {
            left += points(j) - j.progress;
            if (j == upTo) break;
        }
        return (int) Math.ceil(left / rate - 1e-4);
    }

    /** Every day: the labs' points go to the queue, in order; what finishes takes effect. */
    public static void daily() {
        dropPointless();
        float points = pointsPerDay();
        // 0.25.0 (FZ-101, Parallel scheduling): the second entry also gets a share, on top.
        List<ResearchJob> q = queue();
        ResearchJob second = q.size() > 1 ? q.get(1) : null;
        boolean worked = advance(points);
        float extra = points * bonus("parallel");
        if (extra > 0f && second != null) worked |= parallel(second, extra);
        // 1.4.0 (FZ-126): the AI cores in the labs burn out, but only on days with something to research.
        if (!worked) return;
        List<String> burned = fromzero.flotilla.Cores.burn(Frames.owned());
        fromzero.Milestones.add("coresBurned", burned.size());
        for (String text : fromzero.flotilla.Cores.burnedTexts(burned)) message(text);
    }

    /** Parallel scheduling: points for an entry that is not first, if it can be worked on now. False when it can't. */
    public static boolean parallel(ResearchJob j, float points) {
        List<ResearchJob> q = queue();
        if (!q.contains(j) || q.indexOf(j) == 0) return false;
        if (!j.isStudy()) {
            ResearchDefs.Node n = ResearchDefs.get().node(j.id);
            if (n == null || !ringOpen(ResearchDefs.get().ring(n.ring)) || waitsFor(j) != null) return false;
        }
        j.progress += points;
        if (j.progress >= points(j)) {
            q.remove(j);
            finish(j);
        }
        return true;
    }

    /** Points for the queue, in order. False when nothing in it could be worked on. */
    public static boolean advance(float points) {
        List<ResearchJob> q = queue();
        boolean worked = false;
        while (points > 0f && !q.isEmpty()) {
            ResearchJob j = q.get(0);
            // A node whose ring closed (its study was cancelled) waits; nothing after it moves either.
            if (!j.isStudy()) {
                ResearchDefs.Node n = ResearchDefs.get().node(j.id);
                if (n == null) {
                    q.remove(0);
                    continue;
                }
                if (!ringOpen(ResearchDefs.get().ring(n.ring))) return worked;
            }
            float need = points(j) - j.progress;
            worked = true;
            if (points < need) {
                j.progress += points;
                return true;
            }
            points -= need;
            q.remove(0);
            finish(j);
        }
        return worked;
    }

    /** What a finished entry does: a node's effects, or a study opens its ring. */
    public static void finish(ResearchJob j) {
        State s = State.get();
        if (j.isStudy()) {
            if (!s.studied().contains(j.id)) s.studied().add(j.id);
            ResearchDefs.Ring r = ResearchDefs.get().ring(j.id);
            message("You finished the study" + (r != null && ringOpen(r) ? " and opened " + r.name + " research." : ".") + idle());
            return;
        }
        ResearchDefs.Node n = ResearchDefs.get().node(j.id);
        if (n == null || s.researched().contains(n.id)) return;
        s.researched().add(n.id);
        apply(n, s);
        message("You researched " + n.name + ". " + String.join(" ", effectLines(n)) + idle());
    }

    /** 0.27.0 (FZ-111): the last entry of the queue says so. */
    private static String idle() {
        return queue().isEmpty() ? " Your research queue is empty." : "";
    }

    /** 0.27.0 (FZ-111): why an entry can't go to the front of the queue (something before it opens it), or null. */
    public static String cannotLead(ResearchJob j) {
        if (j.isStudy()) return null;
        ResearchDefs.Node n = ResearchDefs.get().node(j.id);
        if (n == null) return null;
        ResearchDefs.Node before = waitsFor(j);
        if (before != null) return "You have to research " + before.name + " first.";
        return ringOpen(ResearchDefs.get().ring(n.ring)) ? null : "You haven't opened its research tier yet.";
    }

    /** 0.21.8: a new game starts with the nodes marked startDone researched, their effects applied (Tier I frames). */
    public static void giveStart(State s) {
        for (ResearchDefs.Node n : ResearchDefs.get().nodes.values()) {
            if (!n.startDone || s.researched().contains(n.id)) continue;
            s.researched().add(n.id);
            apply(n, s);
        }
    }

    /** A node's one-time effects (bonuses are read from {@link #bonus} instead). */
    public static void apply(ResearchDefs.Node n, State s) {
        for (ResearchDefs.Effect e : n.effects) {
            for (String m : e.frames) if (!s.frameBlueprints().contains(m)) s.frameBlueprints().add(m);
            for (String m : e.blueprints) if (!s.blueprints().contains(m)) s.blueprints().add(m);
            if (e.cabinTier > 0) s.setCabinTier(Math.max(s.cabinTier(), e.cabinTier));
            if (e.cabinSlots > 0) s.setCabinExtraSlots(s.cabinExtraSlots() + e.cabinSlots);
        }
        // Bonuses on the fleet (burn, profile, supplies) are set at the next fleet sync.
        if (Global.getSector() != null && Global.getSector().getPlayerFleet() != null) {
            Global.getSector().getPlayerFleet().getFleetData().setSyncNeeded();
        }
    }

    private static void message(String text) {
        if (Global.getSector() == null || Global.getSector().getCampaignUI() == null) return;
        Global.getSector().getCampaignUI().addMessage(text, Misc.getHighlightColor());
    }

    private static CargoAPI cargo() {
        return Global.getSector().getPlayerFleet().getCargo();
    }

    private static WeaponSpecAPI weaponSpec(String id) {
        try {
            return Global.getSettings().getWeaponSpec(id);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String weaponName(String id) {
        WeaponSpecAPI spec = weaponSpec(id);
        return spec == null ? id : spec.getWeaponName();
    }
}
