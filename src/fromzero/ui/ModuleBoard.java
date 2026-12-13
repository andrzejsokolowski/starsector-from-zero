package fromzero.ui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.util.Misc;

import fromzero.State;
import fromzero.flotilla.Build;
import fromzero.flotilla.Crew;
import fromzero.flotilla.Flotilla;
import fromzero.flotilla.Grid;
import fromzero.flotilla.Module;
import fromzero.flotilla.Modules;
import fromzero.flotilla.Workshop;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Frames;
import fromzero.req.GamePlayer;

/**
 * The Modules page (0.4.0, FZ-18 and FZ-20): Your modules or Build on the left, the chosen frame in the middle with its
 * cells, the frame's and the flotilla's numbers on the right. Modules are dragged from the stock onto the frame and back,
 * turned while dragging (right click, R or the mouse wheel), and staffed by clicking them (left adds a crew, right takes
 * one off).
 */
final class ModuleBoard {

    private static final float M = 20f;
    private static final float GAP = 8f;
    private static final float CARD_H = 240f;
    private static final float QUEUE_H = 40f;

    private final FromZeroPage.Panel p;

    /** Your modules or Build, kept while the game runs so the page reopens on it. */
    private static boolean buildTab;
    private int stockScroll;
    private int buildScroll;

    // Laid out by build()
    private GridView view;
    private float leftX, leftW, top, bottom;
    private float stockCell;
    private final List<Module> stockShown = new ArrayList<>();
    private final List<float[]> stockRects = new ArrayList<>();
    private final List<Integer> stockRots = new ArrayList<>();

    // The mouse
    private Module pressed;
    private boolean dragging;
    private float pressX, pressY;
    private int dragRot;
    private int[] snap;
    private boolean snapOk;
    private Module hover;

    ModuleBoard(FromZeroPage.Panel p) {
        this.p = p;
    }

    boolean isDragging() {
        return dragging;
    }

    // ---- Layout ----

    void build(float topY) {
        top = topY;
        bottom = p.height() - 60f;
        leftX = M;
        leftW = Math.max(300f, Math.min(380f, p.width() * 0.27f));
        float rightW = 270f;
        float rightX = p.width() - M - rightW;
        float centerX = leftX + leftW + 24f;
        float centerW = rightX - 24f - centerX;
        float gridTop = top + 40f;
        float cell = GridView.pageCell(centerW, bottom - gridTop);

        p.toggle("mtab_stock", "Your modules (" + State.get().stock().size() + ")", leftX, top, leftW / 2f - 3f, 30f,
                !buildTab);
        p.toggle("mtab_build", "Build" + (State.get().builds().isEmpty() ? "" : " (" + State.get().builds().size() + ")"),
                leftX + leftW / 2f + 3f, top, leftW / 2f - 3f, 30f, buildTab);
        stockShown.clear();
        stockRects.clear();
        stockRots.clear();
        if (buildTab) buildList(top + 40f);
        else stockList(top + 40f, cell);

        Frame f = p.selectedFrameOrNull();
        view = null;
        if (f == null) {
            p.text("You have no frames.", Misc.getGrayColor(), centerX, gridTop, centerW);
            return;
        }
        List<Frame> frames = Frames.owned();
        int i = frames.indexOf(f);
        p.button("mframe_prev", "<", centerX, top, 34f, 30f, frames.size() > 1);
        p.button("mframe_next", ">", centerX + centerW - 34f, top, 34f, 30f, frames.size() > 1);
        Catalog.Model m = f.model();
        p.label(f.name + (m == null ? "" : "  (" + m.name + ")"), Canvas.GOLD, centerX + 40f, top + 2f, centerW - 80f,
                26f, com.fs.starfarer.api.ui.Alignment.MID, com.fs.starfarer.api.ui.Fonts.INSIGNIA_LARGE);
        if (frames.size() > 1) {
            p.tip(centerX + 40f, top, centerW - 80f, 30f, "Frame " + (i + 1) + " of " + frames.size() + ".");
        }
        view = GridView.at(f, centerX, gridTop, centerW, cell);
        if (view != null) view.addPicture(p);
        rightPanel(f, rightX, top, rightW);
    }

