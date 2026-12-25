package fromzero.ui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.util.Misc;

import fromzero.State;
import fromzero.captains.Captain;
import fromzero.captains.CaptainDefs;
import fromzero.captains.Captains;
import fromzero.frames.Frame;
import fromzero.frames.Frames;

/**
 * 0.11.0 (FZ-28): the Captains page. Left: your captains, with their frame and pay. Right: who is for hire, rolled again
 * every refreshDays. 1.0.1 (FZ-121, the author: "hireable from the captain screen, but assigned from a small portrait on
 * each frame under the frames menu"): also the portrait of a frame's captain and the list to pick one from, both on the
 * Frames page.
 */
final class CaptainBoard {

    private static final float M = 20f;
    private static final float CARD_H = 92f;
    private static final float PORTRAIT = 64f;
    /** What {@link UpgradeBoard#picking} says while the Frames page shows {@link #picker}. */
    static final String PICKING = "captain";
    /** Clicking a frame's captain portrait: this and the frame's id. */
    static final String PICK = "cap_pick:";

    private final FromZeroPage.Panel p;
    /** The captain whose Dismiss was pressed once: the second press lets them go. */
    private String armed;
    private int skipHired;
    private int skipHire;
    private int skipPick;
    /** The last captain is in view: the wheel goes no further down. */
    private boolean pickEnd;

    CaptainBoard(FromZeroPage.Panel p) {
        this.p = p;
    }

    void build(float top) {
        float width = p.width();
        float height = p.height() - 60f;
        float colW = (width - 3 * M) / 2f;
        float lx = M;
        float rx = M * 2 + colW;
        float y = top + 4f;

        // ---- Your captains ----
        List<Captain> hired = Captains.hired();
        p.section("Your captains (" + hired.size() + ")", lx, y, colW);
        float ly = y + Canvas.SECTION_H;
        p.panelBox(lx, ly, colW, height - ly);
        ly += 8f;
        if (hired.isEmpty()) {
            p.text("You don't have any captains yet.", Misc.getGrayColor(), lx + 8f, ly, colW - 16f);
        } else {
            p.marked("Pay: " + Canvas.yellow(Misc.getDGSCredits(Captains.monthlyPay())) + " a month", Misc.getTextColor(),
                    lx + 8f, ly, colW - 16f);
            ly += 24f;
            skipHired = Math.max(0, Math.min(skipHired, hired.size() - 1));
            int last = skipHired;
            for (int i = skipHired; i < hired.size(); i++) {
                // Each card is as tall as its traits; one that would not fit waits for Down.
                if (i > skipHired && ly + CARD_H > height - 34f) break;
                ly += card(hired.get(i), lx + 8f, ly, colW - 16f, true, null) + 6f;
                last = i;
            }
            if (skipHired > 0 || last < hired.size() - 1) {
                p.button("cap_up", "Up", lx + 8f, height - 30f, 80f, 24f, skipHired > 0);
                p.button("cap_down", "Down", lx + 92f, height - 30f, 80f, 24f, last < hired.size() - 1);
            }
        }

        // ---- For hire ----
        p.section("For hire", rx, y, colW);
        float ry = y + Canvas.SECTION_H;
        p.panelBox(rx, ry, colW, height - ry);
        ry += 8f;
        State s = State.get();
        if (s.captainsRolledAt() != 0L) {
            float days = CaptainDefs.get().refreshDays
                    - Global.getSector().getClock().getElapsedDaysSince(s.captainsRolledAt());
            p.text("New captains will arrive in " + Math.max(1, Math.round(days)) + " days.", Misc.getGrayColor(), rx + 8f, ry,
                    colW - 16f);
        }
        ry += 24f;
        // 0.11.0 (FZ-65): Landlordsector's headhunters search for captains too.
        for (fromzero.captains.Headhunters.Hunter h : fromzero.captains.Headhunters.hired()) {
            p.box(rx + 8f, ry, colW - 16f, 34f, Canvas.ROW, Canvas.CARD_EDGE);
            if (h.portrait != null) p.picture(h.portrait, rx + 10f, ry + 2f, 30f, 30f);
            p.text(h.name, Misc.getTextColor(), rx + 46f, ry + 8f, colW - 300f);
            p.tip(rx + 46f, ry, colW - 300f, 34f, h.name + " finds captains with "
                    + (h.best ? "no bad traits and better grades." : h.bad < 1f ? "less bad traits."
                            : h.bad > 1f ? "more bad traits." : "the usual traits."));
            float left = fromzero.captains.Headhunters.daysLeft(h);
            float bx = rx + colW - 16f - 230f;
            if (left >= 0f) {
                p.text("Searching: " + Math.max(1, Math.round(left)) + " days left", Misc.getGrayColor(), bx, ry + 8f, 230f);
            } else {
                String why = fromzero.captains.Headhunters.cannotSearch(h);
                p.button("cap_hunt:" + h.id, "Find a captain: " + Misc.getDGSCredits(h.fee) + ", "
                        + Math.round(h.days) + " days", bx, ry + 4f, 230f, 26f, why == null);
                if (why != null) p.tip(bx, ry + 4f, 230f, 26f, why);
            }
            ry += 38f;
        }
        List<Captain> list = Captains.forHire();
        if (list.isEmpty()) p.text("There's nobody to hire right now.", Misc.getGrayColor(), rx + 8f, ry, colW - 16f);
        // A headhunter's find makes the list longer than four: it scrolls like the left column.
        skipHire = Math.max(0, Math.min(skipHire, list.size() - 1));
        int lastHire = skipHire - 1;
        for (int i = skipHire; i < list.size(); i++) {
            if (i > skipHire && ry + CARD_H > height - 34f) break;
            ry += card(list.get(i), rx + 8f, ry, colW - 16f, false, null) + 6f;
            lastHire = i;
        }
        if (skipHire > 0 || lastHire < list.size() - 1) {
            p.button("cap_hup", "Up", rx + 8f, height - 30f, 80f, 24f, skipHire > 0);
            p.button("cap_hdown", "Down", rx + 92f, height - 30f, 80f, 24f, lastHire < list.size() - 1);
        }
    }

