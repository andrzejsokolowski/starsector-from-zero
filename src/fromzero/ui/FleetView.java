package fromzero.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.combat.MutableStat;
import com.fs.starfarer.api.combat.StatBonus;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.util.Misc;

import fromzero.Settings;
import fromzero.flotilla.Crew;
import fromzero.flotilla.Flotilla;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Frames;
import fromzero.hullmods.FleetRules;

/**
 * The Fleet page (0.5.0, FZ-49): what the frames add up to, the fleet's burn, the embarked crew, and every frame with its
 * modules; a click on a frame opens it on the Frames page.
 *
 * <p>0.8.0 (the author's fourth round): the numbers sit on a dark panel under the game's section headings (Drive bubble,
 * Consumption, Capacity, Sensors, Crew), and the drive bubble is spelled out: thrust, weight, burn, and every other effect
 * on the fleet's burn.
 */
final class FleetView {

    private static final float CARD_W = 150f;
    private static final float CARD_H = 230f;
    private static final float COL_W = 270f;

    /** The frames' pictures, laid out by {@link #build}, drawn with their modules every frame. */
    private static final List<GridView> views = new ArrayList<>();

    private FleetView() {
    }

    static void build(FromZeroPage.Panel p, float top) {
        views.clear();
        float x = 20f;
        float w = COL_W - 20f;
        float y = top + 4f;
        Flotilla.Totals t = Crew.totals();
        float bottom = p.height() - 60f;
        p.panelBox(x - 8f, y - 6f, COL_W, bottom - y + 6f);

        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        float burn = fleet == null ? 0f : fleet.getFleetData().getBurnLevel();
        p.section("Drive bubble", x, y, w);
        y += Canvas.SECTION_H + 6f;
        float thrust0 = FleetRules.lastFrameThrust;
        if (Settings.bubbleBurn() && FleetRules.lastBurn >= 0f) {
            // 0.11.1 (FZ-61 Changes, the author: "another row that would say base burn, and the second one would say
            // ... extra burn"): base burn (7, research, and fleetwide bonuses such as skills), extra burn from thrust over
            // weight, then the burn the fleet moves at.
            float base = FleetRules.lastBase + flatEffects(fleet);
            float ry = y;
            y = line(p, FrameCard.BURN_ICON, "Base burn " + FrameCard.num(base), x, y, w);
            p.tip(x, ry, w, y - ry, baseLines(fleet, base));
            int change = Flotilla.burnChange(thrust0, FleetRules.lastFrameWeight);
            ry = y;
            y = line(p, FrameCard.THRUST_ICON, "Extra burn " + (change > 0 ? Canvas.green("+" + change)
                    : change < 0 ? Canvas.red(String.valueOf(change)) : "+0"), x, y, w);
            p.tip(x, ry, w, y - ry, extraLines(thrust0, FleetRules.lastFrameWeight, change));
        }
        float by = y;
        y = line(p, FrameCard.BURN_ICON, "Burn " + Canvas.yellow(FrameCard.num(burn)), x, y, w);
        // 0.8.0 (the author saw "burn 0" with no idea why: being over capacity multiplies burn by 0): what slows the fleet
        // is named under its burn.
        String slowest = slowedBy(fleet);
        if (slowest != null) {
            com.fs.starfarer.api.ui.LabelAPI l = p.text(slowest, Misc.getNegativeHighlightColor(), x + 30f, y - 2f,
                    w - 30f);
            y += Math.max(18f, l.autoSizeToWidth(w - 30f).getHeight()) + 2f;
        }
        float thrust = FleetRules.lastFrameThrust;
        float weight = FleetRules.lastFrameWeight;
        if (Settings.bubbleBurn() && FleetRules.lastBurn >= 0f) {
            p.tip(x, by, w, y - by, burnLines(fleet, burn, thrust, weight));
            float ty = y;
            y = line(p, FrameCard.THRUST_ICON, "Thrust " + Canvas.green(FrameCard.num(thrust)), x, y, w);
            p.tip(x, ty, w, y - ty, thrustLines(thrust));
            float wy = y;
            y = line(p, FrameCard.WEIGHT_ICON, "Weight " + Canvas.red(FrameCard.num(weight)), x, y, w);
            p.tip(x, wy, w, y - wy, weightLines(weight));
        } else {
            y = line(p, FrameCard.WEIGHT_ICON, "Frames " + Canvas.red(FrameCard.num(t.weight)), x, y, w);
            p.tip(x, by, w, y - by, "Your fleet moves at the burn of its slowest ship, which is " + FrameCard.num(burn) + ".",
                    "Drive bubble burn is turned off in LunaLib.");
        }
        y += 6f;


        // 0.7.0 (FZ-44): supply usage, fuel usage, then storage, crew and fuel capacity, then the sensors.
        p.section("Consumption", x, y, w);
        y += Canvas.SECTION_H + 6f;
        float sy = y;
        y = line(p, FrameCard.SUPPLIES_ICON, FrameCard.one(t.supplies) + " / month", x, y, w);
        y = line(p, FrameCard.FUEL_ICON, FrameCard.one(t.fuelUse) + " / ly", x, y, w);
        p.tip(x, sy, w, y - sy, "The supplies your frames use each month and the fuel they burn per light-year."
                + " Heavier frames burn more fuel.");
        y += 6f;
        p.section("Capacity", x, y, w);
        y += Canvas.SECTION_H + 6f;
        // 0.15.0 (FZ-71): each line says where its number comes from.
        sy = y;
        y = line(p, FrameCard.CARGO_ICON, Canvas.green("+" + FrameCard.num(t.cargo)), x, y, w);
        p.tip(x, sy, w, y - sy, capacityLines(fromzero.flotilla.Modules.CARGO, "Cargo space"));
        sy = y;
        y = line(p, FrameCard.CREW_ICON, Canvas.green("+" + FrameCard.num(t.crew)), x, y, w);
        p.tip(x, sy, w, y - sy, capacityLines(fromzero.flotilla.Modules.CREW, "Crew space"));
        sy = y;
        y = line(p, FrameCard.FUEL_ICON, Canvas.green("+" + FrameCard.num(t.fuel)), x, y, w);
        p.tip(x, sy, w, y - sy, capacityLines(fromzero.flotilla.Modules.FUEL, "Fuel space"));
        y += 6f;
        p.section("Sensors", x, y, w);
        y += Canvas.SECTION_H + 6f;
        sy = y;
        y = line(p, FrameCard.SENSOR_ICON, Canvas.green("+" + FrameCard.num(t.sensor)), x, y, w);
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.get();
        float sensorFull = mods.supportFull(fromzero.flotilla.Modules.SENSOR);
        p.tip(x, sy, w, y - sy, "The sensor range your modules add to your fleet." + (t.sensorSum > sensorFull
                ? " Your Radar Arrays add up to +" + FrameCard.num(t.sensorSum) + ", but everything above +"
                        + FrameCard.num(sensorFull) + " counts for less, so you get +" + FrameCard.num(t.sensor) + "."
                : ""));
        // 0.28.0 (FZ-115): the whole fleet's profile, from its 5 biggest ships or frames, as the game shows it.
        sy = y;
        y = line(p, FrameCard.PROFILE_ICON, FrameCard.num(baseProfile() + Flotilla.sum(FleetRules.lastVisible)), x, y, w);
        p.tip(x, sy, w, y - sy, profileLines());
        // 0.20.0 (FZ-34): what the fleet support modules do for every ship and frame.
        if (t.maintenance > 0 || t.recycle > 0 || t.mixture > 0 || t.salvage > 0) {
            y += 6f;
            p.section("Fleet support", x, y, w);
            y += Canvas.SECTION_H + 6f;
            sy = y;
            java.util.List<String> tip = new java.util.ArrayList<>();
            tip.add("The bonuses your fleet support modules give your whole fleet. The more of the same bonus you have,"
                    + " the less each new module adds.");
            if (t.maintenance > 0) {
                y = line(p, FrameCard.SUPPLIES_ICON, Canvas.green("-" + FrameCard.short1(t.maintenance) + "% supplies"), x, y, w);
                tip.add(supportLine("Monthly supplies for every ship and frame", "-", t.maintenance, t.maintenanceSum,
                        mods.supportFull(fromzero.flotilla.Modules.MAINTENANCE)));
            }
            if (t.recycle > 0) {
                y = line(p, FrameCard.FUEL_ICON, Canvas.green("-" + FrameCard.short1(t.recycle) + "% fuel use"), x, y, w);
                tip.add(supportLine("Fuel use for every ship and frame", "-", t.recycle, t.recycleSum,
                        mods.supportFull(fromzero.flotilla.Modules.RECYCLE)));
            }
            if (t.mixture > 0) {
                y = line(p, FrameCard.THRUST_ICON, Canvas.green("+" + FrameCard.short1(t.mixture) + "% thrust"), x, y, w);
                tip.add(supportLine("Thrust from your frames' engines", "+", t.mixture, t.mixtureSum,
                        mods.supportFull(fromzero.flotilla.Modules.MIXTURE)));
            }
            if (t.salvage > 0) {
                y = line(p, FrameCard.commodityIcon("metals"), Canvas.green("+" + FrameCard.short1(t.salvage) + "% salvage"), x, y, w);
                tip.add(supportLine("Salvage from derelicts, debris and battles", "+", t.salvage, t.salvageSum,
                        mods.supportFull(fromzero.flotilla.Modules.SALVAGE)));
            }
            p.tip(x, sy, w, y - sy, tip.toArray(new String[0]));
        }
        y += 6f;
        p.section("Crew", x, y, w);
        y += Canvas.SECTION_H + 6f;
        sy = y;
        int embarked = Crew.embarked();
        String crew = (embarked < t.needed ? Canvas.red(String.valueOf(embarked)) : String.valueOf(embarked)) + " / "
                + t.needed;
        y = line(p, FrameCard.EMBARKED_ICON, crew, x, y, w);
        p.text("Pay: " + Misc.getDGSCredits(Crew.monthlySalary()) + " a month", Misc.getTextColor(), x, y + 2f, w);
        y += 22f;
        p.tip(x, sy, w, y - sy, "How many embarked crew you have, how many your modules need, and what you pay them each month.");

        // 0.10.0 (FZ-36): research a day and what it goes to.
        if (y + 70f < bottom) {
            y += 6f;
            p.section("Research", x, y, w);
            y += Canvas.SECTION_H + 6f;
            sy = y;
            float rate = fromzero.research.Research.pointsPerDay();
            y = line(p, FrameCard.commodityIcon("gamma_core"), (rate > 0f ? Canvas.green("+" + FrameCard.one(rate))
                    : Canvas.red("0")) + " a day", x, y, w);
            java.util.List<fromzero.research.ResearchJob> q = fromzero.research.Research.queue();
            String now = q.isEmpty() ? "The queue is empty." : fromzero.research.Research.name(q.get(0));
            com.fs.starfarer.api.ui.LabelAPI l = p.text(now, q.isEmpty() ? Misc.getGrayColor() : Misc.getTextColor(),
                    x, y + 2f, w);
            y += Math.max(20f, l.autoSizeToWidth(w).getHeight()) + 2f;
            p.tip(x, sy, w, y - sy, "How many research points your labs earn each day, and what they're researching now.");
        }

        // 0.15.0 (FZ-31 Changes, the author: "place that drive bubble upgrade on the right permanently"): the drive
        // bubble's tier and its next upgrade on the right, the frames between.
        float rx = p.width() - 20f - BUBBLE_W;
        bubblePanel(p, rx, top + 4f, BUBBLE_W, bottom);
        // The frames.
        float fx = x + COL_W + 16f;
        float fw = rx - 24f - fx;
        int perRow = Math.max(1, (int) ((fw + 10f) / (CARD_W + 10f)));
        int i = 0;
        for (Frame f : Frames.owned()) {
            float cx = fx + (i % perRow) * (CARD_W + 10f);
            float cy = top + 4f + (i / perRow) * (CARD_H + 10f);
            if (cy + CARD_H > p.height() - 60f) break;
            p.toggle("fleetframe:" + f.id, "", cx, cy, CARD_W, CARD_H, false);
            // 0.12.0 (FZ-66): a name wider than the card takes two lines, and the picture makes room for it.
            boolean twoLines = nameWidth(f.name) > CARD_W - 12f;
            float lift = twoLines ? 16f : 0f;
            GridView v = GridView.at(f, cx + 6f, cy + 6f, CARD_W - 12f, CARD_H - 50f - lift);
            if (v != null) {
                v.addPicture(p);
                views.add(v);
            }
            Catalog.Model m = f.model();
            p.label(f.name, Canvas.GOLD, cx + 4f, cy + CARD_H - 42f - lift, CARD_W - 8f, 18f + lift, Alignment.MID,
                    Fonts.DEFAULT_SMALL);
            p.label(m == null ? f.model : m.name, Misc.getGrayColor(), cx + 4f, cy + CARD_H - 23f, CARD_W - 8f, 18f,
                    Alignment.MID, Fonts.DEFAULT_SMALL);
            i++;
        }
    }

