package fromzero.yard;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.econ.Industry;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.util.Misc;

import fromzero.State;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Frames;
import fromzero.req.GamePlayer;
import fromzero.req.Requirement;
import fromzero.req.Requirements;
import fromzero.shop.Merchants;

/**
 * Frames ordered at your colonies with Heavy Industry. 0.5.0 (FZ-15): no frame-wright crews; each colony builds one
 * frame at a time, first ordered first, one day of work a day. Orbital Works builds better frames, AoTD's Orbital
 * Skunkworks better still (frames.json yard.bonus). Only models the player has the blueprint of can be ordered.
 */
public final class Yards {

    private Yards() {
    }

    // ---- Where frames can be built ----

    /** Your colonies with Heavy Industry or a building upgraded from it. */
    public static List<MarketAPI> yards() {
        List<MarketAPI> out = new ArrayList<>();
        for (MarketAPI m : Global.getSector().getEconomy().getMarketsCopy()) {
            if (m.isPlayerOwned() && !m.isPlanetConditionMarketOnly() && Merchants.hasHeavyIndustry(m)) out.add(m);
        }
        return out;
    }

    private static List<Industry> heavy(MarketAPI m) {
        List<Industry> out = new ArrayList<>();
        for (Industry i : m.getIndustries()) {
            if (i.getSpec() != null
                    && i.getSpec().hasTag(com.fs.starfarer.api.impl.campaign.ids.Industries.TAG_HEAVYINDUSTRY)) {
                out.add(i);
            }
        }
        return out;
    }

    /** The highest tier this colony builds: tier 3 with Heavy Industry, every tier with Orbital Works or a nanoforge. */
    public static int maxTier(MarketAPI m) {
        Catalog c = Catalog.get();
        for (Industry i : heavy(m)) {
            if (c.advancedIndustries.contains(i.getId())) return c.yardAdvancedMaxTier;
            if (i.getSpecialItem() != null && c.advancedItems.contains(i.getSpecialItem().getId())) {
                return c.yardAdvancedMaxTier;
            }
        }
        return c.yardBasicMaxTier;
    }

    /** What a frame built here gets, or null for plain Heavy Industry. */
    public static Catalog.YardBonus bonus(MarketAPI m) {
        if (m == null) return null;
        Catalog.YardBonus best = null;
        for (Industry i : heavy(m)) {
            Catalog.YardBonus b = Catalog.get().yardBonus.get(i.getId());
            if (b != null && (best == null || b.grades + b.goodTraits > best.grades + best.goodTraits)) best = b;
        }
        return best;
    }

    // ---- Blueprints ----

    public static boolean known(Catalog.Model m) {
        return State.get().frameBlueprints().contains(m.id);
    }

    /** The models you can order, in frames.json order. */
    public static List<Catalog.Model> orderable() {
        List<Catalog.Model> out = new ArrayList<>();
        for (Catalog.Model m : Catalog.get().allModels()) if (known(m)) out.add(m);
        return out;
    }

    public static boolean learn(String modelId) {
        if (Catalog.get().model(modelId) == null || State.get().frameBlueprints().contains(modelId)) return false;
        State.get().frameBlueprints().add(modelId);
        return true;
    }

    // ---- Orders ----

    public static Requirements orderCost(Catalog.Model model) {
        return orderCost(model, null);
    }

    /**
     * What an order takes: credits and the tier's materials. 0.6.0 (FZ-54): a foreman's bonus scales the credits and the
     * metals, or drops rare metals.
     */
    public static Requirements orderCost(Catalog.Model model, Foremen.Def foreman) {
        Catalog c = Catalog.get();
        float creditMult = foreman == null ? 1f : foreman.credits;
        List<Requirement> lines = new ArrayList<>();
        // 0.19.0 (FZ-91): from tier V up an order takes only materials.
        if (c.tier(model.tier).credits) {
            lines.add(new Requirement.Credits(Frames.round(model.price * c.orderPriceMult * creditMult)));
        }
        for (Requirement r : c.tier(model.tier).order.list()) {
            if (foreman != null && r instanceof Requirement.Commodity) {
                Requirement.Commodity m = (Requirement.Commodity) r;
                if (foreman.noRareMetals && "rare_metals".equals(m.id)) continue;
                if ("metals".equals(m.id) && foreman.metals != 1f) {
                    lines.add(new Requirement.Commodity(m.id, Math.round(m.amount * foreman.metals)));
                    continue;
                }
            }
            lines.add(r);
        }
        return Requirements.of(lines.toArray(new Requirement[0]));
    }

    /** Days an order takes, with the foreman's bonus. */
    public static int orderDays(Catalog.Model model, Foremen.Def foreman) {
        float days = Catalog.get().tier(model.tier).days;
        if (foreman != null) days *= foreman.daysMult(model.tier);
        // 0.24.0 (FZ-100, Time-folded workshops): a third of the time (buildSpeed 2).
        days /= Math.max(1f, 1f + fromzero.research.Research.bonus("buildSpeed"));
        return Math.max(1, Math.round(days));
    }

