package fromzero.captains;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.econ.MonthlyReport;
import com.fs.starfarer.api.campaign.econ.MonthlyReport.FDNode;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.impl.campaign.shared.SharedData;

import fromzero.Leader;
import fromzero.State;
import fromzero.flotilla.Module;
import fromzero.frames.Frame;
import fromzero.frames.Frames;

/**
 * 0.11.0 (FZ-28, the design: "captains with traits and letter grades like Landlordsector, non-combat traits only ...
 * one captain per frame, hired from a list"): candidates rolled every refreshDays, hired while docked, one per frame.
 */
public final class Captains {

    public static final String REPORT_NODE = "fz_captains_pay";

    private Captains() {
    }

    /** For the runtime check, which has no sector: the captains it pretends are hired. */
    public static List<Captain> testHired;

    public static List<Captain> hired() {
        if (testHired != null) return testHired;
        if (Global.getSector() == null) return new ArrayList<>();
        return State.get().captains();
    }

    public static List<Captain> forHire() {
        return State.get().captainsForHire();
    }

    /** The captain of a frame, or null. */
    public static Captain of(Frame f) {
        if (f == null || f.id == null) return null;
        for (Captain c : hired()) if (f.id.equals(c.frameId)) return c;
        return null;
    }

    /** 1.7.2 (FZ-134, the author: "delete E grade"): captains from an older save who have an E get a D. On every load. */
    public static void settle(List<Captain> list) {
        CaptainDefs d = CaptainDefs.get();
        for (Captain c : list) {
            c.piloting = d.settle(c.piloting);
            c.operations = d.settle(c.operations);
            c.charisma = d.settle(c.charisma);
        }
    }

    /** A skill's grade letter, such as "B". */
    public static String letter(Captain c, String skill) {
        return CaptainDefs.get().letter(c.skill(skill));
    }

    /** Grade steps their captain gives a frame's property: Piloting (fuel and stealth) and traits. */
    public static int gradeShift(Frame f, String property) {
        Captain c = of(f);
        return c == null ? 0 : gradeShift(c, property);
    }

    public static int gradeShift(Captain c, String property) {
        int s = 0;
        for (CaptainDefs.Skill k : CaptainDefs.get().skills.values()) {
            s += skillShift(c, k, property);
        }
        for (String id : c.traits()) {
            CaptainDefs.Trait t = CaptainDefs.get().trait(id);
            Integer v = t == null ? null : t.grades.get(property);
            if (v != null) s += v;
        }
        return s;
    }

    /** One skill's own part of {@link #gradeShift(Captain, String)}. */
    public static int skillShift(Captain c, CaptainDefs.Skill k, String property) {
        int[] steps = k.steps.get(property);
        return steps == null ? 0 : steps[clamp(c.skill(k.id), steps.length)];
    }

    /**
     * 1.11.0 (FZ-142): the share more or less their skills give modules of this family: Operations to Module Fabs and
     * production, Charisma to labs, Berthing and Quarters.
     */
    public static float work(Captain c, String family) {
        float b = 0f;
        for (CaptainDefs.Skill k : CaptainDefs.get().skills.values()) {
            for (CaptainDefs.Work w : k.work) if (w.families.contains(family)) b += share(c, k, w);
        }
        return b;
    }

    /** One effect of a skill at this captain's grade. */
    public static float share(Captain c, CaptainDefs.Skill k, CaptainDefs.Work w) {
        return w.share[clamp(c.skill(k.id), w.share.length)];
    }

    /**
     * 1.11.0 (FZ-142): embarked crew units more or less their Charisma makes room for in the Quarters of this frame. For
     * all of them together, to the nearest whole unit: one by one, 15% of a Quarters (S) with room for 2 would be lost.
     */
    public static int housing(Frame f) {
        Captain c = of(f);
        if (c == null) return 0;
        float sum = 0f;
        for (Module m : f.modules()) {
            if (housesCrew(m)) sum += m.type().amount * work(c, m.type().family);
        }
        return Math.round(sum);
    }

    private static boolean housesCrew(Module m) {
        fromzero.flotilla.Modules.Family fam = m.type() == null ? null
                : fromzero.flotilla.Modules.get().family(m.type().family);
        return fam != null && fromzero.flotilla.Modules.HOUSING.equals(fam.effect);
    }

    /** Charisma's stability for their frame's people, by grade. */
    public static float stability(Captain c) {
        CaptainDefs.Skill k = CaptainDefs.get().skill(CaptainDefs.CHARISMA);
        return k == null || k.stability == null ? 0f : k.stability[clamp(c.charisma, k.stability.length)];
    }

    private static int clamp(int i, int n) {
        return Math.max(0, Math.min(n - 1, i));
    }