    // ---- 1.0.1 (FZ-121): a frame's captain on the Frames page ----

    /**
     * The portrait of a frame's captain as a button, the base game's empty portrait in the player's color when it has none
     * (as on the base game's fleet screen).
     */
    static void portrait(Canvas c, Frame f, float x, float y, float size) {
        Captain cap = Captains.of(f);
        c.button(PICK + f.id, "", x, y, size, size, true);
        String path = cap == null || cap.person == null ? null : cap.person.getPortraitSprite();
        boolean drawn = path != null && c.picture(path, x + 3f, y + 3f, size - 6f, size - 6f);
        if (!drawn) {
            c.picture(Global.getSettings().getSpriteName("misc", "default_portrait"), x + 3f, y + 3f, size - 6f, size - 6f,
                    Misc.getBasePlayerColor());
        }
        List<String> tip = new ArrayList<>();
        if (cap == null) {
            tip.add("No captain");
            tip.add("Click to choose a captain for this frame.");
        } else {
            tip.add(Canvas.yellow(cap.name()));
            StringBuilder skills = new StringBuilder();
            for (CaptainDefs.Skill k : CaptainDefs.get().skills.values()) {
                skills.append(skills.length() == 0 ? "" : ", ").append(k.name).append(' ')
                        .append(Canvas.yellow(Captains.letter(cap, k.id)));
            }
            tip.add(skills.toString());
            for (String id : cap.traits()) {
                CaptainDefs.Trait t = CaptainDefs.get().trait(id);
                if (t != null) tip.add((t.good ? Canvas.green(t.name) : Canvas.red(t.name)) + ": " + t.desc);
            }
            tip.add("Click to choose a different captain.");
        }
        c.tip(x, y, size, size, tip.toArray(new String[0]));
    }