    /** 0.15.0: the drive bubble panel's width on the right of the Fleet page. */
    private static final float BUBBLE_W = 330f;

    /** The drive bubble's tier, what it holds, and the next upgrade with its cost and button. */
    private static void bubblePanel(FromZeroPage.Panel p, float x, float y, float w, float bottom) {
        fromzero.frames.Bubble b = fromzero.frames.Bubble.get();
        int now = fromzero.frames.Bubble.now();
        fromzero.req.Player pl = fromzero.req.GamePlayer.INSTANCE;
        p.panelBox(x - 8f, y - 6f, w + 16f, bottom - y + 6f);
        p.section("Drive bubble", x, y, w);
        y += Canvas.SECTION_H + 8f;
        String tier = Catalog.roman(b.maxTier(now));
        // 0.18.4 (FZ-81, "Ratio-based burn"): each tier also raises the base burn.
        String burn = Catalog.get().bubbleBurn > 0f
                ? " It gives a base burn of " + Canvas.yellow(FrameCard.num(Flotilla.bubbleBase(now))) + "." : "";
        com.fs.starfarer.api.ui.LabelAPI l = p.marked("Your drive bubble is tier " + Canvas.yellow(tier)
                + ", so your fleet can hold frames up to tier " + tier + "." + burn, Misc.getTextColor(), x, y, w);
        y += Math.max(18f, l.autoSizeToWidth(w).getHeight()) + 10f;
        if (now >= b.topClass()) {
            p.text("Your drive bubble can't be upgraded any further.", Misc.getGrayColor(), x, y, w);
            return;
        }
        int next = now + 1;
        String nextTier = Catalog.roman(b.maxTier(next));
        fromzero.req.Requirements cost = b.cost(next);
        p.section("Upgrade to tier " + nextTier, x, y, w);
        y += Canvas.SECTION_H + 8f;
        float more = Flotilla.bubbleBase(next) - Flotilla.bubbleBase(now);
        com.fs.starfarer.api.ui.LabelAPI gain = p.marked(more > 0f ? "Your base burn goes up by " + Canvas.green(FrameCard.num(more))
                + ", and your fleet can hold frames up to tier " + nextTier + "."
                : "Your fleet can hold frames up to tier " + nextTier + ".",
                Misc.getTextColor(), x, y, w);
        y += Math.max(18f, gain.autoSizeToWidth(w).getHeight()) + 8f;
        y += FrameCard.costIcons(p, cost, pl, x, y, w) + 8f;
        String why = fromzero.frames.Bubble.cannotUpgrade();
        p.button("fv_bubble_up", "Upgrade to tier " + nextTier, x, y, w, 30f, why == null);
        p.tip(x, y, w, 30f, why != null ? why : "Requires dock.");
    }

