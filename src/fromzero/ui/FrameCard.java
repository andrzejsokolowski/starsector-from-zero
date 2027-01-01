package fromzero.ui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.util.Misc;

import fromzero.flotilla.Flotilla;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Layout;
import fromzero.req.Player;
import fromzero.req.Requirement;
import fromzero.req.Requirements;

/** The frame sheet shared by the Frames page (its frames and orders) and the frame merchant's screen. */
final class FrameCard {

    /** 0.4.0: a grade badge's side. */
    static final float BADGE = 64f;
    static final float BADGE_GAP = 10f;
    /** 1.14.0 (FZ-152): a fitting slot next to the captain's portrait; two of them are as tall as it. */
    static final float SLOT = 31f;

    /** 0.5.0 (FZ-44): the game's own icons, as in the cargo screen's corner, and From Zero's weight icon. */
    /** 0.21.8 (the author: "use self-made icons ... for the fleet space (cargo, not hauler)"): our crates. */
    static final String CARGO_ICON = "graphics/from_zero/ui/cargo.png";
    /** 0.21.8 (the author: "use self-made icons for stability"): a balance, in place of the Domestic Goods icon. */
    static final String STABILITY_ICON = "graphics/from_zero/ui/stability.png";
    static final String FUEL_ICON = "graphics/ui/icons/fleettab/fuel_24x16.png";
    static final String CREW_ICON = "graphics/ui/icons/fleettab/personnel_24x16.png";
    /** 0.7.0 (FZ-44, the author: "one white box with 2 eyes"): the campaign panel's single supplies box. */
    static final String SUPPLIES_ICON = "graphics/ui/icons/fleettab/supplies16x.png";
    static final String PROFILE_ICON = "graphics/icons/campaign/sensor_profile.png";
    /** 0.7.0: sensor range, the campaign panel's waves. */
    static final String SENSOR_ICON = "graphics/icons/campaign/sensor_strength.png";

    /** 0.7.0: the campaign panel's colors (sampled from its bars and icons): cargo, crew, fuel and sensors. */
    static final Color CARGO_TINT = new Color(232, 230, 196);
    static final Color CREW_TINT = new Color(0, 225, 160);
    static final Color FUEL_TINT = new Color(255, 125, 25);
    static final Color SENSOR_TINT = new Color(0, 221, 158);

    /** The tint an icon gets in a stat line: the game's own colors, white for the rest. */
    static Color tint(String icon) {
        if (CARGO_ICON.equals(icon)) return CARGO_TINT;
        if (CREW_ICON.equals(icon)) return CREW_TINT;
        if (FUEL_ICON.equals(icon)) return FUEL_TINT;
        if (SENSOR_ICON.equals(icon) || PROFILE_ICON.equals(icon)) return SENSOR_TINT;
        return null;
    }

    /** An icon in its color, then text (with {g:..} {r:..} marks). Returns the y under it. */
    static float statLine(Canvas c, String icon, String text, float x, float y, float w) {
        if (icon != null) c.picture(icon, x, y + 1f, 24f, 18f, tint(icon));
        LabelAPI l = c.marked(text, Misc.getTextColor(), x + 30f, y, w - 30f);
        // 0.28.0 (FZ-114): a sentence that needs two rows gets them.
        return y + Math.max(22f, l.autoSizeToWidth(w - 30f).getHeight() + 4f);
    }
    static final String BURN_ICON = "graphics/icons/abilities/travel_drive.png";
    /** 0.8.0: thrust in the drive bubble, the game's Burn Drive system icon. */
    static final String THRUST_ICON = "graphics/icons/hullsys/burn_drive.png";
    static final String WEIGHT_ICON = "graphics/from_zero/ui/weight.png";
    static final String EMBARKED_ICON = "graphics/from_zero/ui/crew.png";

    private FrameCard() {
    }