    /** Your captains to pick one for the frame, where its picture was: its own first, then those without a frame. */
    void picker(Frame f, float x, float y, float w, float h) {
        float bottom = y + h;
        p.panelBox(x - 8f, y - 8f, w + 16f, h + 8f);
        p.heading("Captain for " + f.name, x, y + 3f, w - 200f);
        p.button("upg_back", "Back to the frame", x + w - 190f, y, 190f, 30f, true);
        y += 40f;
        List<Captain> list = new ArrayList<>(Captains.hired());
        if (list.isEmpty()) {
            p.text("You don't have any captains yet.", Misc.getTextColor(), x, y + 6f, w - 200f);
            p.button("open_captains", "Hire captains", x + w - 190f, y, 190f, 30f, true);
            return;
        }
        list.sort(java.util.Comparator.comparingInt(c -> f.id.equals(c.frameId) ? 0 : Frames.find(c.frameId) == null ? 1 : 2));
        skipPick = Math.max(0, Math.min(skipPick, list.size() - 1));
        int last = skipPick;
        for (int i = skipPick; i < list.size(); i++) {
            if (i > skipPick && y + CARD_H > bottom - 38f) break;
            y += card(list.get(i), x, y, w, true, f) + 6f;
            last = i;
        }
        pickEnd = last >= list.size() - 1;
        if (skipPick > 0 || !pickEnd) {
            p.button("cap_pup", "Up", x, bottom - 32f, 80f, 24f, skipPick > 0);
            p.button("cap_pdown", "Down", x + 84f, bottom - 32f, 80f, 24f, !pickEnd);
        }
    }

    /** The mouse wheel over {@link #picker}. */
    void scrollPicker(int dir) {
        if (dir > 0 || !pickEnd) skipPick = Math.max(0, skipPick - dir);
    }

    /** Opening the list for another frame starts it from the top. */
    void startPicker() {
        skipPick = 0;
    }

