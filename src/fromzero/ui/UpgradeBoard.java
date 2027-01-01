package fromzero.ui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.util.Misc;

import fromzero.captains.Captain;
import fromzero.captains.Captains;
import fromzero.flotilla.Upgrades;
import fromzero.frames.Frame;
import fromzero.req.GamePlayer;

/**
 * 0.13.0: a frame's fittings (FZ-46) and decisions (FZ-64) on the Frames page. The frame's sheet lists them with a
 * Remove or Lift button each; Add a fitting and Take a decision show every choice in the middle of the page, where the
 * frame's picture is.
 */
final class UpgradeBoard {

    static final String FITTINGS = "fittings";
    static final String DECISIONS = "decisions";
    private static final float ROW = 30f;
    private static final float SIDE = 74f;
    private static final float ICON = 48f;
    /** A fitting's card: the icon, the name, up to three lines of effects and two rows of cost. */
    private static final float FITTING_H = 150f;

    private final FromZeroPage.Panel p;
    /** What the middle of the Frames page shows instead of the frame: {@link #FITTINGS}, {@link #DECISIONS} or null. */
    String picking;
    /** The Remove pressed once: the second press takes the fitting off. */
    private String armed;
    /** Rows of fittings scrolled past (1.14.0: 12 of them don't fit the page), and whether the last one shows. */
    private int skip;
    private boolean end = true;

    UpgradeBoard(FromZeroPage.Panel p) {
        this.p = p;
    }

    // ---- The frame's sheet ----

    /** The Fittings and Decisions sections from {@code y} down. Returns the y below them. */
    float sheet(Frame f, float x, float y, float w) {
        Upgrades u = Upgrades.get();
        int slots = u.fittingSlots(f);
        List<Upgrades.Fitting> on = u.fittingsOn(f);
        List<Upgrades.Fitting> active = u.activeFittings(f);
        p.section("Fittings " + active.size() + " of " + slots, x, y, w);
        // 0.15.0 (FZ-71, the author: "remove "fit or remove them while docked" text to be "Requires dock"").
        // 0.18.7 (FZ-92): the count from fittings.json (one on every tier since 0.18.1, FZ-86), not a fixed sentence.
        p.tip(x, y, w, Canvas.SECTION_H, "Fittings are upgrades that don't take up space in the frame's holds. This frame has room for "
                + (slots == 1 ? "one fitting." : slots + " fittings."), "Requires dock.");
        y += Canvas.SECTION_H + 4f;
        for (Upgrades.Fitting ft : on) {
            icon(ft, x, y, 26f);
            boolean works = active.contains(ft);
            p.text(ft.name, works ? Misc.getTextColor() : Misc.getGrayColor(), x + 34f, y + 4f, w - 34f - SIDE);
            p.tip(x, y, w - SIDE, 26f, fittingTip(ft, f, works));
            String key = "upg_unfit:" + ft.id;
            String why = Upgrades.cannotRemove(f, ft);
            p.button(key, key.equals(armed) ? "Sure?" : "Remove", x + w - SIDE + 4f, y, SIDE - 4f, 26f, why == null);
            float back = Upgrades.refund(f, ft);
            p.tip(x + w - SIDE + 4f, y, SIDE - 4f, 26f, why != null ? why
                    : "Takes it off the frame." + (back > 0f ? " You'll get " + Misc.getDGSCredits(back) + " back." : ""));
            y += ROW;
        }
        if (on.size() < slots) {
            p.toggle("upg_pick:" + FITTINGS, "Add a fitting", x, y, w, 28f, FITTINGS.equals(picking));
            y += 34f;
        }
        y += 4f;

        Captain c = Captains.of(f);
        int dslots = u.decisionSlots(f);
        List<Upgrades.Decision> taken = u.decisionsOn(f);
        p.section("Decisions " + Math.min(taken.size(), dslots) + " of " + dslots, x, y, w);
        p.tip(x, y, w, Canvas.SECTION_H, decisionsHelp(c));
        y += Canvas.SECTION_H + 4f;
        if (c == null) {
            p.text("This frame needs a captain to make decisions.", Misc.getGrayColor(), x, y, w);
            y += 22f;
        }
        for (int i = 0; i < taken.size(); i++) {
            Upgrades.Decision d = taken.get(i);
            boolean holds = i < dslots;
            p.text(d.name, holds ? Misc.getTextColor() : Misc.getGrayColor(), x, y + 4f, w - SIDE);
            List<String> tip = new ArrayList<>(lineTexts(d.effect, f));
            if (!holds) tip.add("This decision isn't working because your captain can't make this many decisions.");
            p.tip(x, y, w - SIDE, 26f, tip.toArray(new String[0]));
            int days = Upgrades.daysLeft(f, d);
            p.button("upg_lift:" + d.id, days > 0 ? days + (days == 1 ? " day" : " days") : "Undo", x + w - SIDE + 4f,
                    y, SIDE - 4f, 26f, days == 0);
            p.tip(x + w - SIDE + 4f, y, SIDE - 4f, 26f, days > 0 ? "You can undo it in " + days
                    + (days == 1 ? " day." : " days.") : "Undoes this decision.");
            y += ROW;
        }
        if (c != null && taken.size() < dslots) {
            p.toggle("upg_pick:" + DECISIONS, "Make a decision", x, y, w, 28f, DECISIONS.equals(picking));
            y += 34f;
        }
        return y + 4f;
    }