    /** The Fleet page's own buttons; false for any other action. */
    static boolean act(FromZeroPage.Panel p, String a) {
        if ("fv_bubble_up".equals(a)) {
            String why = fromzero.frames.Bubble.cannotUpgrade();
            if (why != null) {
                p.say(why, Misc.getNegativeHighlightColor());
            } else if (fromzero.frames.Bubble.upgrade()) {
                p.say("Your drive bubble is now tier " + Catalog.roman(fromzero.frames.Bubble.maxTierNow()) + ".",
                        Misc.getPositiveHighlightColor());
            }
            return true;
        }
        return false;
    }

    /**
     * 0.15.0 (FZ-71, the author: "Weird number: 216 crew space... Probably comes from +20% crew"): where the frames'
     * cargo, crew or fuel space comes from, each module with its base and its bonus.
     */
    private static String[] capacityLines(String effect, String what) {
        List<String> out = new ArrayList<>();
        out.add(what + " your frames add to your fleet:");
        List<Frame> all = Frames.owned();
        int shown = 0;
        int more = 0;
        for (Frame f : all) {
            for (fromzero.flotilla.Module m : f.modules()) {
                fromzero.flotilla.Modules.Type t = m.type();
                fromzero.flotilla.Modules.Family fam = t == null ? null : fromzero.flotilla.Modules.get().family(t.family);
                if (fam == null || !effect.equals(fam.effect)) continue;
                float e = Flotilla.effect(f, m, all);
                float base = t.amount * Flotilla.strength(m);
                String bonus = "";
                if (base > 0f && Math.abs(e - base) >= 0.5f) {
                    int pct = Math.round((e / base - 1f) * 100f);
                    bonus = " (" + FrameCard.num(base) + (pct >= 0 ? " +" : " ") + pct + "%)";
                }
                if (shown++ < 14) out.add("    " + f.name + ", " + t.name + ": +" + FrameCard.num(e) + bonus);
                else more++;
            }
            if (fromzero.flotilla.Modules.FUEL.equals(effect)) {
                float fs = fromzero.flotilla.Upgrades.get().fuelSpace(f);
                if (fs > 0f) {
                    if (shown++ < 14) out.add("    " + f.name + ", fittings: +" + FrameCard.num(fs));
                    else more++;
                }
            }
        }
        if (more > 0) out.add("    and " + more + " more");
        out.add("The bonuses come from synergies, specializations, traits, captains, decisions and research.");
        return out.toArray(new String[0]);
    }
    /**
     * The burn tooltip (0.8.0, the author: "What is the total push? What is the total size? ... am I actually heavy right
     * now?"): the sum line by line in the game's order. 1.3.0 (FZ-81): the base burn, what Sustained Burn adds to it, the
     * extra burn, then what multiplies the lot, such as being over capacity.
     */
    private static String[] burnLines(CampaignFleetAPI fleet, float burn, float thrust, float weight) {
        List<String> out = new ArrayList<>();
        int change = Flotilla.burnChange(thrust, weight);
        float base = FleetRules.lastBase + flatEffects(fleet);
        out.add("Burn " + Canvas.yellow(FrameCard.num(burn)) + ": how fast your fleet travels.");
        out.add("    Base burn: " + FrameCard.num(base));
        StatBonus b = fleet == null ? new StatBonus() : fleet.getStats().getFleetwideMaxBurnMod();
        float ships = fleet == null ? 0f : fleet.getFleetData().getMinBurnLevel();
        for (Map.Entry<String, MutableStat.StatMod> e : b.getPercentBonuses().entrySet()) {
            float v = ships * e.getValue().getValue() / 100f;
            if (v != 0f) out.add("    " + name(e) + ": " + colored((v > 0 ? "+" : "") + FrameCard.short1(v), v > 0));
        }
        out.add("    Extra burn: " + (change >= 0 ? Canvas.green("+" + change) : Canvas.red(String.valueOf(change))));
        for (Map.Entry<String, MutableStat.StatMod> e : b.getMultBonuses().entrySet()) {
            float v = e.getValue().getValue();
            if (v != 1f) out.add("    " + name(e) + ": " + colored("x" + FrameCard.two(v), v > 1f));
        }
        return out.toArray(new String[0]);
    }