    /** Your modules, packed in rows. */
    private void stockList(float y, float cell) {
        List<Module> stock = new ArrayList<>(State.get().stock());
        List<Modules.Type> order = Modules.get().allTypes();
        stock.sort((a, b) -> Integer.compare(order.indexOf(a.type()), order.indexOf(b.type())));
        stockCell = Math.min(cell, (float) Math.floor((leftW - 16f) / 5f));
        p.box(leftX, y, leftW, bottom - y, Canvas.CARD, Canvas.CARD_EDGE);
        if (stock.isEmpty()) {
            p.text("No modules.", Misc.getGrayColor(), leftX + 10f, y + 10f, leftW - 20f);
            return;
        }
        float x0 = leftX + 8f;
        float cx = x0;
        float cy = y + 8f - stockScroll;
        float rowH = 0f;
        for (Module m : stock) {
            Modules.Type t = m.type();
            if (t == null) continue;
            int rot = t.h > t.w ? 1 : 0;
            float w = t.width(rot) * stockCell;
            float h = t.height(rot) * stockCell;
            if (cx > x0 && cx + w > leftX + leftW - 8f) {
                cx = x0;
                cy += rowH + GAP;
                rowH = 0f;
            }
            if (cy >= y && cy + h <= bottom - 4f) {
                stockShown.add(m);
                stockRects.add(new float[] {cx, cy, w, h});
                stockRots.add(rot);
            }
            cx += w + GAP;
            rowH = Math.max(rowH, h);
        }
    }

    /** What is being built, then a card for every module. */
    private void buildList(float y) {
        List<Build> builds = State.get().builds();
        int spare = Crew.spare();
        for (int i = 0; i < builds.size() && i < 3; i++) {
            Build b = builds.get(i);
            Modules.Type t = b.type();
            if (t == null) continue;
            p.box(leftX, y, leftW, QUEUE_H - 4f, Canvas.ROW, Canvas.GOLD);
            p.picture(GridView.art(t), leftX + 4f, y + 4f, QUEUE_H - 12f, QUEUE_H - 12f);
            String status;
            if (i > 0) status = "waiting";
            else if (spare <= 0) status = "no spare crew";
            else status = (int) Math.ceil(Flotilla.daysLeft(b, spare)) + " days";
            p.text(t.name + ": " + Math.round(100f * Math.min(1f, b.done / t.work)) + "%, " + status, Misc.getTextColor(),
                    leftX + QUEUE_H, y + 9f, leftW - QUEUE_H - 86f);
            p.tip(leftX + QUEUE_H, y, leftW - QUEUE_H - 86f, QUEUE_H - 4f,
                    num(b.done) + " of " + num(t.work) + " crew-days done.",
                    "Every spare embarked crew does one a day on the first build.");
            if (b.done <= 0f) {
                p.button("mod_cancel:" + b.id, "Cancel", leftX + leftW - 80f, y + 5f, 74f, QUEUE_H - 14f, true);
                p.tip(leftX + leftW - 80f, y + 5f, 74f, QUEUE_H - 14f, "Nobody has worked on it yet: everything back.");
            }
            y += QUEUE_H;
        }
        if (builds.size() > 3) {
            p.text((builds.size() - 3) + " more waiting.", Misc.getGrayColor(), leftX, y, leftW);
            y += 20f;
        }
        y += 4f;
        List<Modules.Type> types = Modules.get().allTypes();
        float cw = (leftW - GAP) / 2f;
        int rows = (types.size() + 1) / 2;
        int fit = Math.max(1, (int) ((bottom - y) / (CARD_H + GAP)));
        buildScroll = Math.max(0, Math.min(buildScroll, rows - fit));
        for (int i = buildScroll * 2; i < types.size(); i++) {
            int row = i / 2 - buildScroll;
            if (row >= fit) break;
            card(types.get(i), leftX + (i % 2) * (cw + GAP), y + row * (CARD_H + GAP), cw);
        }
        if (rows > fit) {
            p.text("Mouse wheel: more", Misc.getGrayColor(), leftX, bottom - 18f, leftW);
        }
    }