    static SpriteAPI art(Catalog.Model m) {
        try {
            return Global.getSettings().getSprite("fz_frames", m.art);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The picture in a dark box. */
    static void picture(Canvas c, Catalog.Model m, float x, float y, float w, float h) {
        c.box(x, y, w, h);
        c.picture(art(m), x + 8f, y + 8f, w - 16f, h - 16f);
    }

    /** Landlordsector's grade badge: the grade's color, the letter on top, the property's name under it. */
    static SpriteAPI badge(String property, int grade) {
        String key = property + "_" + Catalog.grade(grade).toLowerCase().replace("+", "plus");
        try {
            return Global.getSettings().getSprite("fz_grades", key);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The graded properties shown as badges: every property but Weight, which is a number. */
    static List<Catalog.Property> badgeProperties() {
        List<Catalog.Property> out = new ArrayList<>();
        for (Catalog.Property p : Catalog.get().properties.values()) if (!Catalog.WEIGHT.equals(p.id)) out.add(p);
        return out;
    }

    /**
     * The number under a badge: fuel per light-year for each 100 weight, the frame's sensor profile (0.19.2), its own
     * supplies a month, its engines' push.
     */
    static String badgeNumber(Catalog.Model m, String property, int g) {
        // 0.9.2: weights are ten times bigger (FZ-61), so the fuel badge shows the number for 100 weight.
        if (Catalog.FUEL.equals(property)) return two(Frame.fuelUse(100f, g));
        // 0.19.4 (FZ-95): with the research bonuses, as the fleet counts them.
        if (Catalog.STEALTH.equals(property)) return num(Frame.profile(m, g) * researchMult(property));
        if (Catalog.MAINTENANCE.equals(property)) return one(Frame.supplies(m, g) * researchMult(property));
        if (Catalog.ENGINES.equals(property)) return num(Frame.thrust(m, g) * researchMult(property));
        return "";
    }

    /** 0.19.4 (FZ-95): the share finished research adds to a grade's number (Baffled drives -20% profile, ...). */
    static float researchShare(String property) {
        String stat = Catalog.STEALTH.equals(property) ? "profile"
                : Catalog.MAINTENANCE.equals(property) ? "supplies"
                : Catalog.ENGINES.equals(property) ? "thrust" : null;
        return stat == null ? 0f : fromzero.research.Research.bonus(stat);
    }

    static float researchMult(String property) {
        return Math.max(0f, 1f + researchShare(property));
    }

    /**
     * 0.19.4 (FZ-95, found in the FZ-94 test: the Barge's card said 90 while it added 72 with Baffled drives): "Research
     * (-20%) brings it to a sensor profile of 72.", or null when no research changes this number.
     */
    static String researchLine(Catalog.Model m, String property, int g) {
        float share = researchShare(property);
        if (share == 0f) return null;
        boolean good = Catalog.ENGINES.equals(property) ? share > 0f : share < 0f;
        String pct = (share > 0f ? "+" : "-") + Math.round(Math.abs(share) * 100f) + "%";
        float mult = researchMult(property);
        String now;
        if (Catalog.STEALTH.equals(property)) now = num(Frame.profile(m, g) * mult);
        else if (Catalog.MAINTENANCE.equals(property)) now = one(Frame.supplies(m, g) * mult);
        else now = num(Frame.thrust(m, g) * mult);
        return "With research (" + (good ? Canvas.green(pct) : Canvas.red(pct)) + "): " + now;
    }

    /**
     * 0.7.0 (the author: "it would be nice to have the letter grading in the modules page"): the badges in a row at
     * {@code size}, each with its tooltip. Returns the y below them.
     */
    static float badges(Canvas c, Frame f, float x, float y, float size, float gap) {
        Catalog.Model m = f.model();
        if (m == null) return y;
        float bx = x;
        for (Catalog.Property prop : badgeProperties()) {
            int g = f.grade(prop.id);
            c.picture(badge(prop.id, g), bx, y, size, size);
            c.tip(bx, y, size, size, gradeLines(m, f.traits(), f.steps(), f, prop.id));
            bx += size + gap;
        }
        return y + size;
    }

    /**
     * 0.7.0 (FZ-55): the frame's specialization line, or how to get one, with every specialization in the tooltip.
     * Returns the y below it.
     */
    static float specializationLine(Canvas c, Frame f, float x, float y, float w) {
        // 1.14.0 (FZ-152): one line each when the frame has two (Dual-Purpose Decks).
        List<Flotilla.Spec> all = Flotilla.specializations(f);
        if (all.isEmpty()) {
            c.text("Specialization: none", Misc.getTextColor(), x, y, w);
            c.tip(x, y, w, 20f, specTip(f, null));
            return y + 22f;
        }
        for (Flotilla.Spec s : all) {
            c.marked("Specialization: " + Canvas.green(specName(s) + ", " + specBonusText(s.spec, s.level)),
                    Misc.getTextColor(), x, y, w);
            c.tip(x, y, w, 20f, specTip(f, s));
            y += 22f;
        }
        return y;
    }

    /** "Tanker 2". */
    static String specName(Flotilla.Spec s) {
        return s.spec.name + " " + s.level;
    }

    /** "+20% fuel". */
    static String specBonusText(fromzero.flotilla.Modules.Specialization sp, int level) {
        return "+" + Math.round(sp.bonus(level) * 100f) + "% " + sp.effect;
    }

    /**
     * How set bonuses work, every one, and this frame's. 0.21.8 (the author: "The specialization tooltip window needs
     * work"): this frame's bonus first, three short rules, the levels once when every kind shares them, then one line a
     * kind (this frame's in green), so no line wraps.
     */
    static String[] specTip(Frame f, Flotilla.Spec s) {
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.get();
        List<String> tip = new ArrayList<>();
        tip.add(s == null ? Canvas.yellow("This frame has no specialization.")
                : Canvas.yellow(specName(s) + ": ") + Canvas.green(specBonusText(s.spec, s.level)) + ".");
        tip.add("");
        tip.add("A frame becomes specialized when it has " + mods.specializationMinModules + " or more modules of the same kind.");
        // 0.15.0 (FZ-71, the author asked why two 1x1 tanks on a 13-cell Crate kept Transport): this frame's numbers.
        int pct = Math.round(mods.specializationSlack * 100f);
        if (f != null) {
            int cells = fromzero.flotilla.Grid.cells(f);
            int slack = (int) Math.ceil(cells * mods.specializationSlack - 1e-6);
            tip.add("Modules of other kinds can take up to " + slack + " of its " + cells + " cells (" + pct + "%).");
        } else {
            tip.add("Modules of other kinds can take up to " + pct + "% of its cells.");
        }
        // 0.18.7 (FZ-92): every module size, XL (level 4) included. 0.22.0 (the author: "Only show the specialization
        // currently active - Dismiss all other ones ... IT should say "Levels": {S}/{M}/{L}/{XL}").
        int sizes = fromzero.flotilla.Modules.sizeCount();
        StringBuilder letters = new StringBuilder();
        for (int i = 0; i < sizes; i++) {
            if (i > 0) letters.append("/");
            letters.append(fromzero.flotilla.Modules.sizeLetter(i));
        }
        tip.add("The level depends on the size of its biggest module of that kind (" + letters + ").");
        if (fromzero.captains.Captains.specLevels() > 0) {
            tip.add(Canvas.green(fromzero.captains.CaptainDefs.get().def(fromzero.captains.Captains.KESSLER).name())
                    + ": that module counts as " + fromzero.captains.Captains.sizes(fromzero.captains.Captains.specLevels()) + " bigger.");
        }
        if (s != null) tip.add("Levels: " + levelsText(s.spec, sizes));
        return tip.toArray(new String[0]);
    }

    /** "+10%/+20%/+35%/+50%": a set bonus at each level up to the biggest module size (S/M/L/XL). */
    private static String levelsText(fromzero.flotilla.Modules.Specialization o, int sizes) {
        StringBuilder lv = new StringBuilder();
        for (int i = 1; i <= Math.min(sizes, o.levels.length); i++) {
            if (i > 1) lv.append("/");
            lv.append("+").append(Math.round(o.bonus(i) * 100f)).append("%");
        }
        return lv.toString();
    }

    /**
     * 0.18.7 (FZ-69, the Frames page showed C where the Modules page showed B): an owned frame's grade with its captain's
     * shift, as {@link Frame#grade(String)} gives it everywhere else; a model's (merchant, order) from traits and steps.
     */
    static int gradeOf(Catalog.Model m, List<String> traits, Map<String, Integer> steps, Frame owned, String property) {
        return owned != null ? owned.grade(property) : Frame.grade(m, traits, steps, property);
    }

    /** The numbers behind a grade, for its tooltip. {@code owned} is the frame with its modules, or null for a model. */
    static String[] gradeLines(Catalog.Model m, List<String> traits, Map<String, Integer> steps, Frame owned,
            String property) {
        Catalog.Property prop = Catalog.get().properties.get(property);
        int g = gradeOf(m, traits, steps, owned, property);
        float frameWeight = Frame.weight(m, gradeOf(m, traits, steps, owned, Catalog.WEIGHT));
        float weight = owned != null ? Flotilla.weight(owned) : frameWeight;
        List<String> out = new ArrayList<>();
        out.add(prop.name + ": " + Catalog.grade(g));
        // 0.22.0 (the author: "Instead just say: "Uses 4 fuel/LY"", "Get rid of "It's modules add none"", "Stop
        // tutorializing things in 3 different places"): each tooltip states its number, nothing more.
        if (Catalog.WEIGHT.equals(property)) {
            out.add("Weight: " + Canvas.red(num(frameWeight)));
            if (owned != null && weight != frameWeight) out.add("With its modules: " + Canvas.red(num(weight)));
        } else if (Catalog.FUEL.equals(property)) {
            out.add("Uses " + one(owned != null ? Flotilla.fuelUse(owned) : Frame.fuelUse(weight, g)) + " fuel/LY.");
        } else if (Catalog.STEALTH.equals(property)) {
            // 0.19.2 (FZ-93): set by the frame's tier (the author asked "by what?" when it said "by the frame's size").
            out.add("Sensor profile: " + num(Frame.profile(m, g)) + " (tier " + Catalog.tierName(m) + ")");
            addIf(out, researchLine(m, property, g));
        } else if (Catalog.MAINTENANCE.equals(property)) {
            out.add("Uses " + one(Frame.supplies(m, g)) + " supplies a month.");
            addIf(out, researchLine(m, property, g));
        } else if (Catalog.ENGINES.equals(property)) {
            out.add("Thrust: " + num(Frame.thrust(m, g)));
            addIf(out, researchLine(m, property, g));
            // 0.22.0 (the author: "show the total net burn updated whenever you add or remove a module under the Engines
            // tooltip instead of the text that's there").
            if (owned != null) addIf(out, fleetBurnLine());
        }
        // 0.26.0 (FZ-105): what a derelict's damage takes off.
        if (owned != null && owned.damaged() && owned.damage.getOrDefault(property, 0) > 0) {
            int lost = owned.damage.get(property);
            out.add("Damage: " + Canvas.red("-" + lost + (lost == 1 ? " grade" : " grades")));
        }
        // 0.13.0 (FZ-46, FZ-64): what the frame's fittings and decisions change, and the number with them.
        if (owned != null) {
            String stat = upgradeStat(property);
            float share = stat == null ? 0f : fromzero.flotilla.Upgrades.get().share(owned, stat);
            if (share != 0f) {
                boolean good = fromzero.flotilla.Upgrades.THRUST.equals(stat) ? share > 0f : share < 0f;
                String pct = (share > 0f ? "+" : "-") + Math.round(Math.abs(share) * 100f) + "%";
                out.add("Fittings and decisions: " + (good ? Canvas.green(pct) : Canvas.red(pct)));
                if (Catalog.STEALTH.equals(property)) out.add("With them: " + num(Flotilla.profile(owned)));
                else if (Catalog.MAINTENANCE.equals(property)) out.add("With them: " + one(Flotilla.supplies(owned)));
                else if (Catalog.ENGINES.equals(property)) out.add("With them: " + num(Flotilla.thrust(owned)));
            }
        }
        // 1.16.0 (FZ-156): Noa Hayami.
        float fast = owned == null || !Catalog.ENGINES.equals(property) ? 1f : fromzero.captains.Captains.thrust(owned);
        if (fast > 1f) {
            out.add(fromzero.captains.Captains.of(owned).name() + ": " + Canvas.green("+" + Math.round((fast - 1f) * 100f) + "%"));
            out.add("Thrust in total: " + num(Flotilla.thrust(owned)));
        }
        return out.toArray(new String[0]);
    }

    private static void addIf(List<String> out, String line) {
        if (line != null) out.add(line);
    }

    /**
     * 0.22.0: "Your fleet's burn is 9 (extra burn +3)." The fleet's burn as the last fleet sync left it; adding or removing a module
     * syncs the fleet ({@code Workshop.refreshFleet}), so it follows. Null outside the campaign or with bubble burn off.
     */
    static String fleetBurnLine() {
        com.fs.starfarer.api.campaign.CampaignFleetAPI fleet = com.fs.starfarer.api.Global.getSector() == null ? null
                : com.fs.starfarer.api.Global.getSector().getPlayerFleet();
        if (fleet == null || !fromzero.Settings.bubbleBurn() || fromzero.hullmods.FleetRules.lastBurn < 0f) return null;
        float thrust = fromzero.hullmods.FleetRules.lastFrameThrust;
        float extra = Flotilla.burnChange(thrust, fromzero.hullmods.FleetRules.lastFrameWeight)
                + fromzero.hullmods.FleetRules.otherBurn(fleet.getStats().getFleetwideMaxBurnMod());
        return "Fleet burn: " + Canvas.yellow(num(fleet.getFleetData().getBurnLevel())) + " (extra burn " + signed(extra) + ")";
    }

    /** "+3" in green, "-1" in red, "+0" plain. */
    static String signed(float v) {
        return v > 0f ? Canvas.green("+" + short1(v)) : v < 0f ? Canvas.red(short1(v)) : "+0";
    }

    /** 0.13.0: the frame number a grade's tooltip shows, as fittings and decisions name it (null for none). */
    static String upgradeStat(String property) {
        if (Catalog.WEIGHT.equals(property)) return fromzero.flotilla.Upgrades.WEIGHT;
        if (Catalog.FUEL.equals(property)) return fromzero.flotilla.Upgrades.FUEL_USE;
        if (Catalog.STEALTH.equals(property)) return fromzero.flotilla.Upgrades.PROFILE;
        if (Catalog.MAINTENANCE.equals(property)) return fromzero.flotilla.Upgrades.SUPPLIES;
        if (Catalog.ENGINES.equals(property)) return fromzero.flotilla.Upgrades.THRUST;
        return null;
    }

    /**
     * Model and tier, the weight, the grade badges and traits from {@code y} down. Returns the y below it. {@code owned}
     * is the frame (its numbers include its modules), or null for a model.
     */
    static float sheet(Canvas c, float x, float y, float w, Catalog.Model m, List<String> traits,
            Map<String, Integer> steps, Frame owned) {
        Catalog cat = Catalog.get();
        String title = "Tier " + Catalog.tierName(m) + " " + m.name;
        // 0.28.0 (FZ-106): a unique frame's rule.
        String desc = m.unique == null ? m.desc : fromzero.frames.Uniques.text(m, owned);
        com.fs.starfarer.api.ui.LabelAPI head = c.highlighted(desc.isEmpty() ? title : title + ". " + desc,
                Misc.getTextColor(), Misc.getHighlightColor(), x, y, w, title);
        // A long description wraps: measure it so the next line sits under it.
        y += Math.max(18f, head.autoSizeToWidth(w).getHeight()) + 8f;
        float frameWeight = Frame.weight(m, gradeOf(m, traits, steps, owned, Catalog.WEIGHT));
        float weight = owned != null ? Flotilla.weight(owned) : frameWeight;
        c.picture(WEIGHT_ICON, x, y, 26f, 26f);
        c.marked(Canvas.red(num(weight)), Misc.getTextColor(), x + 32f, y + 4f, 80f);
        c.tip(x, y, 110f, 26f, gradeLines(m, traits, steps, owned, Catalog.WEIGHT));
        y += 34f;
        float bx = x;
        // 1.14.0 (FZ-152): on your own frames a little smaller, so the captain and the fitting slots fit beside them.
        boolean mine = owned != null && fromzero.frames.Frames.find(owned.id) != null;
        List<Catalog.Property> props = badgeProperties();
        float size = !mine ? BADGE : Math.min(BADGE, (w - BADGE - SLOT - 4f) / props.size() - BADGE_GAP);
        for (Catalog.Property prop : props) {
            int g = gradeOf(m, traits, steps, owned, prop.id);
            c.picture(badge(prop.id, g), bx, y, size, size);
            // 0.8.0 (the author: "can the text under the letter gradings be white instead of gray ... a dark background
            // with white text").
            c.box(bx, y + size + 1f, size, 17f, new Color(0, 0, 0, 230), null);
            c.label(badgeNumber(m, prop.id, g), Color.WHITE, bx, y + size + 1f, size, 17f,
                    com.fs.starfarer.api.ui.Alignment.MID, com.fs.starfarer.api.ui.Fonts.DEFAULT_SMALL);
            c.tip(bx, y, size, size + 18f, gradeLines(m, traits, steps, owned, prop.id));
            bx += size + BADGE_GAP;
        }
        // 1.0.1 (FZ-121): an owned frame's captain, next to its grades. 1.14.0 (FZ-152, the author: "show the slot next to
        // the portrait"): then its fitting slots.
        if (mine) {
            CaptainBoard.portrait(c, owned, x + w - SLOT - 4f - BADGE, y, BADGE);
            UpgradeBoard.slots(c, owned, x + w - SLOT, y, SLOT);
        }
        y += BADGE + 26f;
        if (traits != null) {
            // 0.9.2 (FZ-60, the author: "display them ... as icons, same as landlord sector does it").
            for (String id : traits) {
                Catalog.Trait t = cat.trait(id);
                if (t == null) continue;
                Color col = t.good ? Misc.getPositiveHighlightColor() : Misc.getNegativeHighlightColor();
                traitIcon(c, t, x, y, TRAIT_ICON);
                c.highlighted(t.name, Misc.getGrayColor(), col, x + TRAIT_ICON + 8f, y + 2f, w - TRAIT_ICON - 8f, t.name);
                c.text(t.desc, Misc.getGrayColor(), x + TRAIT_ICON + 8f, y + 18f, w - TRAIT_ICON - 8f);
                y += TRAIT_ICON + 8f;
            }
        }
        // 0.26.0 (FZ-105): a derelict's damage in one line.
        if (owned != null && owned.damaged()) {
            StringBuilder sb = new StringBuilder();
            for (Catalog.Property prop : cat.properties.values()) {
                int lost = owned.damage.getOrDefault(prop.id, 0);
                if (lost > 0) sb.append(sb.length() == 0 ? "" : ", ").append(prop.name).append(" -").append(lost);
            }
            c.highlighted("Damaged: " + sb, Misc.getGrayColor(), Misc.getNegativeHighlightColor(), x, y, w, sb.toString());
            y += 20f;
        }
        // 0.11.0 (FZ-28): an owned frame's captain.
        if (owned != null && fromzero.frames.Frames.find(owned.id) != null) {
            fromzero.captains.Captain cap = fromzero.captains.Captains.of(owned);
            if (cap != null) {
                c.highlighted("Captain: " + cap.name(), Misc.getGrayColor(), Misc.getTextColor(), x, y, w, cap.name());
            } else {
                c.text("No captain.", Misc.getGrayColor(), x, y, w);
            }
            y += 20f;
        }
        return y;
    }

    static final float TRAIT_ICON = 36f;

    /** A trait's icon (graphics category fz_trait_icons), a green or red line under it, its name and line on hover. */
    static void traitIcon(Canvas c, Catalog.Trait t, float x, float y, float size) {
        Color col = t.good ? Misc.getPositiveHighlightColor() : Misc.getNegativeHighlightColor();
        String path = traitIconPath(t.id);
        if (path == null || !c.picture(path, x, y, size, size)) {
            c.box(x, y, size, size, new Color(0, 0, 0, 230), Canvas.CARD_EDGE);
        }
        // Under the icon, not over it: boxes are drawn before pictures.
        c.box(x, y + size + 1f, size, 2f, col, null);
        c.tip(x, y, size, size, (t.good ? Canvas.green(t.name) : Canvas.red(t.name)) + ": " + t.desc);
    }

    static String traitIconPath(String id) {
        try {
            String p = Global.getSettings().getSpriteName("fz_trait_icons", id);
            return p == null || p.isEmpty() ? null : p;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** How tall {@link #sheet} draws with this many traits. */
    static float sheetHeight(int traits) {
        return 44f + 34f + BADGE + 26f + traits * (TRAIT_ICON + 8f);
    }

    // ---- 0.4.0 (FZ-44): costs as icons ----

    static String commodityIcon(String id) {
        try {
            return Global.getSettings().getCommoditySpec(id).getIconName();
        } catch (RuntimeException e) {
            return null;
        }
    }

    static String itemIcon(String id) {
        try {
            return Global.getSettings().getSpecialItemSpec(id).getIconName();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static final float ICON = 26f;

    /**
     * A cost list as the game shows goods: credits with the credit sign, goods and items as their cargo icon with the
     * amount (red when you lack it, the details in the tooltip). Kinds without an icon (feats, level, story points,
     * flags, groups) follow as lines. Returns the height used. 0.26.0: with no player it is a list of goods you get.
     */
    static float costIcons(Canvas c, Requirements r, Player p, float x, float y, float w) {
        float cx = x;
        float cy = y;
        boolean any = false;
        List<Requirement> lines = new ArrayList<>();
        for (Requirement q : r.list()) {
            String icon = null;
            String amount;
            float slot;
            if (q instanceof Requirement.Credits) {
                amount = Misc.getDGSCredits(((Requirement.Credits) q).amount);
                slot = 18f + amount.length() * 8f;
            } else if (q instanceof Requirement.Commodity) {
                icon = commodityIcon(((Requirement.Commodity) q).id);
                amount = num(((Requirement.Commodity) q).amount);
                slot = ICON + 6f + amount.length() * 8f + 12f;
            } else if (q instanceof Requirement.Item) {
                icon = itemIcon(((Requirement.Item) q).id);
                amount = String.valueOf(((Requirement.Item) q).count);
                slot = ICON + 6f + amount.length() * 8f + 12f;
            } else {
                lines.add(q);
                continue;
            }
            if (cx > x && cx + slot > x + w) {
                cx = x;
                cy += ICON + 6f;
            }
            Color col = p == null || q.met(p) ? Misc.getHighlightColor() : Misc.getNegativeHighlightColor();
            float tx = cx;
            if (icon != null) {
                c.picture(icon, cx, cy, ICON, ICON);
                tx = cx + ICON + 4f;
            }
            c.text(amount, col, tx, cy + 4f, slot);
            // 1.12.0 (FZ-144): how much of it is in storage where the fleet is docked.
            String there = p == null || q instanceof Requirement.Credits ? null : q instanceof Requirement.Item
                    ? fromzero.req.GamePlayer.stored(((Requirement.Item) q).id, true)
                    : fromzero.req.GamePlayer.stored(((Requirement.Commodity) q).id, false);
            if (there != null) c.tip(cx, cy, slot - 8f, ICON, q.text(p), "Includes " + there + ".");
            else c.tip(cx, cy, slot - 8f, ICON, p != null ? q.text(p)
                    : fromzero.req.GamePlayer.INSTANCE.commodityName(((Requirement.Commodity) q).id) + ": " + amount);
            cx += slot;
            any = true;
            // 0.8.0 (FZ-57, Kaysaar: "display credits seperatly in its own row and then underneath resources").
            if (q instanceof Requirement.Credits) cx = x + w;
        }
        if (any) cy += ICON + 6f;
        for (Requirement q : lines) {
            Color col = q.met(p) ? Misc.getTextColor() : Misc.getNegativeHighlightColor();
            c.text(q.text(p), col, x, cy, w);
            cy += 19f;
            if (q instanceof Requirement.Group) {
                for (Requirement in : ((Requirement.Group) q).parts()) {
                    c.text("    " + in.text(p), in.met(p) ? Misc.getTextColor() : Misc.getNegativeHighlightColor(), x,
                            cy, w);
                    cy += 19f;
                }
            }
        }
        return cy - y;
    }

    /** Roughly how tall {@link #costIcons} draws (one row of icons plus the lines). */
    static float costHeight(Requirements r, Player p) {
        int icons = 0;
        int lines = 0;
        for (Requirement q : r.list()) {
            if (q instanceof Requirement.Credits || q instanceof Requirement.Commodity || q instanceof Requirement.Item) {
                icons++;
            } else {
                lines++;
                if (q instanceof Requirement.Group) lines += ((Requirement.Group) q).parts().size();
            }
        }
        return (icons > 0 ? 2 * (ICON + 6f) : 0f) + lines * 19f;
    }

    /** Tooltip lines for a requirement list. */
    static String[] tipLines(Requirements r, Player p, String... after) {
        List<Requirements.Line> lines = r.lines(p);
        String[] out = new String[lines.size() + after.length];
        for (int i = 0; i < lines.size(); i++) {
            Requirements.Line l = lines.get(i);
            out[i] = (l.depth > 0 ? "    " : "") + (l.met ? "- " : "- Missing: ") + l.text;
        }
        System.arraycopy(after, 0, out, lines.size(), after.length);
        return out;
    }

    static String num(float v) {
        return fromzero.req.Requirement.num(v);
    }

    static String one(float v) {
        return String.format(java.util.Locale.ROOT, "%.1f", v);
    }

    /** 0.20.0: one decimal, but a whole number without ".0" ("8", "11.7"). */
    static String short1(float v) {
        String s = one(v);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    static String two(float v) {
        return String.format(java.util.Locale.ROOT, "%.2f", v);
    }

    static String three(float v) {
        return String.format(java.util.Locale.ROOT, "%.3f", v);
    }
}
