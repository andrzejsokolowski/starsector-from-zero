package fromzero.ui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.util.Misc;

import fromzero.flotilla.Flotilla;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Layout;
import fromzero.req.Player;
import fromzero.req.Requirement;
import fromzero.req.Requirements;

/** The frame sheet shared by the Frames page, the Yard page and the frame merchant's screen. */
final class FrameCard {

    /** 0.4.0: a grade badge's side. */
    static final float BADGE = 64f;
    static final float BADGE_GAP = 10f;
    /** Space under a badge for an Improve button. */
    static final float BADGE_EXTRA = 28f;

    /** Something added under each grade badge, such as an Improve button. */
    interface RowExtra {
        void add(String property, float x, float y, float w);
    }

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

    /** The numbers behind a grade, for its tooltip. {@code owned} is the frame with its modules, or null for a model. */
    static String[] gradeLines(Catalog.Model m, List<String> traits, Map<String, Integer> steps, Frame owned,
            String property) {
        Catalog.Property prop = Catalog.get().properties.get(property);
        int g = Frame.grade(m, traits, steps, property);
        float frameWeight = Frame.weight(m, Frame.grade(m, traits, steps, Catalog.WEIGHT));
        float weight = owned != null ? Flotilla.weight(owned) : frameWeight;
        List<String> out = new ArrayList<>();
        out.add(prop.name + ": " + Catalog.grade(g));
        if (Catalog.WEIGHT.equals(property)) {
            out.add("The frame weighs " + num(frameWeight) + ".");
            if (owned != null) out.add("With its modules: " + num(weight) + ".");
        } else if (Catalog.FUEL.equals(property)) {
            out.add(one(Frame.fuelUse(weight, g)) + " fuel per light-year" + (owned != null ? "." : " empty."));
            out.add("Every 10 weight adds " + two(Frame.fuelUse(10f, g)) + ".");
        } else if (Catalog.STEALTH.equals(property)) {
            out.add("Sensor profile " + num(Frame.profile(weight, g)) + (owned != null ? "." : " empty."));
            out.add("Every 10 weight adds " + one(Frame.profile(10f, g)) + ".");
        }
        return out.toArray(new String[0]);
    }

    /**
     * Model, tier, cells, the grade badges and traits from {@code y} down. Returns the y below it. {@code extra} may add
     * a control under each badge. {@code owned} is the frame (its numbers include its modules), or null for a model.
     */
    static float sheet(Canvas c, float x, float y, float w, Catalog.Model m, List<String> traits,
            Map<String, Integer> steps, Frame owned, RowExtra extra) {
        Catalog cat = Catalog.get();
        com.fs.starfarer.api.ui.LabelAPI head = c.highlighted("Tier " + m.tier + " " + m.name + ". " + m.desc,
                Misc.getTextColor(), Misc.getHighlightColor(), x, y, w, "Tier " + m.tier + " " + m.name);
        // A long description wraps: measure it so the next line sits under it.
        y += Math.max(18f, head.autoSizeToWidth(w).getHeight()) + 4f;
        Layout grid = m.grid;
        int bays = grid.bays.size();
        c.text(grid.cells() + " cells" + (bays > 1 ? " in " + bays + " bays" : " in one bay") + ".",
                Misc.getGrayColor(), x, y, w);
        y += 24f;
        float bx = x;
        for (Catalog.Property prop : cat.properties.values()) {
            int g = Frame.grade(m, traits, steps, prop.id);
            c.picture(badge(prop.id, g), bx, y, BADGE, BADGE);
            c.tip(bx, y, BADGE, BADGE, gradeLines(m, traits, steps, owned, prop.id));
            if (extra != null) extra.add(prop.id, bx, y + BADGE + 4f, BADGE + BADGE_GAP - 4f);
            bx += BADGE + BADGE_GAP;
        }
        y += BADGE + (extra != null ? BADGE_EXTRA : 0f) + 8f;
        if (traits == null || traits.isEmpty()) {
            c.text("No traits.", Misc.getGrayColor(), x, y, w);
            y += 20f;
        } else {
            for (String id : traits) {
                Catalog.Trait t = cat.trait(id);
                if (t == null) continue;
                Color col = t.good ? Misc.getPositiveHighlightColor() : Misc.getNegativeHighlightColor();
                c.highlighted(t.name + ": " + t.desc, Misc.getGrayColor(), col, x, y, w, t.name);
                y += 20f;
            }
        }
        return y;
    }

    /** How tall {@link #sheet} draws with this many traits. */
    static float sheetHeight(int traits, boolean extra) {
        return 40f + 24f + BADGE + (extra ? BADGE_EXTRA : 0f) + 8f + Math.max(1, traits) * 20f;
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
     * flags, groups) follow as lines. Returns the height used.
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
            Color col = q.met(p) ? Misc.getHighlightColor() : Misc.getNegativeHighlightColor();
            float tx = cx;
            if (icon != null) {
                c.picture(icon, cx, cy, ICON, ICON);
                tx = cx + ICON + 4f;
            }
            c.text(amount, col, tx, cy + 4f, slot);
            c.tip(cx, cy, slot - 8f, ICON, q.text(p));
            cx += slot;
            any = true;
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

    static String two(float v) {
        return String.format(java.util.Locale.ROOT, "%.2f", v);
    }
}