    private void card(Modules.Type t, float x, float y, float w) {
        p.box(x, y, w, CARD_H, Canvas.CARD, Canvas.CARD_EDGE);
        float picBox = 74f;
        float c = Math.min(picBox / t.h, (w - 16f) / t.w);
        float pw = t.w * c;
        float ph = t.h * c;
        p.picture(GridView.art(t), x + (w - pw) / 2f, y + 8f + (picBox - ph) / 2f, pw, ph);
        float ty = y + 8f + picBox + 6f;
        p.text(t.name, Canvas.GOLD, x + 8f, ty, w - 16f);
        // Two lines of room: "Room for 3 embarked crew" wraps on narrow cards.
        p.label(effectLine(t, t.amount), Misc.getTextColor(), x + 8f, ty + 18f, w - 16f, 36f,
                com.fs.starfarer.api.ui.Alignment.TL, com.fs.starfarer.api.ui.Fonts.DEFAULT_SMALL);
        p.tip(x, y, w, ty + 54f - y, t.name + ": " + effectLine(t, t.amount) + " at full crew.",
                "Cells: " + t.size() + ". Weight " + t.weight + ". " + (t.crew > 0 ? "Crew " + t.crew + "." : "No crew."),
                "Takes " + num(t.work) + " crew-days to build.");
        FrameCard.costIcons(p, t.cost, GamePlayer.INSTANCE, x + 8f, ty + 54f, w - 16f);
        String why = Workshop.cannotBuild(t);
        p.button("mod_build:" + t.id, "Build", x + 8f, y + CARD_H - 32f, w - 16f, 26f, why == null);
        if (why != null) p.tip(x + 8f, y + CARD_H - 32f, w - 16f, 26f, why);
    }

    private void rightPanel(Frame f, float x, float y, float w) {
        Catalog.Model m = f.model();
        if (m == null) return;
        float by = y;
        for (Catalog.Property prop : Catalog.get().properties.values()) {
            int g = f.grade(prop.id);
            p.picture(FrameCard.badge(prop.id, g), x, by, FrameCard.BADGE, FrameCard.BADGE);
            p.tip(x, by, FrameCard.BADGE, FrameCard.BADGE,
                    FrameCard.gradeLines(m, f.traits(), f.steps(), f, prop.id));
            x += FrameCard.BADGE + FrameCard.BADGE_GAP;
        }
        x -= 3 * (FrameCard.BADGE + FrameCard.BADGE_GAP);
        y += FrameCard.BADGE + 12f;
        List<Frame> all = Frames.owned();
        float cargo = 0f, fuel = 0f, crew = 0f, housing = Flotilla.frameHousing(f);
        for (Module mod : f.modules()) {
            Modules.Family fam = mod.type() == null ? null : Modules.get().family(mod.type().family);
            if (fam == null) continue;
            float e = Flotilla.effect(f, mod, all);
            if (Modules.CARGO.equals(fam.effect)) cargo += e;
            else if (Modules.FUEL.equals(fam.effect)) fuel += e;
            else if (Modules.CREW.equals(fam.effect)) crew += e;
            else housing += (float) Math.floor(e);
        }
        y = line("Cells used: " + Grid.usedCells(f) + " of " + Grid.cells(f), x, y, w);
        y = line("Weight: " + num(Flotilla.weight(f)), x, y, w);
        y = line("Fuel use: " + FrameCard.one(Flotilla.fuelUse(f)) + " per light-year", x, y, w);
        y = line("Sensor profile: " + num(Flotilla.profile(f)), x, y, w);
        y += 6f;
        y = line("Cargo +" + num(cargo) + ", fuel +" + num(fuel) + ", crew space +" + num(crew), x, y, w);
        y = line("Room for " + num(housing) + " embarked crew", x, y, w);
        y += 14f;
        p.heading("Flotilla", x, y, w);
        y += 26f;
        Flotilla.Totals t = Crew.totals();
        y = line("Cargo " + num(t.cargo) + ", fuel " + num(t.fuel) + ", crew space " + num(t.crew), x, y, w);
        y = line("Fuel use " + FrameCard.one(t.fuelUse) + " per light-year", x, y, w);
        y = line("Sensor profile " + num(t.profile), x, y, w);
        y += 14f;
        int spare = Crew.spare();
        p.text("Spare crew: " + spare, Misc.getTextColor(), x, y, w);
        y += 22f;
        spareIcons = new float[] {x, y, w, spare};
        p.tip(x, y, w, 26f, "Embarked crew not working in a module: it builds.",
                "Left click a module to put one in, right click to take one out.");
        y += 32f;
        p.button("crew_fill", "Fill every module", x, y, 180f, 26f, spare > 0 && lacking() > 0);
        p.tip(x, y, 180f, 26f, "Puts spare crew into modules that lack crew.");
    }