    private static String[] decisionsHelp(Captain c) {
        List<String> out = new ArrayList<>();
        out.add("Every decision makes something on this frame better and something else worse.");
        String who = c == null ? "A captain" : c.name();
        // 1.14.0 (FZ-150): one each, and one more with that research.
        out.add(fromzero.research.Perks.on("officerSchool") ? who + " can make two decisions."
                : who + " can make one decision. Research Officer school for one more.");
        out.add("You can't undo a decision for the first " + Math.round(Upgrades.get().lockDays) + " days.");
        return out.toArray(new String[0]);
    }

    // ---- The choices, where the frame's picture was ----

    void chooser(Frame f, float x, float y, float w, float h) {
        p.panelBox(x - 8f, y - 8f, w + 16f, h + 8f);
        boolean fittings = FITTINGS.equals(picking);
        p.heading((fittings ? "Fittings for " : "Decisions for ") + f.name, x, y + 3f, w - 200f);
        p.button("upg_back", "Back to the frame", x + w - 190f, y, 190f, 30f, true);
        y += 40f;
        float gap = 8f;
        int cols = Math.max(2, Math.min(3, (int) ((w + gap) / (340f + gap))));
        float cardW = (w - gap * (cols - 1)) / cols;
        float room = h - 40f;
        if (fittings) {
            List<Upgrades.Fitting> all = new ArrayList<>(Upgrades.get().fittings.values());
            int rows = (all.size() + cols - 1) / cols;
            int fit = (int) ((room + gap) / (FITTING_H + gap));
            // Up and Down take a strip at the bottom once there are more rows than fit.
            if (rows > fit) {
                room -= 32f;
                fit = Math.max(1, (int) ((room + gap) / (FITTING_H + gap)));
            }
            skip = Math.max(0, Math.min(skip, rows - fit));
            end = skip >= rows - fit;
            float cardH = Math.min(FITTING_H + 20f, (room - gap * (fit - 1)) / fit);
            for (int i = skip * cols; i < Math.min(all.size(), (skip + fit) * cols); i++) {
                fittingCard(f, all.get(i), x + (i % cols) * (cardW + gap), y + (i / cols - skip) * (cardH + gap), cardW, cardH);
            }
            if (rows > fit) {
                float by = y + room + 6f;
                p.button("upg_up", "Up", x, by, 80f, 24f, skip > 0);
                p.button("upg_down", "Down", x + 84f, by, 80f, 24f, !end);
                p.text(skip * cols + 1 + " to " + Math.min(all.size(), (skip + fit) * cols) + " of " + all.size(),
                        Misc.getGrayColor(), x + 176f, by + 4f, 200f);
            }
            return;
        }
        // 0.28.0 (FZ-114): no taller than the page has room for.
        int rows = (Upgrades.get().decisions.size() + cols - 1) / cols;
        float cardH = Math.min(104f, (room - gap * (rows - 1)) / rows);
        int i = 0;
        for (Upgrades.Decision d : Upgrades.get().decisions.values()) {
            decisionCard(f, d, x + (i % cols) * (cardW + gap), y + (i / cols) * (cardH + gap), cardW, cardH);
            i++;
        }
    }