    /**
     * One captain: portrait, name and grade, traits, then their frame (hired) or the fee (for hire). With {@code pick} the
     * button assigns them to that frame instead of dismissing them. Returns its height: at least CARD_H, more when its
     * trait lines wrap.
     */
    private float card(Captain c, float x, float y, float w, boolean hired, Frame pick) {
        if (c.person != null && c.person.getPortraitSprite() != null) {
            p.picture(c.person.getPortraitSprite(), x + 6f, y + 6f, PORTRAIT, PORTRAIT);
        }
        float tx = x + PORTRAIT + 14f;
        float rightW = 210f;
        float tw = w - (tx - x) - rightW - 8f;
        p.text(c.name(), hired ? Misc.getTextColor() : Misc.getGrayColor(), tx, y + 4f, tw);
        // The three grades, as letter boxes with their names, like a ship officer's skills.
        float sx = tx;
        List<float[]> boxes = new ArrayList<>();
        for (CaptainDefs.Skill k : CaptainDefs.get().skills.values()) {
            int grade = c.skill(k.id);
            p.label(CaptainDefs.get().letter(grade), Color.WHITE, sx, y + 26f, 20f, 18f, Alignment.MID, Fonts.DEFAULT_SMALL);
            com.fs.starfarer.api.ui.LabelAPI nl = p.text(k.name, Misc.getGrayColor(), sx + 24f, y + 26f, 90f);
            // Each grade as wide as its name, so the three fit next to the fee.
            float nameW = Math.min(90f, nl.computeTextWidth(k.name) + 4f);
            p.tip(sx, y + 26f, 24f + nameW, 18f, skillTip(c, k));
            boxes.add(new float[] {sx, grade});
            sx += 24f + nameW + 10f;
        }
        float ty = y + 50f;
        if (c.traits().isEmpty()) p.text("They don't have any traits.", Misc.getGrayColor(), tx, ty, tw);
        for (String id : c.traits()) {
            CaptainDefs.Trait t = CaptainDefs.get().trait(id);
            if (t == null) continue;
            String name = t.good ? Canvas.green(t.name) : Canvas.red(t.name);
            com.fs.starfarer.api.ui.LabelAPI l = p.marked(name + ": " + t.desc, Misc.getGrayColor(), tx, ty, tw);
            ty += Math.max(18f, l.autoSizeToWidth(tw).getHeight() + 2f);
        }
        float h = Math.max(CARD_H, ty - y + 6f);
        // Boxes are drawn under labels and pictures, but in the order they are added: the card first, then the grade's.
        boolean current = pick != null && pick.id.equals(c.frameId);
        p.box(x, y, w, h, hired && !current ? Canvas.CARD : Canvas.ROW, current ? Canvas.BTN_EDGE : Canvas.CARD_EDGE);
        for (float[] b : boxes) p.box(b[0], y + 26f, 20f, 18f, gradeColor((int) b[1]), null);

        float bx = x + w - rightW - 6f;
        if (hired) {
            Frame f = c.frameId == null ? null : Frames.find(c.frameId);
            p.text(f == null ? "No frame" : f.name, f == null ? Misc.getGrayColor() : Canvas.GOLD, bx, y + 8f, rightW);
            p.tip(bx, y + 6f, rightW, 22f, f != null ? "Their skills and traits work on " + f.name + "."
                    : pick != null ? "They don't command a frame, so their skills and traits don't do anything."
                    : "They don't command a frame, so their skills and traits don't do anything. To give them one, click a"
                            + " frame's captain portrait on the Frames page.");
            p.marked("Pay " + Canvas.yellow(Misc.getDGSCredits(Captains.pay(c))) + " a month", Misc.getTextColor(), bx,
                    y + 28f, rightW);
            if (current) {
                p.button("cap_off:" + c.id, "Remove", bx, y + h - 32f, rightW, 26f, true);
                p.tip(bx, y + h - 32f, rightW, 26f, "Leaves " + pick.name + " without a captain. " + c.name() + " stays in your fleet.");
            } else if (pick != null) {
                p.button("cap_on:" + c.id, "Assign", bx, y + h - 32f, rightW, 26f, true);
                Captain now = Captains.of(pick);
                if (f != null) {
                    p.tip(bx, y + h - 32f, rightW, 26f, now == null ? f.name + " will be left without a captain."
                            : now.name() + " will take over " + f.name + ".");
                }
            } else {
                boolean sure = c.id.equals(armed);
                p.button("cap_dismiss:" + c.id, sure ? "Let them go?" : "Dismiss", bx, y + h - 32f, rightW, 26f, true);
            }
        } else {
            p.marked("Fee " + Canvas.yellow(Misc.getDGSCredits(Captains.fee(c))), Misc.getTextColor(), bx, y + 8f, rightW);
            p.marked("Pay " + Canvas.yellow(Misc.getDGSCredits(Captains.pay(c))) + " a month", Misc.getTextColor(), bx,
                    y + 28f, rightW);
            String why = Captains.cannotHire(c);
            p.button("cap_hire:" + c.id, "Hire", bx, y + h - 32f, rightW, 26f, why == null);
            if (why != null) p.tip(bx, y + h - 32f, rightW, 26f, why);
        }
        return h;
    }

    /** F to S by place in captains.json (the second was E): red, orange, brown, yellow, green, blue, purple, as the frame grade badges. */
    static Color gradeColor(int index) {
        Color[] c = {new Color(130, 30, 30), new Color(190, 75, 60), new Color(130, 85, 50), new Color(175, 150, 35),
                new Color(70, 150, 70), new Color(60, 120, 200), new Color(140, 80, 190)};
        return c[Math.max(0, Math.min(c.length - 1, index))];
    }

    /** What a skill's grade does: its effect at this grade on their frame. */
    private static String[] skillTip(Captain c, CaptainDefs.Skill k) {
        List<String> out = new ArrayList<>();
        out.add(k.name + " " + CaptainDefs.get().letter(c.skill(k.id)) + ": " + k.desc);
        if (k.property != null) {
            int s = Captains.gradeShift(c, k.property) - traitShift(c, k.property);
            String prop = fromzero.frames.Catalog.get().properties.get(k.property).name;
            out.add(s == 0 ? prop + ": no change." : (s > 0 ? Canvas.green(prop + " " + s + " grade" + (s > 1 ? "s" : "")
                    + " better.") : Canvas.red(prop + " " + (-s) + " grade" + (s < -1 ? "s" : "") + " worse.")));
        }
        if (k.work != null) {
            float wk = Captains.work(c, k);
            out.add(wk == 0f ? "Module Fabs, labs and production: no change." : (wk > 0 ? Canvas.green("Module Fabs, labs and"
                    + " production: +" + Math.round(wk * 100f) + "%.") : Canvas.red("Module Fabs, labs and production: "
                    + Math.round(wk * 100f) + "%.")));
        }
        if (k.stability != null) {
            float st = Captains.stability(c);
            out.add(st == 0f ? "Stability: no change." : (st > 0 ? Canvas.green("Stability +" + Math.round(st) + ".")
                    : Canvas.red("Stability " + Math.round(st) + ".")));
        }
        return out.toArray(new String[0]);
    }