    /** {x, y, w, count} of the spare crew icon row, drawn every frame. */
    private float[] spareIcons;

    private float line(String s, float x, float y, float w) {
        p.text(s, Misc.getTextColor(), x, y, w);
        return y + 19f;
    }

    static int lacking() {
        int n = 0;
        for (Frame f : Frames.owned()) {
            for (Module m : f.modules()) {
                Modules.Type t = m.type();
                if (t != null && t.crew > m.assigned) n += t.crew - m.assigned;
            }
        }
        return n;
    }

    // ---- Drawing, every frame ----

    void drawUnder(float alpha) {
        if (view != null) {
            view.drawCells(p, alpha);
            view.drawModules(p, alpha, dragging ? pressed : null);
            if (dragging && snap != null) {
                int[][] cells = pressed.type().cells(dragRot);
                for (int[] c : cells) {
                    c[0] += snap[1];
                    c[1] += snap[2];
                }
                view.ghost(p, snap[0], cells, snapOk, alpha);
            } else if (!dragging && hover != null && view.frame.modules().contains(hover)) {
                view.highlight(p, hover, alpha);
            }
        }
        for (int i = 0; i < stockShown.size(); i++) {
            Module m = stockShown.get(i);
            if (dragging && m == pressed) continue;
            float[] r = stockRects.get(i);
            GridView.drawModule(p, m.type(), stockRots.get(i), r[0], r[1], stockCell, alpha, null);
            if (!dragging && m == hover) {
                p.frame(r[0] - 2f, r[1] - 2f, r[2] + 4f, r[3] + 4f, GridView.GOOD, alpha);
            }
        }
        if (spareIcons != null) {
            int n = (int) spareIcons[3];
            float size = 22f;
            float step = Math.min(size * 0.7f, (spareIcons[2] - size) / Math.max(1, n));
            com.fs.starfarer.api.graphics.SpriteAPI icon = GridView.crewIcon();
            for (int i = 0; i < n; i++) {
                p.drawSprite(icon, spareIcons[0] + size / 2f + i * step, spareIcons[1] + size / 2f, size, size, 0f, null,
                        alpha);
            }
        }
    }

    void drawOver(float alpha) {
        if (!dragging || pressed == null || pressed.type() == null) return;
        Modules.Type t = pressed.type();
        float cell = view != null ? view.cell : stockCell;
        if (snap != null && snapOk && view != null) {
            GridView.drawModule(p, t, dragRot, view.cellX(snap[0], snap[1]), view.cellY(snap[0], snap[2]), cell,
                    alpha * 0.9f, null);
        } else {
            float fw = t.width(dragRot) * cell;
            float fh = t.height(dragRot) * cell;
            GridView.drawModule(p, t, dragRot, p.mouseX() - fw / 2f, p.mouseY() - fh / 2f, cell, alpha * 0.8f, null);
        }
    }

    // ---- The mouse and keys ----

    private boolean inLeft(float x, float y) {
        return x >= leftX && x <= leftX + leftW && y >= top && y <= bottom;
    }

