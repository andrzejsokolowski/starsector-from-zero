package fromzero.frames;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CustomCampaignEntityAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.procgen.themes.BaseThemeGenerator;
import com.fs.starfarer.api.util.Misc;

import fromzero.State;
import fromzero.flotilla.Grid;
import fromzero.flotilla.Module;
import fromzero.flotilla.ModuleItem;
import fromzero.flotilla.Modules;
import fromzero.flotilla.Workshop;
import fromzero.req.GamePlayer;
import fromzero.req.Requirement;
import fromzero.req.Requirements;

/**
 * 0.26.0 (FZ-105, the author: "Derelict frames too, could be rare and damaged (for example with worse maintenance). You
 * would need the frame research of that tier to repair them fully."): a few damaged frames adrift in uninhabited systems,
 * once a campaign. Getting one running takes its research (1.8.1) and a share of its materials, and leaves the damage; that
 * is repaired on the Frames page. Numbers in frames.json {@code derelicts}.
 */
public final class Derelicts {

    /** The entity's type in data/config/custom_entities.json. */
    public static final String ENTITY = "fz_derelict_frame";
    /** The id of a frame nobody owns yet. */
    public static final String ADRIFT = "adrift";

    private Derelicts() {
    }

    // ---- What one is like ----

    /** A random derelict of a tier, or null when the tier has no frames. No unique module in {@code taken} is aboard. */
    public static Frame roll(Random random, int tier, Set<String> taken) {
        Catalog c = Catalog.get();
        List<Catalog.Model> plain = new ArrayList<>();
        List<Catalog.Model> plus = new ArrayList<>();
        for (Catalog.Model m : c.allModels()) if (m.tier == tier) (m.plus ? plus : plain).add(m);
        if (plain.isEmpty() && plus.isEmpty()) return null;
        List<Catalog.Model> pool = plain.isEmpty() || (!plus.isEmpty() && random.nextFloat() < c.derelictPlus) ? plus : plain;
        Frame f = new Frame();
        f.id = ADRIFT;
        f.model = pool.get(random.nextInt(pool.size())).id;
        f.name = "";
        f.traits = Frames.rollTraits(random);
        f.origin = "Found adrift";
        damage(f, random);
        aboard(f, random, taken);
        return f;
    }

    /** Maintenance 2 or 3 grades worse and one or two other grades 1 or 2 worse, as far as the frame has grades to lose. */
    static void damage(Frame f, Random random) {
        Catalog c = Catalog.get();
        lose(f, Catalog.MAINTENANCE, 2 + random.nextInt(2));
        List<String> others = new ArrayList<>();
        for (Catalog.Property p : c.properties.values()) {
            if (!Catalog.MAINTENANCE.equals(p.id) && grade(f, p.id) > 0) others.add(p.id);
        }
        // Without a Maintenance grade to lose, two others go.
        int count = f.damage().isEmpty() ? 2 : 1 + random.nextInt(2);
        for (int i = 0; i < count && !others.isEmpty(); i++) {
            lose(f, others.remove(random.nextInt(others.size())), 1 + random.nextInt(2));
        }
    }

    private static int grade(Frame f, String property) {
        return Frame.grade(f.model(), f.traits(), null, property);
    }

    private static void lose(Frame f, String property, int grades) {
        int g = Math.min(grade(f, property), grades);
        if (g > 0) f.damage().put(property, g);
    }

    /** Sometimes a module is still aboard: a small or medium one, very rarely a unique one. */
    private static void aboard(Frame f, Random random, Set<String> taken) {
        Catalog c = Catalog.get();
        Modules mods = Modules.get();
        if (mods == null || random.nextFloat() >= c.derelictModule) return;
        boolean rare = random.nextFloat() < c.derelictRare;
        List<Object[]> pool = new ArrayList<>();
        for (Modules.Type t : mods.allTypes()) {
            if (t.rare != rare || t.mod != null || (!rare && Modules.sizeRank(t.size) > 1)) continue;
            if (taken.contains(t.id)) continue;
            int[] at = Grid.firstFit(f, t);
            if (at != null) pool.add(new Object[] {t, at});
        }
        if (pool.isEmpty()) return;
        Object[] pick = pool.get(random.nextInt(pool.size()));
        int[] at = (int[]) pick[1];
        Module m = new Module();
        m.id = ADRIFT;
        m.type = ((Modules.Type) pick[0]).id;
        m.bay = at[0];
        m.x = at[1];
        m.y = at[2];
        m.rot = at[3];
        f.modules().add(m);
    }