    /** The part of a grade shift that comes from traits, so a skill's tooltip shows only its own. */
    private static int traitShift(Captain c, String property) {
        int s = 0;
        for (String id : c.traits()) {
            CaptainDefs.Trait t = CaptainDefs.get().trait(id);
            Integer v = t == null ? null : t.grades.get(property);
            if (v != null) s += v;
        }
        return s;
    }

    private static Captain find(List<Captain> list, String id) {
        for (Captain c : list) if (c.id.equals(id)) return c;
        return null;
    }

    /** 1.0.2 (FZ-122): Escape takes back a Dismiss that waits for its second click. */
    boolean onEscape() {
        return disarm();
    }

    boolean disarm() {
        if (armed == null) return false;
        armed = null;
        return true;
    }

    /** This page's actions. False when the action is not one of them. */
    boolean act(String a) {
        if (!a.startsWith("cap_")) return false;
        String keep = armed;
        armed = null;
        if (a.startsWith("cap_hire:")) {
            Captain c = find(new ArrayList<>(Captains.forHire()), a.substring(9));
            if (c != null && Captains.hire(c)) {
                p.say("You hired " + c.name() + ". You can assign them on the Frames page.", Misc.getPositiveHighlightColor());
                Global.getSoundPlayer().playUISound("ui_char_spent_story_point_industry", 1f, 1f);
            }
        } else if (a.startsWith("cap_on:")) {
            Captain c = find(Captains.hired(), a.substring(7));
            Frame f = p.selectedFrameOrNull();
            if (c != null && f != null) {
                Captain before = Captains.of(f);
                Captains.command(c, f.id);
                Frame other = before == null ? null : Frames.find(before.frameId);
                p.say(c.name() + " now commands " + f.name + "." + (other == null ? "" : " " + before.name()
                        + " now commands " + other.name + "."), Misc.getPositiveHighlightColor());
                p.stopPicking();
            }
        } else if (a.startsWith("cap_off:")) {
            Captain c = find(Captains.hired(), a.substring(8));
            Frame f = c == null ? null : Frames.find(c.frameId);
            if (f != null) {
                Captains.command(c, null);
                p.say(c.name() + " no longer commands " + f.name + ".", Misc.getHighlightColor());
                p.stopPicking();
            }
        } else if ("cap_pup".equals(a)) {
            skipPick = Math.max(0, skipPick - 1);
        } else if ("cap_pdown".equals(a)) {
            skipPick++;
        } else if (a.startsWith("cap_dismiss:")) {
            String id = a.substring(12);
            Captain c = find(Captains.hired(), id);
            if (c != null && id.equals(keep)) {
                Captains.dismiss(c);
                p.say(c.name() + " left the fleet.", Misc.getTextColor());
            } else {
                armed = id;
            }
        } else if (a.startsWith("cap_hunt:")) {
            String id = a.substring(9);
            for (fromzero.captains.Headhunters.Hunter h : fromzero.captains.Headhunters.hired()) {
                if (h.id.equals(id) && fromzero.captains.Headhunters.search(h)) {
                    p.say(h.name + " is looking for a captain. It will take " + Math.round(h.days) + " days.",
                            Misc.getPositiveHighlightColor());
                }
            }
        } else if ("cap_hup".equals(a)) {
            skipHire = Math.max(0, skipHire - 1);
        } else if ("cap_hdown".equals(a)) {
            skipHire++;
        } else if ("cap_up".equals(a)) {
            skipHired = Math.max(0, skipHired - 1);
        } else if ("cap_down".equals(a)) {
            skipHired++;
        } else {
            return false;
        }
        return true;
    }
}