    private static float nameWidth(String name) {
        try {
            return Global.getSettings().computeStringWidth(name, Fonts.DEFAULT_SMALL);
        } catch (RuntimeException e) {
            return name.length() * 7f;
        }
    }

    /** What every fleet's sensor profile starts from. */
    private static float baseProfile() {
        return Global.getSettings().getFloat("sensorRangeBase");
    }

    /** 0.28.0 (FZ-115): what makes up the fleet's sensor profile, and what keeps the frames out of it now. */
    private static String[] profileLines() {
        List<String> out = new ArrayList<>();
        List<Flotilla.Profile> seen = FleetRules.lastVisible;
        out.add("Sensor profile " + Canvas.yellow(FrameCard.num(baseProfile() + Flotilla.sum(seen))) + ":");
        out.add("    Every fleet: " + FrameCard.num(baseProfile()));
        for (Flotilla.Profile s : seen) {
            out.add("    " + s.name + (s.frame ? " (frame): " : " (ship): ") + FrameCard.num(s.value));
        }
        out.add("Only your " + Global.getSettings().getInt("maxSensorShips") + " biggest ships or frames count.");
        if (fromzero.research.Perks.silentNow()) {
            out.add(Canvas.green("Silent hulls") + ": your frames don't count while Go Dark is on.");
        } else if (fromzero.research.Perks.sentryNow()) {
            out.add(Canvas.green("Swarm sentries") + ": your frames don't count while your fleet isn't moving.");
        }
        return out.toArray(new String[0]);
    }