    /**
     * 0.22.0 (the author: "divide frame production time by amount or type of heavy industry. Normal heavy industry = 1x.
     * Civilian heavy production = 0.8x. Orbital works = 1.5x. AOTD upgrades after that = 4x"): days at this colony.
     */
    public static int orderDays(Catalog.Model model, Foremen.Def foreman, MarketAPI yard) {
        return Math.max(1, Math.round(orderDays(model, foreman) / speed(yard)));
    }

    /** How fast this colony's yard builds: frames.json yard.speed by its heavy industry's id (1 for one not listed). */
    public static float speed(MarketAPI m) {
        if (m == null) return 1f;
        float best = 0f;
        for (Industry i : heavy(m)) {
            Float s = Catalog.get().yardSpeed.get(i.getId());
            best = Math.max(best, s == null ? 1f : s);
        }
        return best <= 0f ? 1f : best;
    }

    /** Why this model cannot be ordered at this colony now, or null when it can. */
    public static String cannotOrder(Catalog.Model model, MarketAPI yard) {
        return cannotOrder(model, yard, null);
    }

    public static String cannotOrder(Catalog.Model model, MarketAPI yard, String foremanId) {
        if (yard == null) return "You don't own a colony with Heavy Industry.";
        if (!known(model)) return "You do not have its blueprint.";
        // 0.14.0 (FZ-31): the drive bubble's top tier.
        String bubble = fromzero.frames.Bubble.cannotHold(model);
        if (bubble != null) return bubble;
        String limit = fromzero.frames.Frames.cannotAdd();
        if (limit != null) return limit;
        if (foremanId != null && !Foremen.isHired(foremanId)) return "That foreman does not work for you.";
        if (maxTier(yard) < model.tier) {
            return yard.getName() + " builds up to tier " + Catalog.roman(maxTier(yard)) + ". Orbital Works or a nanoforge builds every"
                    + " tier.";
        }
        if (!orderCost(model, Foremen.def(foremanId)).met(GamePlayer.INSTANCE)) {
            return "You are missing something on the list.";
        }
        return null;
    }

    public static Job order(Catalog.Model model, MarketAPI yard) {
        return order(model, yard, null);
    }

    /** An order at the colony, built by its own yard (foremanId null) or by a hired foreman. */
    public static Job order(Catalog.Model model, MarketAPI yard, String foremanId) {
        if (cannotOrder(model, yard, foremanId) != null) return null;
        Foremen.Def fd = Foremen.def(foremanId);
        Requirements cost = orderCost(model, fd);
        if (!cost.pay(GamePlayer.INSTANCE)) return null;
        Job j = new Job();
        j.id = State.get().newId("job");
        j.kind = Job.ORDER;
        j.model = model.id;
        j.marketId = yard.getId();
        j.foreman = foremanId;
        j.days = orderDays(model, fd, yard);
        for (Requirement r : cost.list()) {
            if (r instanceof Requirement.Credits) j.paidCredits += ((Requirement.Credits) r).amount;
            if (r instanceof Requirement.Commodity) {
                Requirement.Commodity c = (Requirement.Commodity) r;
                Float old = j.paidGoods().get(c.id);
                j.paidGoods().put(c.id, (old == null ? 0f : old) + c.amount);
            }
            if (r instanceof Requirement.Item) {
                Requirement.Item i = (Requirement.Item) r;
                Integer old = j.paidItems().get(i.id);
                j.paidItems().put(i.id, (old == null ? 0 : old) + i.count);
            }
        }
        State.get().jobs().add(j);
        return j;
    }

    /**
     * Who works an order: a colony's own yard builds its orders one at a time; 0.6.0 (FZ-54), a hired foreman builds
     * theirs one at a time, wherever they are.
     */
    static String queueKey(Job j) {
        return j.foreman != null ? "f:" + j.foreman : "m:" + j.marketId;
    }