    // ---- Getting one running, stripping it, repairing it ----

    /** A share of the materials the frame's tier is built with; {@code exotics}: the special items and rare goods too. */
    public static Requirements materials(Catalog.Model m, float share, boolean exotics) {
        Catalog c = Catalog.get();
        List<Requirement> out = new ArrayList<>();
        Catalog.Tier t = m == null ? null : c.tier(m.tier);
        if (m != null) share *= m.orderMult;
        if (t != null) for (Requirement r : t.order.list()) {
            if (r instanceof Requirement.Commodity) {
                Requirement.Commodity q = (Requirement.Commodity) r;
                if (exotics || c.derelictBasics.contains(q.id)) {
                    out.add(new Requirement.Commodity(q.id, (float) Math.ceil(q.amount * share - 0.001f)));
                }
            } else if (exotics && r instanceof Requirement.Item) {
                Requirement.Item q = (Requirement.Item) r;
                out.add(new Requirement.Item(q.id, (int) Math.ceil(q.count * share - 0.001f)));
            }
        }
        return new Requirements(out);
    }

    /** What getting it running takes. */
    public static Requirements runCost(Frame f) {
        return materials(f.model(), Catalog.get().derelictFix, false);
    }

    /**
     * 1.8.1 (FZ-136, the author: "Require the research"): why the fleet can't run a found frame yet, or null once the research
     * that unlocks it at a frame merchant is done. A unique frame needs its tier's.
     */
    public static String locked(Catalog.Model m) {
        return fromzero.shop.Merchants.locked(Catalog.get().researchedAs(m));
    }

    /** Why it can't be got running now, or null when it can. */
    public static String cannotRun(Frame f) {
        String no = locked(f.model());
        if (no == null && Frames.takesPlace(f)) no = Frames.cannotAdd();
        if (no == null && !runCost(f).met(GamePlayer.INSTANCE)) no = "You don't have everything on the list.";
        return no;
    }

    /** It joins the fleet: a derelict still damaged, a unique frame whole. */
    public static boolean run(Frame f) {
        if (cannotRun(f) != null || !runCost(f).pay(GamePlayer.INSTANCE)) return false;
        f.id = State.get().newId("frame");
        f.name = f.model().unique != null ? f.model().name : Frames.clean(Frames.madeName(f.model().name));
        for (Module m : f.modules()) m.id = State.get().newId("module");
        Frames.owned().add(f);
        if (f.model().unique != null) Uniques.taken(f.model);
        Workshop.refreshFleet();
        return true;
    }

    /** What stripping it gives: some of its materials and any module aboard. */
    public static CargoAPI stripped(Frame f) {
        CargoAPI cargo = Global.getFactory().createCargo(true);
        for (Requirement r : materials(f.model(), Catalog.get().derelictStrip, false).list()) {
            Requirement.Commodity q = (Requirement.Commodity) r;
            cargo.addCommodity(q.id, q.amount);
        }
        for (Module m : f.modules()) cargo.addSpecial(ModuleItem.item(m.type), 1f);
        cargo.sort();
        return cargo;
    }

    /** What a full repair takes. */
    public static Requirements repairCost(Frame f) {
        return materials(f.model(), Catalog.get().derelictFix, true);
    }

