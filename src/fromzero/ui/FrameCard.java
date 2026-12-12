package fromzero.ui;

import java.awt.Color;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.util.Misc;

import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.req.Player;
import fromzero.req.Requirements;

/** The frame sheet shared by the Frames page, the Yard page and the frame merchant's screen. */
final class FrameCard {

    static final float ROW_H = 24f;
    static final float PROP_NAME_W = 150f;
    static final float GRADE_W = 36f;
    static final float VALUE_W = 70f;

    /** Something added at the end of a property row, such as an Improve button. */
    interface RowExtra {
        void add(String property, float x, float y);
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

    static Color gradeColor(int g) {
        if (g >= 5) return Misc.getPositiveHighlightColor();
        if (g <= 1) return Misc.getNegativeHighlightColor();
        return Misc.getHighlightColor();
    }

    /** The picture in a dark box. */
    static void picture(Canvas c, Catalog.Model m, float x, float y, float w, float h) {
        c.box(x, y, w, h);
        c.picture(art(m), x + 8f, y + 8f, w - 16f, h - 16f);
    }

    /**
     * Model, tier, properties and traits from {@code y} down. Returns the y below it. {@code extra} may add a control
     * at the end of each property row.
     */
    static float sheet(Canvas c, float x, float y, float w, Catalog.Model m, List<String> traits,
            Map<String, Integer> steps, RowExtra extra) {
        Catalog cat = Catalog.get();
        c.highlighted("Tier " + m.tier + " " + m.name + ". " + m.desc, Misc.getTextColor(), Misc.getHighlightColor(), x,
                y, w, "Tier " + m.tier + " " + m.name);
        y += 26f;
        for (Catalog.Property prop : cat.properties.values()) {
            int g = Frame.grade(m, traits, steps, prop.id);
            c.text(prop.name, x, y, PROP_NAME_W);
            c.text(Catalog.grade(g), gradeColor(g), x + PROP_NAME_W, y, GRADE_W);
            float value = Frame.value(m, prop.id, g);
            if (value >= 0) c.text(num(value), x + PROP_NAME_W + GRADE_W, y, VALUE_W);
            c.tip(x, y, PROP_NAME_W + GRADE_W + VALUE_W, ROW_H - 4f, prop.name + ": " + prop.desc);
            if (extra != null) extra.add(prop.id, x + PROP_NAME_W + GRADE_W + VALUE_W + 10f, y - 2f);
            y += ROW_H;
        }
        y += 6f;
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
    static float sheetHeight(int traits) {
        return 26f + Catalog.get().properties.size() * ROW_H + 6f + Math.max(1, traits) * 20f;
    }

    /** A requirement list, one line each, unmet lines in red. Returns the y below it. */
    static float requirements(Canvas c, Requirements r, Player p, float x, float y, float w) {
        for (Requirements.Line l : r.lines(p)) {
            Color col = l.met ? Misc.getTextColor() : Misc.getNegativeHighlightColor();
            c.text((l.depth > 0 ? "    " : "") + "- " + l.text, col, x, y, w);
            y += 19f;
        }
        return y;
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
}
