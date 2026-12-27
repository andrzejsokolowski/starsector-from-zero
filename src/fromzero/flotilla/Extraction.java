package fromzero.flotilla;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CampaignTerrainAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.MarketConditionAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Terrain;
import com.fs.starfarer.api.impl.campaign.terrain.HyperspaceTerrainPlugin;
import com.fs.starfarer.api.util.Misc;
import fromzero.State;
import fromzero.frames.Frame;
import fromzero.frames.Frames;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.log4j.Logger;

/**
 * 0.17.0 (FZ-32, FZ-75): mining and suction modules work on their own. Once a day the fleet's surroundings are checked:
 * planets within reach and asteroid belts or fields it is in (mining: ore and rare ore, more on richer planets), gas
 * giants within reach and nebulae it is in (suction: volatiles), and for the Omega suction device hyperspace clouds. Each
 * place then rests for its days (modules.json "extraction"), kept by place in {@code State.extracted}. What is taken goes
 * into the frames' stores or the cargo hold, as far as there is room ({@link Stores#gather}). 0.27.2 (FZ-110): a visit gives
 * the whole fleet at most "most".
 */
public final class Extraction {
    private static final Logger LOG = Logger.getLogger(Extraction.class);
    public static final String CLOUDS_KEY = "hyperspace_clouds";
    /** 0.24.0 (FZ-100): the abyss rests as one place. */
    public static final String ABYSS_KEY = "abyss";

    private Extraction() {
    }

    // ---- The math (no game needed) ----

    /** Ore and rare ore a planet with these conditions gives one module at full strength. */
    public static Map<String, Float> planetMining(Modules.Extract e, Collection<String> conditions) {
        Map<String, Float> out = new LinkedHashMap<>();
        for (String c : conditions) {
            Float ore = e.ore.get(c);
            if (ore != null) out.merge(Commodities.ORE, ore, Float::sum);
            Float rare = e.rareOre.get(c);
            if (rare != null) out.merge(Commodities.RARE_ORE, rare, Float::sum);
        }
        return out;
    }

    /** Volatiles a gas giant with these conditions gives one module at full strength (gasGiant when it has none). */
    public static Map<String, Float> gasGiantSuction(Modules.Extract e, Collection<String> conditions) {
        float v = 0f;
        for (String c : conditions) {
            Float x = e.volatiles.get(c);
            if (x != null) v += x;
        }
        if (v <= 0f) v = e.gasGiant;
        Map<String, Float> out = new LinkedHashMap<>();
        if (v > 0f) out.put(Commodities.VOLATILES, v);
        return out;
    }

    public static Map<String, Float> times(Map<String, Float> goods, float k) {
        Map<String, Float> out = new LinkedHashMap<>();
        for (Map.Entry<String, Float> g : goods.entrySet()) {
            float v = g.getValue() * k;
            if (v > 0f) out.put(g.getKey(), v);
        }
        return out;
    }

    /**
     * 0.27.2 (FZ-110, the author: "Cut both"): what one visit to a place gives {@code k} modules' worth of gathering: each
     * good up to its most.
     */
    public static Map<String, Float> visit(Modules.Extract e, Map<String, Float> goods, float k) {
        // 1.10.0 (FZ-140): a rule for more fills a place's limit sooner, one for less takes from the limit too.
        float rule = fromzero.RuleHooks.gather();
        Map<String, Float> out = times(goods, k * Math.max(1f, rule));
        for (Map.Entry<String, Float> g : out.entrySet()) {
            Float most = e.most.get(g.getKey());
            if (most != null && g.getValue() > most) g.setValue(most);
        }
        return rule < 1f ? times(out, rule) : out;
    }

    /** The same for a place that gives only volatiles. */
    private static Map<String, Float> volatiles(Modules.Extract e, float each, float k) {
        Map<String, Float> goods = new LinkedHashMap<>();
        goods.put(Commodities.VOLATILES, each);
        return visit(e, goods, k);
    }

    /**
     * How hard the fleet mines and draws: {mining, suction, clouds}, each the sum over its modules of how hard the module
     * works (crew, synergies, set bonus, traits, captain, research) times its yield.
     */
    public static float[] strength(List<Frame> frames) {
        return strength(frames, 1f);
    }

