package fromzero.ui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.lwjgl.input.Keyboard;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.Fonts;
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
 * The Modules page (0.4.0, FZ-18 and FZ-20; 0.5.0 rework, FZ-19): one frame, opened from the Frames page. Your modules,
 * Build and Queue on the left, the frame in the middle, its numbers and the fleet's on the right. Modules are dragged
 * from Your modules onto the frame and back, turned while dragging (right click, R or the mouse wheel), dropped over
 * other modules (those go to Your modules), and staffed by clicking them (left adds a crew, right takes one off).
 */
final class ModuleBoard {

    private static final float M = 20f;
    private static final float GAP = 8f;
    private static final float TILE_H = 92f;
    private static final float DETAIL_H = 232f;
    private static final float QUEUE_H = 52f;
    static final String SEARCH = "module_search";

    enum Tab { STOCK, BUILD, QUEUE }

    private final FromZeroPage.Panel p;

    /** Kept while the game runs so the page reopens where it was. */
    private static Tab tab = Tab.STOCK;
    private static String category;
    private static String search = "";
    private static String chosen;
    private static int page;
    /** 0.5.0: Show placement (the empty cells) is on by default on this page. */
    private static boolean placement = true;
    private int stockScroll;

    // Laid out by build()
    private GridView view;
    private float leftX, leftW, top, bottom;
    private float stockCell;
    private final List<Module> stockShown = new ArrayList<>();
    private final List<float[]> stockRects = new ArrayList<>();
    private final List<Integer> stockRots = new ArrayList<>();
    private float[] shapeBox;
    private Modules.Type shapeType;

    // The mouse
    private Module pressed;
    private boolean dragging;
    private float pressX, pressY;
    private int dragRot;
    private int[] snap;
    private boolean snapOk;
    private final List<Module> pushed = new ArrayList<>();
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
        leftW = Math.max(320f, Math.min(390f, p.width() * 0.28f));
        float rightW = 250f;
        float rightX = p.width() - M - rightW;
        float centerX = leftX + leftW + 24f;
        float centerW = rightX - 24f - centerX;
        float gridTop = top + 40f;

        Frame f = p.selectedFrameOrNull();
        view = null;
        if (f != null) view = GridView.at(f, centerX, gridTop, centerW, bottom - gridTop);

        float tw = (leftW - 8f) / 3f;
        p.toggle("mtab_stock", "Your modules (" + State.get().stock().size() + ")", leftX, top, tw, 30f,
                tab == Tab.STOCK);
        p.toggle("mtab_build", "Build", leftX + tw + 4f, top, tw, 30f, tab == Tab.BUILD);
        int queued = State.get().builds().size();
        p.toggle("mtab_queue", "Queue" + (queued == 0 ? "" : " (" + queued + ")"), leftX + 2 * (tw + 4f), top, tw, 30f,
                tab == Tab.QUEUE);
        stockShown.clear();
        stockRects.clear();
        stockRots.clear();
        shapeBox = null;
        shapeType = null;
        if (tab == Tab.BUILD) buildList(top + 40f);
        else if (tab == Tab.QUEUE) queueList(top + 40f);
        else stockList(top + 40f);