    /** Why the frame can't be repaired now, or null when it can. */
    public static String cannotRepair(Frame f) {
        if (f.damage().isEmpty()) return "This frame isn't damaged.";
        if (fromzero.shop.Merchants.locked(f.model()) != null) {
            fromzero.research.ResearchDefs.Node n = fromzero.research.Research.frameNode(f.model);
            return n == null ? "You don't know how to repair this frame yet." : "You have to research " + n.name + " first.";
        }
        if (fromzero.Leader.dock() == null && !fromzero.research.Perks.on("fieldRefits")) return "Requires dock.";
        if (!repairCost(f).met(GamePlayer.INSTANCE)) return "You don't have everything on the list.";
        return null;
    }

    public static boolean repair(Frame f) {
        if (cannotRepair(f) != null || !repairCost(f).pay(GamePlayer.INSTANCE)) return false;
        f.damage().clear();
        Workshop.refreshFleet();
        return true;
    }

    // ---- Where they drift ----

    /** Once a campaign, on the first load with frames and logistics on. */
    public static void place(Random random) {
        State state = State.get();
        if (state.derelictsPlaced()) return;
        state.setDerelictsPlaced(true);
        List<StarSystemAPI> open = new ArrayList<>();
        for (StarSystemAPI s : Global.getSector().getStarSystems()) if (eligible(s)) open.add(s);
        // Nearest first: tiers I and II drift in the nearer half, where they are still of use.
        open.sort(Comparator.comparingDouble(s -> s.getLocation().length()));
        int placed = 0;
        int asked = 0;
        for (Map.Entry<Integer, Integer> e : Catalog.get().derelictTiers.entrySet()) {
            for (int i = 0; i < e.getValue(); i++) {
                asked++;
                StarSystemAPI s = pick(open, e.getKey(), random);
                if (s == null) continue;
                open.remove(s);
                Frame f = roll(random, e.getKey(), fromzero.flotilla.RareFinds.taken());
                if (add(s, f, random) == null) continue;
                placed++;
                for (Module m : f.modules()) fromzero.flotilla.RareFinds.claim(m.type);
            }
        }
        Global.getLogger(Derelicts.class).info("From Zero: " + placed + " of " + asked + " derelict frames placed");
    }

    private static StarSystemAPI pick(List<StarSystemAPI> open, int tier, Random random) {
        List<StarSystemAPI> pool = new ArrayList<>();
        if (tier >= 5) {
            for (StarSystemAPI s : open) if (s.hasTag(Tags.THEME_REMNANT)) pool.add(s);
        } else if (tier <= 2) {
            pool.addAll(open.subList(0, (open.size() + 1) / 2));
        }
        if (pool.isEmpty()) pool = open;
        return pool.isEmpty() ? null : pool.get(random.nextInt(pool.size()));
    }

    private static boolean eligible(StarSystemAPI s) {
        return s.getStar() != null && empty(s);
    }

    /** An uninhabited system anyone can fly to, nebulas (which have no star) included. */
    static boolean empty(StarSystemAPI s) {
        if (!s.isProcgen() || s.isDeepSpace()) return false;
        for (String tag : new String[] {Tags.THEME_CORE, Tags.THEME_HIDDEN, Tags.THEME_SPECIAL, Tags.SYSTEM_ABYSSAL,
                Tags.SYSTEM_CUT_OFF_FROM_HYPER}) {
            if (s.hasTag(tag)) return false;
        }
        return Misc.getMarketsInLocation(s).isEmpty();
    }

    /** Puts a derelict in a system; null when it has no room or there is no such frame. */
    public static SectorEntityToken add(StarSystemAPI s, Frame f, Random random) {
        if (f == null) return null;
        BaseThemeGenerator.EntityLocation loc = BaseThemeGenerator.pickAnyLocation(random, s, 70f, null);
        if (loc == null) return null;
        CustomCampaignEntityAPI e = s.addCustomEntity(null, null, ENTITY, Factions.NEUTRAL, f);
        BaseThemeGenerator.setEntityLocation(e, loc, ENTITY);
        int tier = f.model().tier;
        e.setRadius(DerelictEntity.length(f) / 2f);
        e.setSensorProfile(1f);
        e.getDetectedRangeMod().modifyFlat("gen", 800f + 150f * tier);
        e.setDiscoverable(true);
        e.setDiscoveryXP(500f * tier);
        return e;
    }
}