    /** The mouse wheel over the choices; false when nothing moves. */
    boolean scroll(int dir) {
        if (!FITTINGS.equals(picking) || (dir > 0 ? skip == 0 : end)) return false;
        skip = Math.max(0, skip - dir);
        return true;
    }

    private void fittingCard(Frame f, Upgrades.Fitting ft, float x, float y, float w, float h) {
        p.box(x, y, w, h);
        icon(ft, x + 10f, y + 10f, ICON);
        float tx = x + 20f + ICON;
        float tw = w - 30f - ICON;
        p.text(ft.name, Canvas.GOLD, tx, y + 10f, tw);
        p.tip(x, y, w, 30f + ICON, ft.name, ft.desc);
        // Long lines wrap: each is measured so the next sits under it.
        float ly = y + 30f;
        for (String line : marked(Upgrades.lines(ft.effect, f))) {
            ly += Math.max(18f, p.marked(line, Misc.getTextColor(), tx, ly, tw).autoSizeToWidth(tw).getHeight()) + 2f;
        }
        String why = Upgrades.cannotFit(f, ft);
        boolean fitted = f.fittings().contains(ft.id);
        float bx = x + w - 110f;
        float by = y + h - 40f;
        if (!Upgrades.known(ft)) {
            p.text(why, Misc.getNegativeHighlightColor(), x + 10f, by - 4f, w - 130f);
        } else if (!fitted) {
            FrameCard.costIcons(p, Upgrades.get().cost(ft, f), GamePlayer.INSTANCE, x + 10f, by - 24f, w - 130f);
        }
        p.button("upg_fit:" + ft.id, fitted ? "Installed" : "Install", bx, by, 100f, 30f, why == null);
        if (why != null && !fitted) p.tip(bx, by, 100f, 30f, why);
    }

    private void decisionCard(Frame f, Upgrades.Decision d, float x, float y, float w, float h) {
        p.box(x, y, w, h);
        // The button next to the name, so the lines below have the card's whole width.
        p.text(d.name, Canvas.GOLD, x + 10f, y + 12f, w - 130f);
        float ly = y + 42f;
        for (String line : marked(Upgrades.lines(d.effect, f))) {
            ly += Math.max(18f, p.marked(line, Misc.getTextColor(), x + 10f, ly, w - 20f).autoSizeToWidth(w - 20f).getHeight()) + 2f;
        }
        String why = Upgrades.cannotTake(f, d);
        boolean taken = f.decisions().contains(d.id);
        float by = y + 8f;
        p.button("upg_take:" + d.id, taken ? "Active" : "Choose", x + w - 110f, by, 100f, 28f, why == null);
        if (why != null && !taken) p.tip(x + w - 110f, by, 100f, 30f, why);
    }

    /** 1.0.2 (FZ-122): Escape takes back a Remove that waits for its second click, else goes back to the frame. */
    boolean onEscape() {
        if (disarm()) return true;
        if (picking == null) return false;
        picking = null;
        return true;
    }

    boolean disarm() {
        if (armed == null) return false;
        armed = null;
        return true;
    }

    // ---- Clicks ----