    /** The orders being worked on: the first one of each colony yard and of each foreman. */
    public static List<Job> working() {
        List<Job> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Job j : State.get().jobs()) {
            if (j.isOrder() && seen.add(queueKey(j))) out.add(j);
        }
        return out;
    }

    public static boolean working(Job j) {
        return working().contains(j);
    }

    /** Days until this order is done, waiting included. */
    public static int daysLeft(Job j) {
        int days = 0;
        String key = queueKey(j);
        for (Job o : State.get().jobs()) {
            if (!o.isOrder() || !key.equals(queueKey(o))) continue;
            days += o.days - o.done;
            if (o == j) break;
        }
        return days;
    }

    /**
     * 0.25.1 (FZ-103): nobody works on this order: its colony is gone, not yours any more, or has no Heavy Industry. It
     * goes on when the colony has it again.
     */
    public static boolean stopped(Job j) {
        MarketAPI m = Global.getSector().getEconomy().getMarket(j.marketId);
        return m == null || !m.isPlayerOwned() || !Merchants.hasHeavyIndustry(m);
    }

    /**
     * Only an order not started yet can be cancelled; it gives back everything paid. 0.25.1 (FZ-103): a stopped one can
     * be too, or it would hold its place in the frame limit for good.
     */
    public static boolean cancel(Job j) {
        if ((j.done > 0 && !stopped(j)) || !State.get().jobs().remove(j)) return false;
        GamePlayer p = GamePlayer.INSTANCE;
        p.addCredits(j.paidCredits);
        for (Map.Entry<String, Float> e : j.paidGoods().entrySet()) p.addCommodity(e.getKey(), e.getValue());
        for (Map.Entry<String, Integer> e : j.paidItems().entrySet()) p.addItems(e.getKey(), e.getValue());
        return true;
    }

    /** One day of work at every colony with an order. Called by the clock. */
    public static void daily() {
        List<Job> done = new ArrayList<>();
        for (Job j : working()) {
            // A colony that lost its Heavy Industry stops until it has it again.
            if (stopped(j)) continue;
            j.done++;
            if (j.done >= j.days) done.add(j);
        }
        for (Job j : done) {
            State.get().jobs().remove(j);
            finish(j);
        }
    }

    /** The finished frame, with the colony's bonus. Public for the console command that finishes orders. */
    public static Frame finish(Job j) {
        Catalog.Model model = Catalog.get().model(j.model);
        if (model == null) return null;
        MarketAPI m = Global.getSector().getEconomy().getMarket(j.marketId);
        String where = m == null ? "your colony" : m.getName();
        Catalog.YardBonus b = bonus(m);
        Foremen.Def fd = Foremen.def(j.foreman);
        Random random = new Random();
        List<String> traits = new ArrayList<>();
        if (b != null && b.goodTraits > 0) traits.addAll(Frames.rollGoodTraits(random, b.goodTraits));
        if (fd != null) traits = foremanTraits(fd, traits, random);
        Frame f = Frames.add(model, traits, j.paidCredits, "Built at " + where);
        Map<String, Integer> steps = steps(b, fd);
        if (!steps.isEmpty()) {
            f.steps = steps;
            // 0.25.1 (FZ-103): Frames.add counted the fleet before the better grades.
            fromzero.flotilla.Workshop.refreshFleet();
        }
        if (fd != null && fd.module != null && fromzero.flotilla.Modules.get().type(fd.module) != null) {
            fromzero.flotilla.Module mod = new fromzero.flotilla.Module();
            mod.id = State.get().newId("module");
            mod.type = fd.module;
            State.get().stock().add(mod);
        }
        Color hl = Misc.getHighlightColor();
        Global.getSector().getCampaignUI().addMessage("The " + model.name + " " + f.name + " is ready at " + where + ".",
                Misc.getTextColor(), model.name + " " + f.name, where, hl, hl);
        return f;
    }

    /** Grade steps from the colony's bonus and the foreman's: every grade from the colony, the listed ones from them. */
    public static Map<String, Integer> steps(Catalog.YardBonus b, Foremen.Def fd) {
        Map<String, Integer> steps = new HashMap<>();
        if (b != null && b.grades != 0) for (String p : Catalog.get().properties.keySet()) steps.put(p, b.grades);
        if (fd != null) {
            for (Map.Entry<String, Integer> e : fd.grades.entrySet()) {
                Integer old = steps.get(e.getKey());
                steps.put(e.getKey(), (old == null ? 0 : old) + e.getValue());
            }
        }
        // 0.10.0: research's Light alloys.
        int lighter = Math.round(fromzero.research.Research.bonus("orderWeight"));
        if (lighter != 0) steps.merge(Catalog.WEIGHT, lighter, Integer::sum);
        return steps;
    }

    /**
     * The foreman's traits on top of the colony's: bad traits (Scrapjaw Nyx) and one coin-flip trait (Lucky Fen), never
     * two on one property.
     */
    static List<String> foremanTraits(Foremen.Def fd, List<String> traits, Random random) {
        List<String> out = new ArrayList<>(traits);
        for (int i = 0; i < fd.badTraits; i++) addTrait(out, false, random);
        if (fd.coinTrait) addTrait(out, random.nextBoolean(), random);
        return out;
    }

    private static void addTrait(List<String> traits, boolean good, Random random) {
        java.util.Set<String> used = new java.util.HashSet<>();
        for (String id : traits) {
            Catalog.Trait t = Catalog.get().trait(id);
            if (t != null) used.addAll(t.shifts.keySet());
        }
        List<Catalog.Trait> pool = new ArrayList<>();
        for (Catalog.Trait t : Catalog.get().traits.values()) {
            if (t.good != good || traits.contains(t.id)) continue;
            boolean clash = false;
            for (String p : t.shifts.keySet()) if (used.contains(p)) clash = true;
            if (!clash) pool.add(t);
        }
        if (!pool.isEmpty()) traits.add(pool.get(random.nextInt(pool.size())).id);
    }

    /** The order's line, such as "Crate at Corvus IIIa" or "Crate at Corvus IIIa, Marta Keel". */
    public static String describe(Job j) {
        Catalog.Model model = Catalog.get().model(j.model);
        MarketAPI m = Global.getSector().getEconomy().getMarket(j.marketId);
        Foremen.Def fd = Foremen.def(j.foreman);
        return (model == null ? j.model : model.name) + " at " + (m == null ? "a lost colony" : m.getName())
                + (fd == null ? "" : ", " + fd.name());
    }
}