    /** 0.11.1: what makes up the base burn: frames.json baseBurn, research, and fleetwide flat bonuses (skills). */
    private static String[] baseLines(CampaignFleetAPI fleet, float base) {
        List<String> out = new ArrayList<>();
        out.add("Base burn " + FrameCard.num(base) + ":");
        int tier = fromzero.frames.Bubble.now();
        boolean byTier = Catalog.get().bubbleBurn > 0f;
        out.add("    Drive bubble" + (byTier ? ", tier " + Catalog.roman(fromzero.frames.Bubble.get().maxTier(tier)) : "")
                + ": " + FrameCard.num(Flotilla.bubbleBase(tier)));
        float research = fromzero.research.Research.bonus("burn");
        if (research != 0f) out.add("    Research: " + Canvas.green("+" + FrameCard.num(research)));
        if (fleet != null) {
            for (Map.Entry<String, MutableStat.StatMod> e : fleet.getStats().getFleetwideMaxBurnMod().getFlatBonuses()
                    .entrySet()) {
                if (FleetRules.EXTRA_BURN.equals(e.getKey())) continue;
                float v = e.getValue().getValue();
                if (v != 0f) out.add("    " + name(e) + ": " + colored((v > 0 ? "+" : "") + FrameCard.short1(v), v > 0));
            }
        }
        out.add(Catalog.get().bubbleBurn > 0f ? "You can raise it with drive bubble upgrades, research and skills."
                : "You can raise it with research and skills.");
        return out.toArray(new String[0]);
    }