    /** The share more (or less) their captain gives a module on a frame: traits and skills. */
    public static float moduleBonus(Frame f, Module m) {
        Captain c = of(f);
        if (c == null || m.type() == null) return 0f;
        float b = housesCrew(m) ? 0f : work(c, m.type().family);
        for (String id : c.traits()) {
            CaptainDefs.Trait t = CaptainDefs.get().trait(id);
            if (t == null) continue;
            b += t.modules;
            Float v = t.families.get(m.type().family);
            if (v != null) b += v;
        }
        return b;
    }

    /** The share more combat readiness recovery every combat ship gets, from captains with a frame. */
    public static float crRecovery() {
        float b = 0f;
        for (Captain c : hired()) {
            if (c.frameId == null || Frames.find(c.frameId) == null) continue;
            for (String id : c.traits()) {
                CaptainDefs.Trait t = CaptainDefs.get().trait(id);
                if (t != null) b += t.crRecovery;
            }
        }
        return b;
    }

    /**
     * How good a captain is: their three grades added up, plus traitScore for each good trait and minus it for each bad
     * one, at least 0. Better captains cost more.
     */
    public static float score(Captain c) {
        CaptainDefs d = CaptainDefs.get();
        float s = c.piloting + c.operations + c.charisma;
        for (String id : c.traits()) {
            CaptainDefs.Trait t = d.trait(id);
            if (t != null) s += t.good ? d.traitScore : -d.traitScore;
        }
        return Math.max(0f, s);
    }

    /** What their quality is worth a month, before pay traits (Greedy, Frugal). */
    private static float basePay(Captain c) {
        CaptainDefs d = CaptainDefs.get();
        return d.payBase * (float) Math.pow(d.payGrowth, score(c));
    }

    /** A captain's pay a month: their quality's, raised or cut by their traits. */
    public static float pay(Captain c) {
        float mult = 1f;
        for (String id : c.traits()) {
            CaptainDefs.Trait t = CaptainDefs.get().trait(id);
            if (t != null) mult += t.pay;
        }
        return Math.round(basePay(c) * Math.max(0f, mult) / 10f) * 10f;
    }

    /** The hiring fee: feeMonths of their quality's pay. */
    public static float fee(Captain c) {
        return Math.round(basePay(c) * CaptainDefs.get().feeMonths / 100f) * 100f;
    }

    public static float monthlyPay() {
        float p = 0f;
        for (Captain c : hired()) p += pay(c);
        return p;
    }

    // ---- The list for hire ----

    /** Every day: a new list when the old one is refreshDays old (or there is none). */
    public static void daily() {
        State s = State.get();
        long now = Global.getSector().getClock().getTimestamp();
        boolean stale = s.captainsRolledAt() == 0L
                || Global.getSector().getClock().getElapsedDaysSince(s.captainsRolledAt()) >= CaptainDefs.get().refreshDays;
        if (stale) {
            roll(new Random());
            s.setCaptainsRolledAt(now == 0L ? 1L : now);
        }
        // A captain whose frame is gone has none.
        for (Captain c : s.captains()) if (c.frameId != null && Frames.find(c.frameId) == null) c.frameId = null;
    }

    public static void roll(Random random) {
        List<Captain> list = forHire();
        list.clear();
        CaptainDefs d = CaptainDefs.get();
        FactionAPI faction = Global.getSector().getFaction(d.faction);
        for (int i = 0; i < d.forHire; i++) {
            Captain c = make(random);
            if (faction != null) {
                PersonAPI p = faction.createRandomPerson(random);
                if (p != null) {
                    p.setRankId("spacer");
                    p.setPostId("fz_frame_captain");
                    c.person = p;
                }
            }
            c.id = State.get().newId("captain");
            list.add(c);
        }
    }

    /** A captain with three rolled grades and random traits, never two on the same thing. No person yet. */
    public static Captain make(Random random) {
        return make(random, 0f);
    }

    /**
     * {@code goodBonus} raises the chance that a trait is a good one (a better headhunter, FZ-65); 0 is the plain odds.
     */
    public static Captain make(Random random, float goodBonus) {
        return make(random, goodBonus, false);
    }

    /**
     * {@code best} (Landlordsector's best headhunters, FZ-65): no bad traits, and each grade the better of two rolls.
     */
    public static Captain make(Random random, float goodBonus, boolean best) {
        CaptainDefs d = CaptainDefs.get();
        Captain c = new Captain();
        c.piloting = grade(d, random, best);
        c.operations = grade(d, random, best);
        c.charisma = grade(d, random, best);
        int count = pick(d.traitCounts, random);
        float good = best ? 1f : Math.max(0f, Math.min(1f, d.goodChance + goodBonus));
        Set<String> used = new HashSet<>();
        for (int i = 0; i < count; i++) addTrait(c, random.nextFloat() < good, used, random);
        return c;
    }