    /** Handles the page's upgrade actions; false for any other. */
    boolean act(String a) {
        if (!a.startsWith("upg_")) {
            armed = null;
            return false;
        }
        Frame f = p.selectedFrameOrNull();
        if (a.startsWith("upg_pick:")) {
            String what = a.substring(9);
            picking = what.equals(picking) ? null : what;
            armed = null;
            return true;
        }
        if (a.startsWith(SLOT)) {
            picking = FITTINGS.equals(picking) ? null : FITTINGS;
            armed = null;
            return true;
        }
        if ("upg_up".equals(a) || "upg_down".equals(a)) {
            scroll("upg_up".equals(a) ? 1 : -1);
            return true;
        }
        if ("upg_back".equals(a)) {
            picking = null;
            return true;
        }
        if (f == null) return true;
        Upgrades u = Upgrades.get();
        if (a.startsWith("upg_fit:")) {
            Upgrades.Fitting ft = u.fittings.get(a.substring(8));
            if (ft == null) return true;
            String why = Upgrades.cannotFit(f, ft);
            if (why != null) {
                p.say(why, Misc.getNegativeHighlightColor());
            } else if (Upgrades.fit(f, ft)) {
                p.say(ft.name + " installed on " + f.name + ".", Misc.getPositiveHighlightColor());
                if (u.fittingsOn(f).size() >= u.fittingSlots(f)) picking = null;
            }
        } else if (a.startsWith("upg_unfit:")) {
            Upgrades.Fitting ft = u.fittings.get(a.substring(10));
            if (ft == null) return true;
            if (!a.equals(armed)) {
                armed = a;
                return true;
            }
            armed = null;
            float back = Upgrades.refund(f, ft);
            if (Upgrades.remove(f, ft)) {
                p.say(ft.name + " removed from " + f.name + (back > 0f ? ". You got " + Misc.getDGSCredits(back) + " back." : "."),
                        Misc.getHighlightColor());
            }
        } else if (a.startsWith("upg_take:")) {
            Upgrades.Decision d = u.decisions.get(a.substring(9));
            if (d == null) return true;
            String why = Upgrades.cannotTake(f, d);
            if (why != null) {
                p.say(why, Misc.getNegativeHighlightColor());
            } else if (Upgrades.take(f, d)) {
                p.say(d.name + " is now active on " + f.name + ".", Misc.getPositiveHighlightColor());
                if (u.decisionsOn(f).size() >= u.decisionSlots(f)) picking = null;
            }
        } else if (a.startsWith("upg_lift:")) {
            Upgrades.Decision d = u.decisions.get(a.substring(9));
            if (d == null) return true;
            String why = Upgrades.cannotLift(f, d);
            if (why != null) p.say(why, Misc.getNegativeHighlightColor());
            else if (Upgrades.lift(f, d)) p.say(d.name + " is no longer active on " + f.name + ".", Misc.getHighlightColor());
        }
        return true;
    }

    // ---- Bits ----

    private void icon(Upgrades.Fitting ft, float x, float y, float size) {
        String path = iconPath(ft);
        if (path == null || !p.picture(path, x, y, size, size)) {
            p.box(x, y, size, size, new Color(0, 0, 0, 230), Canvas.CARD_EDGE);
        }
    }

    /** The base game hull mod's icon, or null. */
    static String iconPath(Upgrades.Fitting ft) {
        if (ft.hullmod == null) return null;
        try {
            return Global.getSettings().getHullModSpec(ft.hullmod).getSpriteName();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** What a fitting slot's click does on the Frames page. */
    static final String SLOT = "upg_slot:";

    /**
     * 1.14.0 (FZ-152, the author: "show the slot next to the portrait"): the frame's fitting slots, one under the other: the
     * icon of what is in it, or a +. A click opens the fittings.
     */
    static void slots(Canvas c, Frame f, float x, float y, float size) {
        Upgrades u = Upgrades.get();
        List<Upgrades.Fitting> on = u.activeFittings(f);
        for (int i = 0; i < u.fittingSlots(f); i++) {
            float sy = y + i * (size + 2f);
            Upgrades.Fitting ft = i < on.size() ? on.get(i) : null;
            c.button(SLOT + i, ft == null ? "+" : "", x, sy, size, size, true);
            String path = ft == null ? null : iconPath(ft);
            if (path != null) c.picture(path, x + 2f, sy + 2f, size - 4f, size - 4f);
            c.tip(x, sy, size, size, ft == null ? new String[] {"Empty fitting slot", "Click to see the fittings."}
                    : fittingTip(ft, f, true));
        }
    }

    private static String[] fittingTip(Upgrades.Fitting ft, Frame f, boolean works) {
        List<String> out = new ArrayList<>();
        out.add(ft.name + ": " + ft.desc);
        out.addAll(lineTexts(ft.effect, f));
        if (!works) out.add(Canvas.red("This fitting isn't working because the frame doesn't have a slot for it anymore."));
        return out.toArray(new String[0]);
    }

    /** An effect's lines, good ones green and bad ones red, with a period each. */
    private static List<String> lineTexts(Upgrades.Effect e, Frame f) {
        List<String> out = new ArrayList<>();
        for (String s : marked(Upgrades.lines(e, f))) out.add(s + ".");
        return out;
    }

    private static List<String> marked(List<Upgrades.Line> lines) {
        List<String> out = new ArrayList<>();
        for (Upgrades.Line l : lines) out.add(l.good ? Canvas.green(l.text) : Canvas.red(l.text));
        return out;
    }
}