    /** 0.11.1: the extra burn from thrust and weight. 0.18.4 (FZ-81): thrust divided by weight. */
    private static String[] extraLines(float thrust, float weight, int change) {
        Catalog c = Catalog.get();
        List<String> out = new ArrayList<>();
        String sign = change >= 0 ? Canvas.green("+" + change) : Canvas.red(String.valueOf(change));
        if (weight <= 0f) {
            out.add("You have no frames, so your extra burn is " + sign + ".");
        } else {
            out.add("Your thrust (" + FrameCard.num(thrust) + ") is " + FrameCard.two(thrust / weight) + " times your weight ("
                    + FrameCard.num(weight) + "), which gives you " + sign + " burn.");
        }
        // 0.22.0 (FZ-81 Changes 3): the steps from frames.json, written as "1.2x +1, 1.65x +2, ...".
        StringBuilder steps = new StringBuilder();
        for (int i = 0; i < c.burnSteps.length; i++) {
            if (i > 0) steps.append(", ");
            steps.append(FrameCard.two(c.burnSteps[i]).replaceAll("0+$", "").replaceAll("\\.$", "")).append("x +").append(i + 1);
        }
        out.add("Thrust over weight: " + steps + ".");
        out.add("If your weight is higher than your thrust, you lose burn in the same steps, down to -" + c.maxBurnLoss + ".");
        return out.toArray(new String[0]);
    }

    /** The sum of the fleetwide flat burn bonuses (skills and the like, not the extra burn), counted into the base burn. */
    private static float flatEffects(CampaignFleetAPI fleet) {
        if (fleet == null) return 0f;
        float sum = 0f;
        for (Map.Entry<String, MutableStat.StatMod> e : fleet.getStats().getFleetwideMaxBurnMod().getFlatBonuses().entrySet()) {
            if (!FleetRules.EXTRA_BURN.equals(e.getKey())) sum += e.getValue().getValue();
        }
        return sum;
    }