    private static int grade(CaptainDefs d, Random random, boolean best) {
        int g = pick(d.gradeWeights, random);
        if (best) g = Math.max(g, pick(d.gradeWeights, random));
        // 1.10.0 (FZ-140): rules for better or worse captains.
        if (fromzero.RuleHooks.captainsWorst()) return d.shifted(g, -d.grades.size());
        if (fromzero.RuleHooks.captainsBest()) return d.shifted(g, d.grades.size());
        return d.shifted(g, fromzero.RuleHooks.captainShift());
    }

    /** An index picked by its weight. */
    private static int pick(float[] weights, Random random) {
        float total = 0f;
        for (float w : weights) total += w;
        float r = random.nextFloat() * total;
        for (int i = 0; i < weights.length; i++) {
            r -= weights[i];
            if (r < 0f) return i;
        }
        return weights.length - 1;
    }

    private static void addTrait(Captain c, boolean good, Set<String> used, Random random) {
        List<CaptainDefs.Trait> pool = new ArrayList<>();
        for (CaptainDefs.Trait t : CaptainDefs.get().traits.values()) if (t.good == good) pool.add(t);
        while (!pool.isEmpty()) {
            CaptainDefs.Trait t = pool.remove(random.nextInt(pool.size()));
            Set<String> touches = touches(t);
            boolean clash = false;
            for (String x : touches) if (used.contains(x)) clash = true;
            if (clash) continue;
            used.addAll(touches);
            c.traits().add(t.id);
            return;
        }
    }

    /** What a trait changes, so a captain never has two traits on the same thing. */
    public static Set<String> touches(CaptainDefs.Trait t) {
        Set<String> out = new HashSet<>(t.grades.keySet());
        for (String f : t.families.keySet()) out.add("family:" + f);
        if (t.modules != 0) out.add("modules");
        if (t.crRecovery != 0) out.add("cr");
        if (t.pay != 0) out.add("pay");
        return out;
    }

    // ---- Hiring and commanding ----

    /** Why a captain cannot be hired now, or null. */
    public static String cannotHire(Captain c) {
        if (!forHire().contains(c)) return "They aren't for hire anymore.";
        if (Leader.dock() == null) return "You can only hire captains while docked at a market with a spaceport or station.";
        if (Leader.credits() < fee(c)) return "You need " + fromzero.req.Requirement.num(fee(c)) + " credits.";
        return null;
    }

    public static boolean hire(Captain c) {
        if (cannotHire(c) != null) return false;
        Global.getSector().getPlayerFleet().getCargo().getCredits().subtract(fee(c));
        forHire().remove(c);
        fromzero.Milestones.add("captains", 1);
        State.get().captains().add(c);
        // 1.0.1 (FZ-121): they wait without a frame until the player picks them on the Frames page.
        c.frameId = null;
        refresh();
        return true;
    }

    /** Puts a captain on a frame (null: on none); whoever commanded it is left without one. */
    public static void assign(Captain c, String frameId) {
        if (frameId != null) {
            for (Captain o : hired()) if (o != c && frameId.equals(o.frameId)) o.frameId = null;
        }
        c.frameId = frameId;
        refresh();
    }

    /**
     * 1.0.1 (FZ-121, the author: "Just like you assign captains to ships in the base game"): the captain takes a frame.
     * Whoever commanded it takes the captain's old frame, or none, as the base game does with ship officers.
     */
    public static void command(List<Captain> all, Captain c, String to) {
        String home = c.frameId;
        if (to != null) for (Captain o : all) if (o != c && to.equals(o.frameId)) o.frameId = home;
        c.frameId = to;
    }

    public static void command(Captain c, String to) {
        // A frame sold today still has its captain until the next day.
        if (Frames.find(c.frameId) == null) c.frameId = null;
        command(hired(), c, to);
        refresh();
    }

    public static void dismiss(Captain c) {
        State.get().captains().remove(c);
        refresh();
    }

    private static void refresh() {
        if (Global.getSector() != null && Global.getSector().getPlayerFleet() != null) {
            Global.getSector().getPlayerFleet().getFleetData().setSyncNeeded();
        }
    }

    /** Each economy tick: its share of the month's pay, in the monthly report under Fleet. */
    public static void economyTick() {
        float pay = monthlyPay();
        if (pay <= 0f) return;
        float f = 1f / Global.getSettings().getFloat("economyIterPerMonth");
        MonthlyReport report = SharedData.getData().getCurrentReport();
        FDNode fleetNode = report.getNode(MonthlyReport.FLEET);
        fleetNode.name = "Fleet";
        fleetNode.custom = MonthlyReport.FLEET;
        fleetNode.tooltipCreator = report.getMonthlyReportTooltip();
        FDNode node = report.getNode(fleetNode, REPORT_NODE);
        node.name = "Frame captains' pay";
        node.custom = MonthlyReport.OFFICERS;
        node.tooltipCreator = report.getMonthlyReportTooltip();
        node.upkeep += pay * f;
    }
}