        if (f == null) {
            p.text("You have no frames.", Misc.getGrayColor(), centerX, gridTop, centerW);
            return;
        }
        Catalog.Model m = f.model();
        p.label(f.name + (m == null ? "" : "  (" + m.name + ")"), Canvas.GOLD, centerX, top + 2f, centerW - 150f, 26f,
                Alignment.LMID, Fonts.INSIGNIA_LARGE);
        p.button("mplace", placement ? "Show hull" : "Show placement", centerX + centerW - 140f, top, 140f, 30f, true);
        if (view != null) view.addPicture(p);
        rightPanel(f, rightX, top, rightW);
    }

    /** Your modules, packed in rows. */
    private void stockList(float y) {
        List<Module> stock = new ArrayList<>(State.get().stock());
        List<Modules.Type> order = Modules.get().allTypes();
        stock.sort((a, b) -> Integer.compare(order.indexOf(a.type()), order.indexOf(b.type())));
        float typical = view == null ? 40f : view.typicalCell();
        stockCell = (float) Math.floor(Math.max(24f, Math.min(typical, (leftW - 16f) / 5f)));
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

    // ---- Build: categories, search, tiles, pages and the chosen module ----

    /** The module types with a blueprint, in the chosen category, matching the search. */
    private static List<Modules.Type> shownTypes() {
        List<Modules.Type> out = new ArrayList<>();
        String q = search.trim().toLowerCase(Locale.ROOT);
        for (Modules.Type t : Modules.get().allTypes()) {
            if (!State.get().blueprints().contains(t.id)) continue;
            if (category != null && !category.equals(Modules.get().categoryOf(t))) continue;
            if (!q.isEmpty() && !t.name.toLowerCase(Locale.ROOT).contains(q)) continue;
            out.add(t);
        }
        return out;
    }

    private void buildList(float y) {
        // The categories: All, then one icon each.
        p.toggle("mcat:", "All", leftX, y, 52f, 34f, category == null);
        float cx = leftX + 58f;
        for (Modules.Category cat : Modules.get().categories) {
            p.toggle("mcat:" + cat.id, "", cx, y, 40f, 34f, cat.id.equals(category));
            p.picture(FrameCard.commodityIcon(cat.icon), cx + 6f, y + 3f, 28f, 28f);
            p.tip(cx, y, 40f, 34f, cat.name);
            cx += 46f;
        }
        y += 42f;
        // The search box: click it and type; the list follows every key.
        boolean typing = p.typingSearch();
        if (typing) search = p.typedNow();
        p.button("msearch", "", leftX, y, leftW - 40f, 28f, true);
        String shown = search.isEmpty() && !typing ? "Search" : search + (typing ? "_" : "");
        p.text(shown, search.isEmpty() && !typing ? Misc.getGrayColor() : Misc.getTextColor(), leftX + 8f, y + 5f,
                leftW - 56f);
        p.button("msearch_clear", "x", leftX + leftW - 34f, y, 34f, 28f, !search.isEmpty());
        y += 36f;

        List<Modules.Type> types = shownTypes();
        Modules.Type sel = Modules.get().type(chosen);
        if (sel == null || !types.contains(sel)) sel = types.isEmpty() ? null : types.get(0);
        chosen = sel == null ? null : sel.id;

        int cols = 3;
        float tw = (leftW - (cols - 1) * GAP) / cols;
        float tilesBottom = bottom - DETAIL_H - 40f;
        int rows = Math.max(1, (int) ((tilesBottom - y + GAP) / (TILE_H + GAP)));
        int perPage = rows * cols;
        int pages = Math.max(1, (types.size() + perPage - 1) / perPage);
        page = Math.max(0, Math.min(page, pages - 1));
        if (types.isEmpty()) p.text("No modules.", Misc.getGrayColor(), leftX, y + 4f, leftW);
        for (int i = page * perPage; i < types.size() && i < (page + 1) * perPage; i++) {
            int k = i - page * perPage;
            tile(types.get(i), leftX + (k % cols) * (tw + GAP), y + (k / cols) * (TILE_H + GAP), tw, types.get(i) == sel);
        }
        float py = y + rows * (TILE_H + GAP);
        p.button("mpage_prev", "<", leftX, py, 40f, 26f, page > 0);
        p.label((page + 1) + " / " + pages, Misc.getTextColor(), leftX + 44f, py + 3f, leftW - 88f, 20f, Alignment.MID,
                Fonts.DEFAULT_SMALL);
        p.button("mpage_next", ">", leftX + leftW - 40f, py, 40f, 26f, page < pages - 1);
        if (sel != null) detail(sel, leftX, bottom - DETAIL_H, leftW);
    }

    private void tile(Modules.Type t, float x, float y, float w, boolean on) {
        p.toggle("mtile:" + t.id, "", x, y, w, TILE_H, on);
        float picH = TILE_H - 30f;
        float c = Math.min(picH / t.h, (w - 12f) / t.w);
        p.picture(GridView.art(t), x + (w - t.w * c) / 2f, y + 5f + (picH - t.h * c) / 2f, t.w * c, t.h * c);
        p.label(t.name, on ? Canvas.GOLD : Misc.getTextColor(), x + 3f, y + TILE_H - 24f, w - 6f, 20f, Alignment.MID,
                Fonts.DEFAULT_SMALL);
    }

    /** The chosen module: its shape, what it does, its synergies, its cost and Build. */
    private void detail(Modules.Type t, float x, float y, float w) {
        p.box(x, y, w, DETAIL_H, Canvas.CARD, Canvas.CARD_EDGE);
        float cell = (float) Math.floor(Math.min(64f / t.h, 96f / t.w));
        shapeBox = new float[] {x + 10f, y + 10f, cell};
        shapeType = t;
        float tx = x + 10f + Math.max(t.w * cell, 60f) + 12f;
        float tw = x + w - 10f - tx;
        p.text(t.name, Canvas.GOLD, tx, y + 8f, tw);
        float ly = y + 28f;
        ly = iconLine(effectIcon(t), Canvas.green(effectLine(t, t.amount)), tx, ly, tw);
        ly = iconLine(FrameCard.WEIGHT_ICON, Canvas.red(FrameCard.num(t.weight)), tx, ly, tw);
        if (t.crew > 0) ly = iconLine(FrameCard.CREW_ICON, "Crew " + t.crew, tx, ly, tw);
        float sy = Math.max(ly, y + 10f + 64f) + 4f;
        for (Modules.Synergy s : synergiesOf(t)) {
            p.marked(Canvas.green(s.name + " +" + Math.round(s.bonus * 100f) + "%"), Misc.getGrayColor(), x + 10f, sy,
                    w - 20f);
            p.tip(x + 10f, sy, w - 20f, 18f, s.name, s.desc);
            sy += 18f;
        }
        sy += 4f;
        FrameCard.costIcons(p, t.cost, GamePlayer.INSTANCE, x + 10f, sy, w - 20f);
        p.tip(x, y, w, sy - y, t.name, Canvas.green(effectLine(t, t.amount)), "Weight " + Canvas.red(FrameCard.num(t.weight)),
                "Takes " + FrameCard.num(t.work) + " crew-days at a module fabricator.");
        String why = Workshop.cannotBuild(t);
        p.button("mod_build:" + t.id, "Build", x + 10f, y + DETAIL_H - 34f, w - 20f, 26f, why == null);
        if (why != null) p.tip(x + 10f, y + DETAIL_H - 34f, w - 20f, 26f, why);
    }

    /** The synergies this module takes part in, as either side. */
    static List<Modules.Synergy> synergiesOf(Modules.Type t) {
        List<Modules.Synergy> out = new ArrayList<>();
        for (Modules.Synergy s : Modules.get().synergies) {
            if (Modules.SET.equals(s.scope) || t.family.equals(s.family) || t.family.equals(s.touching)) out.add(s);
        }
        return out;
    }

    private void queueList(float y) {
        List<Build> builds = State.get().builds();
        if (builds.isEmpty()) {
            p.text("Nothing to build.", Misc.getGrayColor(), leftX, y + 4f, leftW);
            return;
        }
        for (Build b : builds) {
            Modules.Type t = b.type();
            if (t == null) continue;
            if (y + QUEUE_H > bottom) break;
            Module fab = Workshop.fabricatorOf(b);
            p.box(leftX, y, leftW, QUEUE_H - 4f, Canvas.ROW, fab != null ? Canvas.GOLD : Canvas.CARD_EDGE);
            p.picture(GridView.art(t), leftX + 4f, y + 4f, QUEUE_H - 12f, QUEUE_H - 12f);
            float tx = leftX + QUEUE_H;
            float tw = leftW - QUEUE_H - 86f;
            p.text(t.name + ": " + Math.round(100f * Math.min(1f, b.done / t.work)) + "%", Misc.getTextColor(), tx, y + 5f,
                    tw);
            String status;
            if (fab == null) status = "Waiting for a fabricator";
            else if (fab.assigned <= 0) status = "The fabricator has no crew";
            else status = (int) Math.ceil(Workshop.daysLeft(b)) + " days";
            p.text(status, Misc.getGrayColor(), tx, y + 24f, tw);
            Frame on = fab == null ? null : Workshop.frameOf(fab);
            p.tip(leftX, y, leftW - 86f, QUEUE_H - 4f, FrameCard.num(b.done) + " of " + FrameCard.num(t.work)
                    + " crew-days done.", on == null ? "Waits for a free fabricator that builds its size."
                    : "At the " + fab.type().name + " on " + on.name + ".");
            if (b.done <= 0f) {
                p.button("mod_cancel:" + b.id, "Cancel", leftX + leftW - 80f, y + 10f, 74f, QUEUE_H - 24f, true);
                p.tip(leftX + leftW - 80f, y + 10f, 74f, QUEUE_H - 24f, "Everything paid comes back.");
            }
            y += QUEUE_H;
        }
    }

    // ---- The right panel: this frame and the fleet ----

    private void rightPanel(Frame f, float x, float y, float w) {
        List<Frame> all = Frames.owned();
        float cargo = 0f, fuel = 0f, crew = 0f;
        for (Module mod : f.modules()) {
            Modules.Family fam = mod.type() == null ? null : Modules.get().family(mod.type().family);
            if (fam == null) continue;
            float e = Flotilla.effect(f, mod, all);
            if (Modules.CARGO.equals(fam.effect)) cargo += e;
            else if (Modules.FUEL.equals(fam.effect)) fuel += e;
            else if (Modules.CREW.equals(fam.effect)) crew += e;
        }
        y += 40f;
        y = iconLine(FrameCard.WEIGHT_ICON, Canvas.red(FrameCard.num(Flotilla.weight(f))), x, y, w);
        y = iconLine(FrameCard.FUEL_ICON, FrameCard.one(Flotilla.fuelUse(f)) + " / ly", x, y, w);
        y = iconLine(FrameCard.PROFILE_ICON, FrameCard.num(Flotilla.profile(f)), x, y, w);
        y = iconLine(FrameCard.SUPPLIES_ICON, FrameCard.one(Flotilla.supplies(f)) + " / month", x, y, w);
        y += 6f;
        if (cargo > 0) y = iconLine(FrameCard.CARGO_ICON, Canvas.green("+" + FrameCard.num(cargo)), x, y, w);
        if (fuel > 0) y = iconLine(FrameCard.FUEL_ICON, Canvas.green("+" + FrameCard.num(fuel)), x, y, w);
        if (crew > 0) y = iconLine(FrameCard.CREW_ICON, Canvas.green("+" + FrameCard.num(crew)), x, y, w);
        p.tip(x, top + 40f, w, y - top - 40f, f.name, "Weight, fuel use, sensor profile and supplies of this frame with"
                + " its modules, then what its modules add to your fleet.");
        y += 14f;
        p.heading("Fleet", x, y, w);
        y += 28f;
        float fy = y;
        Flotilla.Totals t = Crew.totals();
        y = iconLine(FrameCard.CARGO_ICON, Canvas.green("+" + FrameCard.num(t.cargo)), x, y, w);
        y = iconLine(FrameCard.FUEL_ICON, Canvas.green("+" + FrameCard.num(t.fuel)), x, y, w);
        y = iconLine(FrameCard.CREW_ICON, Canvas.green("+" + FrameCard.num(t.crew)), x, y, w);
        y = iconLine(FrameCard.FUEL_ICON, FrameCard.one(t.fuelUse) + " / ly", x, y, w);
        y = iconLine(FrameCard.PROFILE_ICON, FrameCard.num(t.profile), x, y, w);
        y = iconLine(FrameCard.SUPPLIES_ICON, FrameCard.one(t.supplies) + " / month", x, y, w);
        p.tip(x, fy, w, y - fy, "Every frame together: cargo, fuel and crew space added, fuel used per light-year,"
                + " sensor profile and supplies a month.");
        y += 14f;
        int embarked = Crew.embarked();
        boolean short_ = embarked < t.needed;
        String crewText = (short_ ? Canvas.red(String.valueOf(embarked)) : String.valueOf(embarked)) + " / " + t.needed;
        float cy = y;
        y = iconLine(FrameCard.EMBARKED_ICON, crewText, x, y, w);
        p.tip(x, cy, w, y - cy, "Embarked crew / crew the modules need.",
                "Left click a module to put one in, right click to take one out.");
        y += 6f;
        p.button("crew_fill", "Fill every module", x, y, 180f, 26f, Crew.spare() > 0 && lacking() > 0);
        p.tip(x, y, 180f, 26f, "Puts embarked crew into modules that lack crew.");
    }

    /** An icon, then text (with {g:..} {r:..} marks). Returns the y under it. */
    private float iconLine(String icon, String text, float x, float y, float w) {
        if (icon != null) p.picture(icon, x, y + 1f, 24f, 18f);
        p.marked(text, Misc.getTextColor(), x + 30f, y, w - 30f);
        return y + 22f;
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
            if (placement || dragging) view.drawCells(p, alpha);
            view.drawModules(p, alpha, dragging ? pressed : null);
            if (dragging && snap != null) {
                int[][] cells = pressed.type().cells(dragRot);
                for (int[] c : cells) {
                    c[0] += snap[1];
                    c[1] += snap[2];
                }
                for (Module m : pushed) view.outline(p, m, GridView.PUSHED, alpha);
                view.ghost(p, snap[0], cells, snapOk, alpha);
            } else if (!dragging && hover != null && view.frame.modules().contains(hover)) {
                view.highlight(p, hover, alpha);
            }
        }
        for (int i = 0; i < stockShown.size(); i++) {
            Module m = stockShown.get(i);
            if (dragging && m == pressed) continue;
            float[] r = stockRects.get(i);
            GridView.drawModule(p, m.type(), stockRots.get(i), r[0], r[1], stockCell, stockCell, alpha, null);
            if (!dragging && m == hover) {
                p.frame(r[0] - 2f, r[1] - 2f, r[2] + 4f, r[3] + 4f, GridView.GOOD, alpha);
            }
        }
        if (shapeBox != null && shapeType != null) drawShape(shapeType, shapeBox[0], shapeBox[1], shapeBox[2], alpha);
    }

    /** The module's picture over its cells, with the cell lines: its shape at a glance. */
    private void drawShape(Modules.Type t, float x, float y, float cell, float alpha) {
        GridView.drawModule(p, t, 0, x, y, cell, cell, alpha, null);
        for (int[] c : t.cells(0)) {
            p.frame(x + c[0] * cell, y + c[1] * cell, cell, cell, GridView.CELL_EDGE, alpha);
        }
    }

    void drawOver(float alpha) {
        if (!dragging || pressed == null || pressed.type() == null) return;
        Modules.Type t = pressed.type();
        if (snap != null && view != null) {
            GridView.drawModule(p, t, dragRot, view.cellX(snap[0], snap[1]), view.cellY(snap[0], snap[2]),
                    view.cw(snap[0]), view.ch(snap[0]), alpha * (snapOk ? 0.9f : 0.5f), null);
        } else {
            float cell = view != null ? view.typicalCell() : stockCell;
            float fw = t.width(dragRot) * cell;
            float fh = t.height(dragRot) * cell;
            GridView.drawModule(p, t, dragRot, p.mouseX() - fw / 2f, p.mouseY() - fh / 2f, cell, cell, alpha * 0.8f,
                    null);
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
        if (m == null && tab == Tab.STOCK) {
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
            snapOk = snap != null && Grid.inBay(view.frame, pressed.type(), snap[0], snap[1], snap[2], dragRot);
            pushed.clear();
            if (snapOk) pushed.addAll(Grid.under(view.frame, pressed.type(), snap[0], snap[1], snap[2], dragRot, pressed));
        } else {
            hover = view == null ? null : view.moduleAt(x, y);
            if (hover == null && tab == Tab.STOCK) hover = stockAt(x, y);
        }
    }

    void onRelease(int button, float x, float y) {
        if (button != 0 || pressed == null) return;
        Module m = pressed;
        boolean wasDragging = dragging;
        pressed = null;
        dragging = false;
        pushed.clear();
        if (wasDragging) {
            boolean onFrame = Workshop.frameOf(m) != null;
            if (snap != null && snapOk && view != null) {
                int before = State.get().stock().size();
                if (Workshop.placeOver(m, view.frame, snap[0], snap[1], snap[2], dragRot)) {
                    Global.getSoundPlayer().playUISound("ui_cargo_special_industrial_drop", 1f, 1f);
                    int off = State.get().stock().size() - before + (onFrame ? 0 : 1);
                    if (off > 0) p.say(off == 1 ? "1 module went to Your modules." : off + " modules went to Your modules.",
                            Misc.getHighlightColor());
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
        if (tab == Tab.BUILD) page = Math.max(0, page - dir);
        else if (tab == Tab.STOCK) stockScroll = Math.max(0, stockScroll - dir * 40);
        else return false;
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
            out.add(Canvas.green(effectLine(t, t.amount)));
            out.add("Weight " + Canvas.red(FrameCard.num(t.weight)) + (t.crew > 0 ? ". Crew " + t.crew + "." : "."));
            for (Modules.Synergy s : synergiesOf(t)) out.add(Canvas.green(s.name) + ": " + s.desc);
            out.add("Drag it onto the frame. While dragging, right click, R or the mouse wheel turns it.");
            return out.toArray(new String[0]);
        }
        List<Frame> all = Frames.owned();
        out.add(Canvas.green(effectLine(t, Flotilla.effect(f, m, all))));
        if (t.crew > 0) out.add("Crew " + m.assigned + " / " + t.crew);
        for (Modules.Synergy y : Flotilla.synergies(f, m, all)) {
            out.add(Canvas.green(y.name + ": +" + Math.round(y.bonus * 100f) + "%") + ". " + y.desc);
        }
        for (Modules.Synergy y : synergiesOf(t)) {
            if (!Flotilla.synergies(f, m, all).contains(y)) out.add(y.name + ": " + y.desc);
        }
        out.add("Weight " + Canvas.red(FrameCard.num(t.weight)));
        if (t.crew > 0) out.add("Left click: add a crew. Right click: take one out.");
        out.add("Drag it to move it, or onto Your modules to take it off the frame.");
        return out.toArray(new String[0]);
    }

    // ---- Actions ----

    /** Handles this page's actions. False when the action is not one of them. */
    boolean act(String a) {
        if ("mtab_stock".equals(a)) {
            tab = Tab.STOCK;
        } else if ("mtab_build".equals(a)) {
            tab = Tab.BUILD;
        } else if ("mtab_queue".equals(a)) {
            tab = Tab.QUEUE;
        } else if ("mplace".equals(a)) {
            placement = !placement;
        } else if (a.startsWith("mcat:")) {
            String id = a.substring(5);
            category = id.isEmpty() ? null : id;
            page = 0;
        } else if ("msearch".equals(a)) {
            p.startSearch(search);
        } else if ("msearch_clear".equals(a)) {
            search = "";
            page = 0;
        } else if ("mpage_prev".equals(a)) {
            page = Math.max(0, page - 1);
        } else if ("mpage_next".equals(a)) {
            page++;
        } else if (a.startsWith("mtile:")) {
            chosen = a.substring(6);
        } else if (a.startsWith("mod_build:")) {
            Modules.Type t = Modules.get().type(a.substring(10));
            if (t != null) {
                Build b = Workshop.build(t);
                if (b == null) p.say("The build could not be started.", Misc.getNegativeHighlightColor());
                else p.say("Queued: " + t.name + ".", Misc.getPositiveHighlightColor());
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

    /** The search line changed (every key while typing). */
    static void searched(String text) {
        search = text == null ? "" : text;
        page = 0;
    }

    // ---- Text ----

    static String num(float v) {
        return FrameCard.num(v);
    }

    /** "+110 cargo", "+60 fuel", "+50 crew space", "Room for 2 embarked crew" or "Builds small modules". */
    static String effectLine(Modules.Type t, float amount) {
        Modules.Family fam = Modules.get().family(t.family);
        String e = fam == null ? "" : fam.effect;
        if (Modules.CARGO.equals(e)) return "+" + num(amount) + " cargo";
        if (Modules.FUEL.equals(e)) return "+" + num(amount) + " fuel";
        if (Modules.CREW.equals(e)) return "+" + num(amount) + " crew space";
        if (Modules.FABRICATE.equals(e)) return "Builds " + t.builds + " modules";
        return "Room for " + num((float) Math.floor(amount)) + " embarked crew";
    }

    static String effectIcon(Modules.Type t) {
        Modules.Family fam = Modules.get().family(t.family);
        String e = fam == null ? "" : fam.effect;
        if (Modules.CARGO.equals(e)) return FrameCard.CARGO_ICON;
        if (Modules.FUEL.equals(e)) return FrameCard.FUEL_ICON;
        if (Modules.CREW.equals(e)) return FrameCard.CREW_ICON;
        if (Modules.FABRICATE.equals(e)) return FrameCard.commodityIcon("heavy_machinery");
        return FrameCard.EMBARKED_ICON;
    }
}