    /** 0.9.2 (FZ-61, the author: "display where this thrust comes from"): every frame's engines. */
    private static String[] thrustLines(float thrust) {
        List<String> out = new ArrayList<>();
        out.add("Thrust " + Canvas.green(FrameCard.num(thrust)) + ":");
        for (Frame f : Frames.owned()) {
            Catalog.Model m = f.model();
            out.add("    " + f.name + " (" + (m == null ? f.model : m.name) + ", engines "
                    + Catalog.grade(f.grade(Catalog.ENGINES)) + "): " + Canvas.green(FrameCard.num(Flotilla.thrust(f))));
        }
        // 0.20.0 (FZ-34): Fuel Mixers lift every frame's engines.
        float mix = Flotilla.totals(Frames.owned()).mixture;
        if (mix > 0f) out.add("    Fuel Mixers: " + Canvas.green("+" + FrameCard.short1(mix) + "%") + " on the frames' engines");
        if (Frames.owned().isEmpty()) out.add("    You have no frames.");
        // 0.18.4 (FZ-81): what counts is thrust divided by weight.
        float w = FleetRules.lastFrameWeight;
        if (w > 0f) {
            float r = thrust / w;
            out.add("That's " + (r >= 1f ? Canvas.green(FrameCard.two(r)) : Canvas.red(FrameCard.two(r)))
                    + " times the weight of your frames (" + Canvas.red(FrameCard.num(w)) + ").");
        }
        return out.toArray(new String[0]);
    }

    /** Every frame's weight: the frame and its modules. */
    private static String[] weightLines(float weight) {
        List<String> out = new ArrayList<>();
        out.add("Weight " + Canvas.red(FrameCard.num(weight)) + ":");
        // 0.25.1 (FZ-103, Phase holds): in hyperspace the modules are not in the sum, so they are not in the lines.
        boolean phase = fromzero.research.Perks.phaseNow();
        for (Frame f : Frames.owned()) {
            float own = Flotilla.frameWeight(f);
            float all = Flotilla.weight(f);
            if (phase) {
                out.add("    " + f.name + ": frame " + Canvas.red(FrameCard.num(own)));
                continue;
            }
            out.add("    " + f.name + ": frame " + FrameCard.num(own) + " + modules " + FrameCard.num(all - own) + " = "
                    + Canvas.red(FrameCard.num(all)));
        }
        if (Frames.owned().isEmpty()) out.add("    You have no frames.");
        else if (phase) out.add("    Phase holds: modules weigh nothing in hyperspace.");
        return out.toArray(new String[0]);
    }


    /** The name of the strongest fleetwide effect that lowers burn (a multiplier under 1 or a minus), or null. */
    private static String slowedBy(CampaignFleetAPI fleet) {
        if (fleet == null) return null;
        StatBonus b = fleet.getStats().getFleetwideMaxBurnMod();
        String worst = null;
        float low = 1f;
        for (Map.Entry<String, MutableStat.StatMod> e : b.getMultBonuses().entrySet()) {
            if (e.getValue().getValue() < low) {
                low = e.getValue().getValue();
                worst = name(e);
            }
        }
        if (worst != null) return worst;
        float minus = 0f;
        for (Map.Entry<String, MutableStat.StatMod> e : b.getFlatBonuses().entrySet()) {
            // The extra burn has its own row above.
            if (FleetRules.EXTRA_BURN.equals(e.getKey())) continue;
            if (e.getValue().getValue() < minus) {
                minus = e.getValue().getValue();
                worst = name(e);
            }
        }
        return worst;
    }

    private static String name(Map.Entry<String, MutableStat.StatMod> e) {
        String d = e.getValue().getDesc();
        return d == null || d.isEmpty() ? e.getKey() : d;
    }

    private static String colored(String s, boolean good) {
        return good ? Canvas.green(s) : Canvas.red(s);
    }

    private static String num(Float v) {
        return v == null ? "?" : FrameCard.num(v);
    }

    static void draw(FromZeroPage.Panel p, float alpha) {
        for (GridView v : views) v.drawModules(p, alpha, null);
    }

    /**
     * 0.20.1 (FZ-34 Changes): "Monthly supplies for every ship and frame: -12%." or, past the point where it counts in
     * full, "...: -35.9%. Your modules add up to -37.7%, but everything above -25% counts for less."
     */
    private static String supportLine(String what, String sign, float v, float sum, float full) {
        String head = what + ": " + Canvas.green(sign + FrameCard.short1(v) + "%");
        if (sum <= full) return head + ".";
        return head + ". Your modules add up to " + sign + FrameCard.short1(sum) + "%, but everything above " + sign
                + FrameCard.short1(full) + "% counts for less.";
    }

    private static float line(FromZeroPage.Panel p, String icon, String text, float x, float y, float w) {
        return FrameCard.statLine(p, icon, text, x, y, w);
    }
}
