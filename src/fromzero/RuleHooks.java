package fromzero;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;

import fromzero.req.Requirement;
import fromzero.req.Requirements;

/**
 * 1.10.0 (FZ-140): what the rules of Rule Book - Renewed change here. That mod writes numbers to the sector's memory under
 * {@code $fz_rb_}, this class reads them, and neither mod names the other's code. A key that isn't there changes nothing.
 * The names of the keys are fixed: a saved campaign has them.
 */
public final class RuleHooks {

    public static final String PREFIX = "$fz_rb_";

    /** For the runtime check, which has no sector: key without the prefix to its number. Null in the game. */
    public static Map<String, Float> test;

    private RuleHooks() {
    }

    private static float number(String key, float otherwise) {
        if (test != null) return test.getOrDefault(key, otherwise);
        try {
            if (Global.getSector() == null) return otherwise;
            MemoryAPI m = Global.getSector().getMemoryWithoutUpdate();
            return m != null && m.contains(PREFIX + key) ? m.getFloat(PREFIX + key) : otherwise;
        } catch (RuntimeException e) {
            return otherwise;
        }
    }

    private static boolean flag(String key) {
        return number(key, 0f) > 0.5f;
    }

    private static float mult(String key) {
        return Math.max(0f, number(key, 1f));
    }

    // ---- Frames and modules ----

    /** The frame limit with the rules on it, from the mod's own number. At least 1. */
    public static int frameLimit(int own) {
        if (noFrameLimit()) return Integer.MAX_VALUE;
        int cap = Math.round(number("frames_cap", 0f));
        if (cap > 0) return cap;
        return Math.max(1, own + Math.round(number("frames_add", 0f)));
    }

    public static boolean noFrameLimit() {
        return flag("frames_nolimit");
    }

    /** Credits and goods for frames and modules. */
    public static float cost() {
        return mult("cost_mult");
    }

    /** What a frame sells for and a module scraps for: less when they cost less, never more. */
    public static float worth() {
        return Math.min(1f, cost());
    }

    /** What a frame or a module costs now. */
    public static Requirements cost(Requirements own) {
        return scaled(own, cost(), true);
    }

    /** Days an order takes, from the mod's own number. */
    public static int days(float own) {
        if (oneDay()) return 1;
        return Math.max(1, Math.round(own * mult("time_mult")));
    }

    public static boolean oneDay() {
        return flag("one_day");
    }

    /** Crew-days of work a module takes: with "in 1 day" so few that any Module Fab with crew has it ready the next day. */
    public static float work(float own) {
        return oneDay() ? Math.min(own, 0.01f) : own * mult("time_mult");
    }

    /** The tier of the frame the player gets once, 0 for none. */
    public static int giftTier() {
        return Math.round(number("gift_tier", 0f));
    }

    // ---- Research ----

    public static float research() {
        return mult("research_mult");
    }

    public static float researchGoods() {
        return mult("research_goods_mult");
    }

    /** The highest research tier (0 is Low tech) that is open without its feats and studies; -1 for none. */
    public static int openTiers() {
        return Math.round(number("open_tiers", -1f));
    }

    public static int labCoreDays(int own) {
        return Math.max(1, Math.round(number("lab_core_days", own)));
    }

    public static boolean labCoresLast() {
        return flag("lab_cores_last");
    }

    public static boolean noLabCores() {
        return flag("lab_no_cores");
    }

    // ---- Crew and captains ----

    /** Crew a module needs, from the mod's own number: rounded up, and none only when the rule says no crew. */
    public static int crew(int own) {
        float m = mult("crew_mult");
        if (own <= 0 || m <= 0f) return 0;
        return Math.max(1, (int) Math.ceil(own * m - 0.001f));
    }

    public static float stability(float own, float max) {
        float s = own + number("stability_add", 0f);
        float most = Math.min(max, number("stability_max", max));
        float least = Math.max(0f, number("stability_min", 0f));
        return Math.max(least, Math.min(most, s));
    }

    public static float stabilityAdd() {
        return number("stability_add", 0f);
    }

    /** 0 when no rule holds it down. */
    public static float stabilityMax() {
        return number("stability_max", 0f);
    }

    public static float stabilityMin() {
        return number("stability_min", 0f);
    }

    /** The crew can mutiny at this stability or lower. */
    public static float mutinyAt() {
        return Math.max(0f, number("mutiny_at", 0f));
    }

    /** Grades up (or down, below 0) for new captains. */
    public static int captainShift() {
        return Math.round(number("captain_shift", 0f));
    }

    public static boolean captainsWorst() {
        return flag("captain_worst");
    }

    public static boolean captainsBest() {
        return flag("captain_best");
    }

    // ---- Production and gathering ----

    public static float makes() {
        return mult("make_mult");
    }

    public static float gather() {
        return mult("gather_mult");
    }

    public static float forgeSpeed() {
        return mult("forge_mult");
    }

    public static int shipDMods() {
        return Math.round(number("ship_dmods", 0f));
    }

    public static int shipHullMods() {
        return Math.round(number("ship_hullmods", 0f));
    }

    // ---- Leader ship ----

    /** An upgrade's cost: credits and goods only, its items, feats and ships stay. */
    public static Requirements upgrade(Requirements own) {
        return scaled(own, mult("upgrade_mult"), false);
    }

    public static float furniture() {
        return mult("furniture_mult");
    }

    /** Credits and goods (and items) times {@code mult}; 0 leaves them out, anything else keeps at least 1 of each. */
    public static Requirements scaled(Requirements own, float mult, boolean items) {
        if (own == null || mult == 1f) return own;
        List<Requirement> out = new ArrayList<>();
        for (Requirement r : own.list()) {
            boolean credits = r instanceof Requirement.Credits;
            boolean goods = r instanceof Requirement.Commodity;
            boolean item = items && r instanceof Requirement.Item;
            if (!credits && !goods && !item) {
                out.add(r);
            } else if (mult <= 0f) {
                continue;
            } else if (credits) {
                float c = Math.round(((Requirement.Credits) r).amount * mult / 100f) * 100f;
                if (c > 0f) out.add(new Requirement.Credits(c));
            } else if (goods) {
                Requirement.Commodity c = (Requirement.Commodity) r;
                out.add(new Requirement.Commodity(c.id, Math.max(1, Math.round(c.amount * mult))));
            } else {
                Requirement.Item i = (Requirement.Item) r;
                out.add(new Requirement.Item(i.id, Math.max(1, Math.round(i.count * mult))));
            }
        }
        return new Requirements(out);
    }
}
