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
        Catalog c = Catalog.get();
        return Requirements.of(new Requirement.Credits(Frames.round(model.price * c.orderPriceMult)))
                .plus(c.tier(model.tier).order);
    }

    /** Why this model cannot be ordered at this colony now, or null when it can. */
    public static String cannotOrder(Catalog.Model model, MarketAPI yard) {
        if (yard == null) return "No colony of yours has Heavy Industry.";
        if (!known(model)) return "You do not have its blueprint.";
        if (maxTier(yard) < model.tier) {
            return yard.getName() + " builds up to tier " + maxTier(yard) + ". Orbital Works or a nanoforge builds every"
                    + " tier.";
        }
        if (!orderCost(model).met(GamePlayer.INSTANCE)) return "You are missing something on the list.";
        return null;
    }

    public static Job order(Catalog.Model model, MarketAPI yard) {
        if (cannotOrder(model, yard) != null) return null;
        Requirements cost = orderCost(model);
        if (!cost.pay(GamePlayer.INSTANCE)) return null;
        Job j = new Job();
        j.id = State.get().newId("job");
        j.kind = Job.ORDER;
        j.model = model.id;
        j.marketId = yard.getId();
        j.days = Catalog.get().tier(model.tier).days;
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

    /** The orders being worked on: each colony's first one. */
    public static List<Job> working() {
        List<Job> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Job j : State.get().jobs()) {
            if (j.isOrder() && seen.add(j.marketId)) out.add(j);
        }
        return out;
    }

    public static boolean working(Job j) {
        return working().contains(j);
    }

    /** Days until this order is done, waiting included. */
    public static int daysLeft(Job j) {
        int days = 0;
        for (Job o : State.get().jobs()) {
            if (!o.isOrder() || !o.marketId.equals(j.marketId)) continue;
            days += o.days - o.done;
            if (o == j) break;
        }
        return days;
    }

    /** Only an order not started yet can be cancelled; it gives back everything paid. */
    public static boolean cancel(Job j) {
        if (j.done > 0 || !State.get().jobs().remove(j)) return false;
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
            MarketAPI m = Global.getSector().getEconomy().getMarket(j.marketId);
            // A colony that lost its Heavy Industry stops until it has it again.
            if (m == null || !m.isPlayerOwned() || !Merchants.hasHeavyIndustry(m)) continue;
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
        List<String> traits = b == null || b.goodTraits <= 0 ? null
                : Frames.rollGoodTraits(new Random(), b.goodTraits);
        Frame f = Frames.add(model, traits, j.paidCredits, "Built at " + where);
        if (b != null && b.grades != 0) {
            Map<String, Integer> steps = new HashMap<>();
            for (String p : Catalog.get().properties.keySet()) steps.put(p, b.grades);
            f.steps = steps;
        }
        Color hl = Misc.getHighlightColor();
        Global.getSector().getCampaignUI().addMessage("The " + model.name + " " + f.name + " is ready at " + where + ".",
                Misc.getTextColor(), model.name + " " + f.name, where, hl, hl);
        return f;
    }

    /** The order's line, such as "Crate at Corvus IIIa". */
    public static String describe(Job j) {
        Catalog.Model model = Catalog.get().model(j.model);
        MarketAPI m = Global.getSector().getEconomy().getMarket(j.marketId);
        return (model == null ? j.model : model.name) + " at " + (m == null ? "a lost colony" : m.getName());
    }
}