    /** 0.26.0 (FZ-107): the same with the share of their work the miners do; bays with no crew aboard need no drugs. */
    public static float[] strength(List<Frame> frames, float miners) {
        float[] k = new float[3];
        Modules mods = Modules.get();
        for (Frame f : frames) {
            for (Module m : f.modules()) {
                Modules.Type t = m.type();
                Modules.Family fam = t == null ? null : mods.family(t.family);
                if (fam == null) continue;
                boolean mine = Modules.MINE.equals(fam.effect);
                boolean siphon = Modules.SIPHON.equals(fam.effect);
                if (!mine && !siphon) continue;
                // 0.27.0 (FZ-110): the frame's Autonomous Mantle Bore or Plasma Dynamo.
                float s = Stores.scale(f, m, frames) * t.yield * ColonyItems.makes(f, m);
                if (s <= 0f) continue;
                if (mine) k[0] += m.assigned > 0 ? s * miners : s;
                if (siphon) k[1] += s;
                if (siphon && t.clouds) k[2] += s;
            }
        }
        return k;
    }

    // ---- The game ----

    /** One place to take from today. */
    static final class Source {
        final String key;
        final String name;
        final float days;
        final Map<String, Float> goods;
        final boolean mine;

        Source(String key, String name, float days, Map<String, Float> goods, boolean mine) {
            this.key = key;
            this.name = name;
            this.days = days;
            this.goods = goods;
            this.mine = mine;
        }
    }

    /** 0.25.1 (FZ-103): the places the "stores are full" message was shown for since something last fitted there. */
    private static final Set<String> toldFull = new HashSet<>();

    /** On every load. */
    public static void clear() {
        toldFull.clear();
    }

    public static void daily() {
        try {
            run();
        } catch (RuntimeException e) {
            LOG.error("From Zero: mining and suction failed today", e);
        }
    }