    private Module stockAt(float x, float y) {
        for (int i = 0; i < stockShown.size(); i++) {
            float[] r = stockRects.get(i);
            if (x >= r[0] && x <= r[0] + r[2] && y >= r[1] && y <= r[1] + r[3]) {
                // Only the shape's own cells, not the empty corners of its box.
                Modules.Type t = stockShown.get(i).type();
                int col = (int) ((x - r[0]) / stockCell);
                int row = (int) ((y - r[1]) / stockCell);
                for (int[] c : t.cells(stockRots.get(i))) if (c[0] == col && c[1] == row) return stockShown.get(i);
            }
        }
        return null;
    }

    private int stockRot(Module m) {
        int i = stockShown.indexOf(m);
        return i < 0 ? 0 : stockRots.get(i);
    }

    boolean onPress(int button, float x, float y) {
        if (button == 1) {
            if (dragging) {
                turn();
                return true;
            }
            Module m = view == null ? null : view.moduleAt(x, y);
            if (m != null) {
                if (m.assigned > 0) {
                    Workshop.assign(m, -1);
                    Global.getSoundPlayer().playUISound("ui_cargo_crew_drop", 1f, 1f);
                }
                p.rebuild();
                return true;
            }
            return false;
        }
        Module m = view == null ? null : view.moduleAt(x, y);
        boolean fromStock = false;
        if (m == null && !buildTab) {
            m = stockAt(x, y);
            fromStock = m != null;
        }
        if (m == null) return false;
        pressed = m;
        dragging = false;
        pressX = x;
        pressY = y;
        dragRot = fromStock ? stockRot(m) : m.rot;
        return true;
    }

    void onMouse(float x, float y) {
        if (pressed != null && !dragging && (Math.abs(x - pressX) > 5f || Math.abs(y - pressY) > 5f)) {
            dragging = true;
            Global.getSoundPlayer().playUISound("ui_cargo_special_industrial_pickup", 1f, 1f);
        }
        if (dragging) {
            hover = null;
            snap = view == null ? null : view.snap(pressed.type(), dragRot, x, y);
            snapOk = snap != null && Grid.fits(view.frame, pressed.type(), snap[0], snap[1], snap[2], dragRot, pressed);
        } else {
            hover = view == null ? null : view.moduleAt(x, y);
            if (hover == null && !buildTab) hover = stockAt(x, y);
        }
    }

    void onRelease(int button, float x, float y) {
        if (button != 0 || pressed == null) return;
        Module m = pressed;
        boolean wasDragging = dragging;
        pressed = null;
        dragging = false;
        if (wasDragging) {
            boolean onFrame = Workshop.frameOf(m) != null;
            if (snap != null && snapOk && view != null) {
                if (Workshop.place(m, view.frame, snap[0], snap[1], snap[2], dragRot)) {
                    Global.getSoundPlayer().playUISound("ui_cargo_special_industrial_drop", 1f, 1f);
                }
            } else if (inLeft(x, y) && onFrame) {
                Workshop.toStock(m);
                Global.getSoundPlayer().playUISound("ui_cargo_special_industrial_drop", 1f, 1f);
            } else {
                Global.getSoundPlayer().playUISound("ui_button_disabled_pressed", 1f, 1f);
            }
        } else if (Workshop.frameOf(m) != null) {
            Modules.Type t = m.type();
            if (t != null && t.crew > m.assigned && Crew.spare() > 0) {
                Workshop.assign(m, 1);
                Global.getSoundPlayer().playUISound("ui_cargo_crew", 1f, 1f);
            } else {
                Global.getSoundPlayer().playUISound("ui_button_disabled_pressed", 1f, 1f);
            }
        }
        snap = null;
        p.rebuild();
    }

    private void turn() {
        dragRot = (dragRot + 1) & 3;
        Global.getSoundPlayer().playUISound("ui_button_mouseover", 1f, 1f);
        onMouse(p.mouseX(), p.mouseY());
    }

    boolean onKey(int key) {
        if (dragging && key == Keyboard.KEY_R) {
            turn();
            return true;
        }
        return false;
    }

    boolean onScroll(int dir, float x, float y) {
        if (dragging) {
            turn();
            return true;
        }
        if (!inLeft(x, y)) return false;
        if (buildTab) buildScroll = Math.max(0, buildScroll - dir);
        else stockScroll = Math.max(0, stockScroll - dir * 40);
        p.rebuild();
        return true;
    }

