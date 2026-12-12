package fromzero.yard;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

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
 * Frame-wright work: frames ordered at your colonies with Heavy Industry, and improvements to frames. Each crew works
 * one job at a time, first in line first, one day of work a day.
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

    /** The highest tier this colony builds: tier 3 with Heavy Industry, every tier with Orbital Works or a nanoforge. */
    public static int maxTier(MarketAPI m) {
        Catalog c = Catalog.get();
        for (Industry i : m.getIndustries()) {
            if (i.getSpec() == null || !i.getSpec().hasTag(com.fs.starfarer.api.impl.campaign.ids.Industries.TAG_HEAVYINDUSTRY)) {
                continue;
            }
            if (c.advancedIndustries.contains(i.getId())) return c.yardAdvancedMaxTier;
            if (i.getSpecialItem() != null && c.advancedItems.contains(i.getSpecialItem().getId())) {
                return c.yardAdvancedMaxTier;
            }
        }
        return c.yardBasicMaxTier;
    }

    // ---- Orders ----

    public static Requirements orderCost(Catalog.Model model) {
        Catalog c = Catalog.get();
        return Requirements.of(new Requirement.Credits(Frames.round(model.price * c.orderPriceMult)))
                .plus(c.tier(model.tier).order);
    }

    public static Job order(Catalog.Model model, MarketAPI yard) {
        if (yard == null || maxTier(yard) < model.tier) return null;
        Catalog.Tier tier = Catalog.get().tier(model.tier);
        Job j = start(orderCost(model), tier.days);
        if (j == null) return null;
        j.kind = Job.ORDER;
        j.model = model.id;
        j.marketId = yard.getId();
        return j;
    }

    // ---- Improvements ----

    /** True when the property can still go up a grade and nothing else is queued on the frame. */
    public static boolean canImprove(Frame f, String property) {
        return f.grade(property) < Catalog.MAX_GRADE && !Frames.busy(f);
    }

    public static Requirements improveCost(Frame f, String property) {
        Catalog c = Catalog.get();
        Catalog.Model m = f.model();
        int next = Math.min(Catalog.MAX_GRADE, f.grade(property) + 1);
        float credits = m.price * c.improvePriceFraction * (1f + c.improveGradeStep * next) * f.improveMult();
        float metals = c.improveMetalsPerTier * m.tier;
        return Requirements.of(new Requirement.Credits(Frames.round(credits)),
                new Requirement.Commodity("metals", Math.round(metals * f.improveMult())));
    }

    public static int improveDays(Frame f) {
        Catalog c = Catalog.get();
        return c.improveDaysBase + c.improveDaysPerTier * f.model().tier;
    }

    public static Job improve(Frame f, String property) {
        if (!canImprove(f, property)) return null;
        Job j = start(improveCost(f, property), improveDays(f));
        if (j == null) return null;
        j.kind = Job.IMPROVE;
        j.frameId = f.id;
        j.property = property;
        return j;
    }

    // ---- The queue ----

    private static Job start(Requirements cost, int days) {
        if (State.get().getCrews() <= 0) return null;
        if (!cost.pay(GamePlayer.INSTANCE)) return null;
        Job j = new Job();
        j.id = State.get().newId("job");
        j.days = days;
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

    /** True while one of the crews works on this job. */
    public static boolean working(Job j) {
        int i = State.get().jobs().indexOf(j);
        return i >= 0 && i < State.get().getCrews();
    }

    public static int busyCrews() {
        return Math.min(State.get().getCrews(), State.get().jobs().size());
    }

    /** Only work that has not started can be cancelled; it gives back everything but story points. */
    public static boolean cancel(Job j) {
        if (j.done > 0 || !State.get().jobs().remove(j)) return false;
        GamePlayer p = GamePlayer.INSTANCE;
        p.addCredits(j.paidCredits);
        for (java.util.Map.Entry<String, Float> e : j.paidGoods().entrySet()) p.addCommodity(e.getKey(), e.getValue());
        for (java.util.Map.Entry<String, Integer> e : j.paidItems().entrySet()) p.addItems(e.getKey(), e.getValue());
        return true;
    }

    /** One day of work for every crew. Called by the clock. */
    public static void daily() {
        List<Job> jobs = State.get().jobs();
        int crews = State.get().getCrews();
        List<Job> finished = new ArrayList<>();
        for (int i = 0; i < jobs.size() && i < crews; i++) {
            Job j = jobs.get(i);
            j.done++;
            if (j.done >= j.days) finished.add(j);
        }
        for (Iterator<Job> it = finished.iterator(); it.hasNext(); ) {
            Job j = it.next();
            jobs.remove(j);
            finish(j);
        }
    }

    private static void finish(Job j) {
        Color hl = Misc.getHighlightColor();
        if (j.isOrder()) {
            Catalog.Model model = Catalog.get().model(j.model);
            if (model == null) return;
            MarketAPI m = Global.getSector().getEconomy().getMarket(j.marketId);
            String where = m == null ? "your colony" : m.getName();
            Frame f = Frames.add(model, null, j.paidCredits, "Built at " + where);
            Global.getSector().getCampaignUI().addMessage("The frame-wrights finished the " + model.name + " " + f.name
                    + " at " + where + ".", Misc.getTextColor(), model.name + " " + f.name, where, hl, hl);
        } else {
            Frame f = Frames.find(j.frameId);
            Catalog.Property p = Catalog.get().properties.get(j.property);
            if (f == null || p == null) return;
            f.steps().put(j.property, (f.steps().containsKey(j.property) ? f.steps().get(j.property) : 0) + 1);
            String grade = Catalog.grade(f.grade(j.property));
            Global.getSector().getCampaignUI().addMessage("The frame-wrights raised the " + p.name.toLowerCase() + " of "
                    + f.name + " to " + grade + ".", Misc.getTextColor(), f.name, grade, hl, hl);
        }
    }

    /** The job's line in the queue, such as "Barge at Corvus IIIa". */
    public static String describe(Job j) {
        if (j.isOrder()) {
            Catalog.Model model = Catalog.get().model(j.model);
            MarketAPI m = Global.getSector().getEconomy().getMarket(j.marketId);
            return (model == null ? j.model : model.name) + " at " + (m == null ? "a lost colony" : m.getName());
        }
        Frame f = Frames.find(j.frameId);
        Catalog.Property p = Catalog.get().properties.get(j.property);
        return (p == null ? j.property : p.name) + " of " + (f == null ? "a frame" : f.name);
    }
}