    private static void run() {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet == null || fleet.getContainingLocation() == null) return;
        List<Frame> frames = Frames.owned();
        float[] k = strength(frames, Stores.minersWork(State.get().shortages()));
        float work = Stores.work();
        float mine = k[0] * work;
        float siphon = k[1] * work;
        float clouds = k[2] * work;
        if (mine <= 0f && siphon <= 0f) return;
        Modules.Extract e = Modules.get().extract;
        LocationAPI loc = fleet.getContainingLocation();
        List<Source> found = new ArrayList<>();
        if (loc.isHyperspace()) {
            HyperspaceTerrainPlugin h = Misc.getHyperspaceTerrainPlugin();
            if (clouds > 0f && e.clouds > 0f && h != null && h.isInClouds(fleet)) {
                found.add(new Source(CLOUDS_KEY, "hyperspace clouds", e.cloudDays, volatiles(e, e.clouds, clouds), false));
            }
            // 0.24.0 (FZ-100, Abyssal siphons): every suction device also draws in deep hyperspace.
            if (siphon > 0f && !e.abyss.isEmpty() && fromzero.research.Perks.on("abyss") && Misc.isInAbyss(fleet)) {
                found.add(new Source(ABYSS_KEY, "the abyss", e.abyssDays, visit(e, e.abyss, siphon), false));
            }
        } else {
            for (PlanetAPI p : loc.getPlanets()) {
                if (p.isStar()) continue;
                if (Misc.getDistance(fleet, p) - p.getRadius() - fleet.getRadius() > e.range) continue;
                MarketAPI market = p.getMarket();
                // Someone else's colony is not ours to strip.
                if (market != null && !market.isPlanetConditionMarketOnly() && !market.isPlayerOwned()) continue;
                // 0.27.0 (FZ-112): what an unsurveyed planet holds is not known yet.
                if (market != null && market.isPlanetConditionMarketOnly()
                        && market.getSurveyLevel() != MarketAPI.SurveyLevel.FULL) continue;
                Set<String> conditions = conditions(market);
                if (p.isGasGiant()) {
                    if (siphon > 0f) {
                        found.add(new Source(p.getId(), p.getName(), e.planetDays,
                                visit(e, gasGiantSuction(e, conditions), siphon), false));
                    }
                } else if (mine > 0f) {
                    Map<String, Float> g = visit(e, planetMining(e, conditions), mine);
                    if (!g.isEmpty()) found.add(new Source(p.getId(), p.getName(), e.planetDays, g, true));
                }
            }
            for (CampaignTerrainAPI t : loc.getTerrainCopy()) {
                String type = t.getType();
                boolean belt = Terrain.ASTEROID_BELT.equals(type);
                boolean field = Terrain.ASTEROID_FIELD.equals(type);
                boolean nebula = Terrain.NEBULA.equals(type);
                if (!belt && !field && !nebula) continue;
                if (t.getPlugin() == null || !t.getPlugin().containsEntity(fleet)) continue;
                if ((belt || field) && mine > 0f) {
                    found.add(new Source(t.getId(), belt ? "an asteroid belt" : "an asteroid field", e.beltDays,
                            visit(e, belt ? e.belt : e.field, mine), true));
                }
                if (nebula && siphon > 0f && e.nebula > 0f) {
                    found.add(new Source(t.getId(), "the nebula", e.nebulaDays, volatiles(e, e.nebula, siphon), false));
                }
            }
        }
        if (found.isEmpty()) return;
        Map<String, Long> rested = State.get().extracted();
        for (Source s : found) {
            Long last = rested.get(s.key);
            float days = s.mine ? mineRest(s.days) : s.days;
            if (last != null && Global.getSector().getClock().getElapsedDaysSince(last) < days) continue;
            Stores.Gathered got = Stores.gather(s.goods);
            Map<String, Float> took = got.all();
            if (took.isEmpty()) {
                if (!toldFull.add(s.key)) continue;
                Global.getSector().getCampaignUI().addMessage((s.mine ? "Your mining drones" : "Your suction devices")
                        + " found " + list(s.goods) + " at " + s.name + ", but " + Stores.noRoom(s.goods) + "." + hint(s.goods));
                continue;
            }
            toldFull.remove(s.key);
            fromzero.Milestones.add("gathered", sum(took));
            rested.put(s.key, Global.getSector().getClock().getTimestamp());
            boolean full = took.size() < s.goods.size() || sum(took) < sum(s.goods) - 0.5f;
            Global.getSector().getCampaignUI().addMessage((s.mine ? "Your mining drones" : "Your suction devices")
                    + (s.mine ? " brought back " : " collected ") + list(took) + " from " + s.name + "."
                    + (got.cargo.isEmpty() ? "" : got.stores.isEmpty() ? " All of it went to your cargo hold."
                            : " " + list(got.cargo) + " went to your cargo hold.")
                    + (full ? " " + com.fs.starfarer.api.util.Misc.ucFirst(Stores.noRoom(s.goods)) + "." : ""));
        }
    }

    /** How long a mined place rests: 0.25.0 (FZ-101), half as long with Harvester swarms. */
    public static float mineRest(float days) {
        return days * (1f - Math.max(0f, Math.min(0.9f, fromzero.research.Research.bonus("harvest"))));
    }

    private static Set<String> conditions(MarketAPI market) {
        Set<String> out = new HashSet<>();
        if (market == null) return out;
        for (MarketConditionAPI c : market.getConditions()) out.add(c.getId());
        return out;
    }

    private static float sum(Map<String, Float> goods) {
        float s = 0f;
        for (float v : goods.values()) s += v;
        return s;
    }

    /** 1.13.0 (FZ-145): what to do about full stores, while a good has no maximum and no Trading Post sells it. */
    private static String hint(Map<String, Float> goods) {
        if (Stores.selling()) return "";
        List<String> names = new ArrayList<>();
        for (String id : goods.keySet()) if (Stores.max(id) < 0f) names.add(Stores.name(id));
        return names.isEmpty() ? "" : " If you set a maximum for " + and(names)
                + " on the Stores page, the rest goes to your cargo hold.";
    }

    /** "food, metals and ore". */
    static String and(List<String> parts) {
        int n = parts.size();
        return n < 2 ? String.join("", parts) : String.join(", ", parts.subList(0, n - 1)) + " and " + parts.get(n - 1);
    }

    /** "140 ore and 60 rare ore". */
    public static String list(Map<String, Float> goods) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, Float> g : goods.entrySet()) {
            parts.add(fromzero.req.Requirement.num(g.getValue()) + " " + Stores.name(g.getKey()));
        }
        return and(parts);
    }
}