    // ---- Tooltips ----

    Object hoverKey(float x, float y) {
        if (dragging || hover == null) return null;
        return hover.id + ":" + hover.assigned + ":" + hover.rot + ":" + hover.x + ":" + hover.y;
    }

    String[] hoverTip(Object key) {
        Module m = hover;
        if (m == null || m.type() == null) return null;
        Modules.Type t = m.type();
        Frame f = Workshop.frameOf(m);
        List<String> out = new ArrayList<>();
        out.add(t.name);
        if (f == null) {
            out.add(effectLine(t, t.amount) + " at full crew.");
            out.add("Cells: " + t.size() + ". Weight " + t.weight + ". " + (t.crew > 0 ? "Crew " + t.crew + "." : "No crew."));
            out.add("Drag it onto the frame. While dragging, right click, R or the mouse wheel turns it.");
            return out.toArray(new String[0]);
        }
        List<Frame> all = Frames.owned();
        float e = Flotilla.effect(f, m, all);
        out.add(effectLine(t, e) + " now.");
        if (t.crew > 0) out.add("Crew " + m.assigned + " of " + t.crew + " (" + Math.round(Flotilla.strength(m) * 100f) + "%).");
        else out.add("Needs no crew.");
        for (Modules.Synergy y : Flotilla.synergies(f, m, all)) {
            out.add(y.name + ": +" + Math.round(y.bonus * 100f) + "%. " + y.desc);
        }
        out.add("Weight " + t.weight + ".");
        if (t.crew > 0) out.add("Left click: add a crew. Right click: take one out.");
        out.add("Drag it to move it, or onto Your modules to take it off the frame.");
        return out.toArray(new String[0]);
    }

    // ---- Actions ----

    /** Handles this page's actions. False when the action is not one of them. */
    boolean act(String a) {
        if ("mtab_stock".equals(a)) {
            buildTab = false;
        } else if ("mtab_build".equals(a)) {
            buildTab = true;
        } else if ("mframe_prev".equals(a) || "mframe_next".equals(a)) {
            List<Frame> frames = Frames.owned();
            Frame f = p.selectedFrameOrNull();
            if (f == null || frames.isEmpty()) return true;
            int i = frames.indexOf(f) + ("mframe_next".equals(a) ? 1 : -1);
            p.selectFrame(frames.get((i + frames.size()) % frames.size()).id);
        } else if (a.startsWith("mod_build:")) {
            Modules.Type t = Modules.get().type(a.substring(10));
            if (t != null) {
                Build b = Workshop.build(t);
                if (b == null) p.say("The build could not be started.", Misc.getNegativeHighlightColor());
                else p.say("Started: " + t.name + ".", Misc.getPositiveHighlightColor());
            }
        } else if (a.startsWith("mod_cancel:")) {
            String id = a.substring(11);
            for (Build b : State.get().builds()) {
                if (b.id.equals(id)) {
                    if (Workshop.cancel(b)) p.say("Cancelled. Everything paid is back.", Misc.getPositiveHighlightColor());
                    break;
                }
            }
        } else if ("crew_fill".equals(a)) {
            int n = Workshop.fillAll();
            p.say("Put " + n + " crew into modules.", Misc.getPositiveHighlightColor());
        } else {
            return false;
        }
        return true;
    }

    // ---- Text ----

    static String num(float v) {
        return FrameCard.num(v);
    }

    /** "+110 cargo" or "room for 5 embarked crew". */
    static String effectLine(Modules.Type t, float amount) {
        Modules.Family fam = Modules.get().family(t.family);
        String e = fam == null ? "" : fam.effect;
        if (Modules.CARGO.equals(e)) return "+" + num(amount) + " cargo";
        if (Modules.FUEL.equals(e)) return "+" + num(amount) + " fuel";
        if (Modules.CREW.equals(e)) return "+" + num(amount) + " crew space";
        return "Room for " + num((float) Math.floor(amount)) + " embarked crew";
    }
}
