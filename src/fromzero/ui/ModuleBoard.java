package fromzero.ui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.lwjgl.input.Keyboard;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.util.Misc;

import fromzero.State;
import fromzero.flotilla.Build;
import fromzero.flotilla.Crew;
import fromzero.flotilla.Extraction;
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
 * Build and Queue on the left, the frame in the middle, its grades and numbers on the right. Modules are dragged from
 * Your modules onto the frame and back, turned while dragging (right click, R or the mouse wheel), dropped over other
 * modules (those go to Your modules), and staffed by clicking them (left adds a crew, right takes one off).
 *
 * <p>0.7.0 (the author's third round of notes): the fleet's numbers left this page (the Fleet page has them); the frame's
 * grades and specialization are here; Your modules are packed by category at one size; synergies show in the module card
 * and, while Shift is held, in tooltips.
 */
public final class ModuleBoard {

    private static final float M = 20f;
    private static final float GAP = 8f;
    private static final float TILE_H = 92f;
    private static final float DETAIL_H = 338f;
    private static final float QUEUE_H = 52f;
    /** 0.7.0: the badges on this page. */
    private static final float SMALL_BADGE = 46f;
    /** 0.7.0: Your modules are drawn at one size, whatever the frame (the Longhaul's small cells hid them). */
    private static final float STOCK_MIN = 30f;
    private static final float STOCK_MAX = 44f;
    private static final int STOCK_COLS = 8;
    private static final Color STOCK_EDGE = new Color(0, 0, 0, 200);
    static final String SEARCH = "module_search";

    enum Tab { STOCK, BUILD, QUEUE }

    private final FromZeroPage.Panel p;

    /** Kept while the game runs so the page reopens where it was. */
    private static Tab tab = Tab.STOCK;
    private static String category;
    private static String search = "";
    /** 1.11.0 (FZ-143): the Build tab's size filter: a size rank, or -1 for every size. */
    private static int size = -1;
    private static String chosen;
    private static int page;
    /** 0.5.0: Show placement (the empty cells) is on by default on this page. */
    private static boolean placement = true;
    private float stockScroll;
    /**
     * 0.18.1 (FZ-85): the frame picture's zoom (1 fits the area) and how far it was dragged, kept for one frame; the
     * mouse wheel over it zooms toward the cursor, dragging an empty spot moves it, Fit resets.
     */
    private static float zoom = 1f;
    private static float panX, panY;
    private static String zoomFrame;
    /** 0.25.1 (FZ-103): the first line shown of the AI cores and of the queue, and where the AI cores are (the wheel). */
    private int coresFirst, queueFirst;
    private float coresX, coresTop = -1f;
    private static final float ZOOM_MAX = 5f;
    private float boxX, boxY, boxW, boxH;
    private boolean panning;
    private float panFromX, panFromY, panMouseX, panMouseY;

    /**
     * A module of Your modules where the packing put it: the top left of its turned shape, and its turn. 0.26.1: y is
     * from the top of the list's contents; {@link #stockY} turns it into the panel's.
     */
    private static final class Shown {
        final Module m;
        final float x, y;
        final int rot;

        Shown(Module m, float x, float y, int rot) {
            this.m = m;
            this.x = x;
            this.y = y;
            this.rot = rot;
        }
    }

    // Laid out by build()
    private GridView view;
    private float leftX, leftW, top, bottom;
    private float stockTop;
    private float stockCell;
    private float stockContent;
    private final List<Shown> stockShown = new ArrayList<>();
    /** 0.26.1 (FZ-109): the group names of Your modules and their y in the list's contents. */
    private final List<LabelAPI> stockHeads = new ArrayList<>();
    private final List<Float> stockHeadY = new ArrayList<>();
    private static final float STOCK_HEAD_H = 18f;
    private float[] shapeBox;
    private Modules.Type shapeType;

    // The mouse
    private Module pressed;
    private boolean dragging;
    /** 0.9.2 (FZ-62): what pressing Build did, shown on that module's card until another module is chosen. */
    private String queuedNote, queuedNoteId;
    private java.awt.Color queuedNoteColor;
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
        boxX = centerX;
        boxY = gridTop;
        boxW = centerW;
        boxH = bottom - gridTop;
        if (f != null && !f.id.equals(zoomFrame)) {
            zoomFrame = f.id;
            coresFirst = 0;
            zoom = 1f;
            panX = 0f;
            panY = 0f;
        }
        if (f != null) view = makeView(f);

        float tw = (leftW - 8f) / 3f;
        p.toggle("mtab_stock", "Your modules (" + State.get().stock().size() + ")", leftX, top, tw, 30f,
                tab == Tab.STOCK);
        p.toggle("mtab_build", "Build", leftX + tw + 4f, top, tw, 30f, tab == Tab.BUILD);
        int queued = State.get().builds().size();
        p.toggle("mtab_queue", "Queue" + (queued == 0 ? "" : " (" + queued + ")"), leftX + 2 * (tw + 4f), top, tw, 30f,
                tab == Tab.QUEUE);
        stockShown.clear();
        stockHeads.clear();
        stockHeadY.clear();
        coresTop = -1f;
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
        p.label(f.name + (m == null || m.name.equals(f.name) ? "" : "  (" + m.name + ")"), Canvas.GOLD, centerX, top + 2f, centerW - 150f, 26f,
                Alignment.LMID, Fonts.INSIGNIA_LARGE);
        p.button("mplace", placement ? "Show hull" : "Show placement", centerX + centerW - 140f, top, 140f, 30f, true);
        boolean moved = zoom > 1.001f || Math.abs(panX) > 0.5f || Math.abs(panY) > 0.5f;
        p.button("mfit", "Fit", centerX + centerW - 200f, top, 56f, 30f, moved);
        p.tip(centerX + centerW - 200f, top, 56f, 30f, "Shows the whole frame again.",
                "Use the mouse wheel to zoom in and out. Drag an empty spot to move the frame around.");
        rightPanel(f, rightX, top, rightW);
    }

    /** The frame picture at the page's zoom and drag, kept from leaving its area altogether. */
    private GridView makeView(Frame f) {
        GridView v = GridView.at(f, boxX, boxY, boxW, boxH, zoom, panX, panY);
        if (v == null) return null;
        // At least a quarter of the area keeps some of the picture.
        float minX = boxX + boxW * 0.25f - v.w;
        float maxX = boxX + boxW * 0.75f;
        float minY = boxY + boxH * 0.25f - v.h;
        float maxY = boxY + boxH * 0.75f;
        float dx = Math.max(minX, Math.min(maxX, v.x)) - v.x;
        float dy = Math.max(minY, Math.min(maxY, v.y)) - v.y;
        if (dx != 0f || dy != 0f) {
            panX += dx;
            panY += dy;
            v = GridView.at(f, boxX, boxY, boxW, boxH, zoom, panX, panY);
        }
        return v;
    }

    private boolean inBox(float x, float y) {
        return x >= boxX && x <= boxX + boxW && y >= boxY && y <= boxY + boxH;
    }

    /**
     * Your modules (0.7.0, the author: "put freighters near freighting, quarters near quarters"): one group per
     * category, each packed tightly on a grid of cells, every module turned the way that fits lowest. 0.26.1 (FZ-109):
     * everything is laid out and {@link #drawUnder} cuts it to the list, so what is half in view is drawn half.
     */
    private void stockList(float y) {
        List<Module> stock = new ArrayList<>(State.get().stock());
        List<Modules.Type> order = Modules.get().allTypes();
        stockCell = (float) Math.floor(Math.max(STOCK_MIN, Math.min(STOCK_MAX, (leftW - 16f) / STOCK_COLS)));
        int cols = Math.max(4, (int) ((leftW - 16f) / stockCell));
        // 0.16.0 (FZ-72): XL modules are up to 6 cells wide; the packing grid is never narrower than the narrowest
        // turn of any module, so every one fits.
        for (Modules.Type t : order) cols = Math.max(cols, Math.min(t.width(0), t.width(1)));
        y = categoryRow(y);
        // 0.18.1 (FZ-85): only the chosen category, as on Build.
        if (category != null) stock.removeIf(m -> m.type() == null || !category.equals(Modules.get().categoryOf(m.type())));
        stockTop = y;
        p.box(leftX, y, leftW, bottom - y, Canvas.CARD, Canvas.CARD_EDGE);
        if (stock.isEmpty()) {
            p.text(category == null ? "You don't have any spare modules." : "You don't have any spare modules of this kind.", Misc.getGrayColor(), leftX + 10f, y + 10f,
                    leftW - 20f);
            stockContent = 0f;
            stockScroll = 0f;
            return;
        }
        float x0 = leftX + 8f;
        float cy = 0f;
        // 0.26.0 (FZ-104): the unique modules that belong to no category come last.
        List<Modules.Category> groups = new ArrayList<>(Modules.get().categories);
        Modules.Category rares = new Modules.Category();
        rares.name = "Unique";
        groups.add(rares);
        for (Modules.Category cat : groups) {
            List<Module> group = new ArrayList<>();
            for (Module m : stock) {
                if (m.type() != null && java.util.Objects.equals(cat.id, Modules.get().categoryOf(m.type()))) group.add(m);
            }
            if (group.isEmpty()) continue;
            // Big ones first, the same kind together: they pack tighter.
            group.sort((a, b) -> {
                int s = Integer.compare(b.type().size(), a.type().size());
                return s != 0 ? s : Integer.compare(order.indexOf(a.type()), order.indexOf(b.type()));
            });
            LabelAPI head = Global.getSettings().createLabel(cat.name + " (" + group.size() + ")", Fonts.DEFAULT_SMALL);
            head.setColor(Misc.getGrayColor());
            head.setAlignment(Alignment.LMID);
            head.getPosition().setSize(leftW - 16f, STOCK_HEAD_H);
            stockHeads.add(head);
            stockHeadY.add(cy);
            cy += 20f;
            List<boolean[]> used = new ArrayList<>();
            int rowsUsed = 0;
            for (Module m : group) {
                int[] at = pack(m.type(), used, cols);
                rowsUsed = Math.max(rowsUsed, at[1] + m.type().height(at[2]));
                stockShown.add(new Shown(m, x0 + at[0] * stockCell, cy + at[1] * stockCell, at[2]));
            }
            cy += rowsUsed * stockCell + 12f;
        }
        stockContent = cy + 6f;
        // A list that got shorter (modules placed, another category) never stays scrolled past its end.
        stockScroll = Math.min(stockScroll, Math.max(0f, stockContent - (bottom - stockTop) + 8f));
    }

    /** Where a y of the list's contents is on the panel, as far as the list is scrolled. */
    private float stockY(float y) {
        return stockTop + 6f - stockScroll + y;
    }

    /** Whether any of it is in view, from {@code y} of the list's contents down {@code h}. */
    private boolean stockInView(float y, float h) {
        return stockY(y) + h > stockTop && stockY(y) < bottom;
    }

    /**
     * Where the shape fits on the packing grid: the turn and place whose bottom is highest, then the highest row, then
     * the leftmost column. Marks its cells and returns {col, row, rot}.
     */
    private static int[] pack(Modules.Type t, List<boolean[]> used, int cols) {
        int[] best = null;
        int bestBottom = Integer.MAX_VALUE;
        for (int rot = 0; rot < 4; rot++) {
            if (t.width(rot) > cols) continue;
            int[][] cells = t.cells(rot);
            for (int row = 0; row + t.height(rot) <= bestBottom; row++) {
                int found = -1;
                for (int col = 0; col + t.width(rot) <= cols; col++) {
                    if (free(used, cells, col, row)) {
                        found = col;
                        break;
                    }
                }
                if (found < 0) continue;
                int bottom = row + t.height(rot);
                if (best == null || bottom < bestBottom || (bottom == bestBottom && (row < best[1]
                        || (row == best[1] && found < best[0])))) {
                    best = new int[] {found, row, rot};
                    bestBottom = bottom;
                }
                break;
            }
        }
        if (best == null) best = new int[] {0, used.size(), 0};
        for (int[] c : t.cells(best[2])) {
            int r = best[1] + c[1];
            while (used.size() <= r) used.add(new boolean[cols]);
            used.get(r)[best[0] + c[0]] = true;
        }
        return best;
    }

    private static boolean free(List<boolean[]> used, int[][] cells, int col, int row) {
        for (int[] c : cells) {
            int r = row + c[1];
            if (r < used.size() && used.get(r)[col + c[0]]) return false;
        }
        return true;
    }

    // ---- Build: categories, search, tiles, pages and the chosen module ----

    /** The module types with a blueprint, in the chosen category and size, matching the search. */
    private static List<Modules.Type> shownTypes() {
        List<Modules.Type> out = new ArrayList<>();
        String q = search.trim().toLowerCase(Locale.ROOT);
        for (Modules.Type t : Modules.get().allTypes()) {
            if (!State.get().blueprints().contains(t.id)) continue;
            if (category != null && !category.equals(Modules.get().categoryOf(t))) continue;
            if (size >= 0 && Modules.sizeRank(t.size) != size) continue;
            if (!q.isEmpty() && !t.name.toLowerCase(Locale.ROOT).contains(q)) continue;
            out.add(t);
        }
        return out;
    }

    private void buildList(float y) {
        y = categoryRow(y);
        buildListBelow(y);
    }

    /**
     * The categories: All, then one icon each. 0.12.0: the buttons share the column's width. 0.18.1 (FZ-85, the author:
     * "I also want filtering by type in "your modules", same as "build""): on Your modules too, the same choice.
     */
    private float categoryRow(float y) {
        int cats = Math.max(1, Modules.get().categories.size());
        float allW = 46f;
        float step = Math.min(46f, (leftW - allW - 4f) / cats);
        float bw = step - 4f;
        float icon = Math.min(28f, bw - 8f);
        p.toggle("mcat:", "All", leftX, y, allW, 34f, category == null);
        float cx = leftX + allW + 4f;
        for (Modules.Category cat : Modules.get().categories) {
            p.toggle("mcat:" + cat.id, "", cx, y, bw, 34f, cat.id.equals(category));
            // 0.21.8: an icon with a "/" is a picture path (our own stability and cargo icons, tinted like the stat
            // lines); anything else a commodity id.
            boolean own = cat.icon.contains("/");
            p.picture(own ? cat.icon : FrameCard.commodityIcon(cat.icon), cx + (bw - icon) / 2f, y + (34f - icon) / 2f, icon,
                    icon, own ? FrameCard.tint(cat.icon) : null);
            p.tip(cx, y, bw, 34f, cat.name);
            cx += step;
        }
        return y + 42f;
    }

    private void buildListBelow(float y) {
        // The search box: click it and type; the list follows every key.
        boolean typing = p.typingSearch();
        if (typing) search = p.typedNow();
        // 1.11.0 (FZ-143, the author: "filters for size as well"): S, M, L and XL right of the search; the picked one
        // clicked again shows every size.
        float sizesW = Modules.sizeCount() * 36f;
        float searchW = leftW - 40f - sizesW;
        p.button("msearch", "", leftX, y, searchW, 28f, true);
        String shown = search.isEmpty() && !typing ? "Search" : search + (typing ? "_" : "");
        p.text(shown, search.isEmpty() && !typing ? Misc.getGrayColor() : Misc.getTextColor(), leftX + 8f, y + 5f,
                searchW - 16f);
        p.button("msearch_clear", "x", leftX + searchW + 4f, y, 30f, 28f, !search.isEmpty());
        for (int i = 0; i < Modules.sizeCount(); i++) {
            float sx = leftX + leftW - sizesW + i * 36f + 4f;
            p.toggle("msize:" + i, Modules.sizeLetter(i), sx, y, 32f, 28f, size == i);
            p.tip(sx, y, 32f, 28f, size == i ? "Click to show every size." : "Only shows " + Modules.sizeLetter(i) + " modules.");
        }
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
        if (types.isEmpty()) p.text(search.trim().isEmpty() ? "You can't build any modules like this yet."
                : "No modules match your search.", Misc.getGrayColor(), leftX, y + 4f, leftW);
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

    /**
     * The chosen module (0.7.0, the author: "a dedicated like synergies, then a divider, and then the thing that you have
     * on the tooltips"): its shape and name, its synergies and how to get each (good in green, bad in red), a line, what
     * it does, its cost and Build.
     */
    private void detail(Modules.Type t, float x, float y, float w) {
        p.box(x, y, w, DETAIL_H, Canvas.CARD, Canvas.CARD_EDGE);
        float cell = (float) Math.floor(Math.min(56f / t.h, 84f / t.w));
        shapeBox = new float[] {x + 10f, y + 10f, cell};
        shapeType = t;
        float tx = x + 10f + Math.max(t.w * cell, 56f) + 12f;
        float tw = x + w - 10f - tx;
        p.text(t.name, Canvas.GOLD, tx, y + 10f, tw);
        Modules.Category cat = Modules.get().category(Modules.get().categoryOf(t));
        p.text("Size " + Modules.sizeName(t.size) + (cat == null ? "" : ", " + cat.name), Misc.getGrayColor(), tx, y + 30f, tw);
        // 1.9.0 (FZ-138): weight and crew beside the picture, under the size, so the longest cards (Mining Drone Bay) fit
        // above the Build button. A fab's crew line is a sentence: that one stays on its own row below.
        float hy = FrameCard.statLine(p, FrameCard.WEIGHT_ICON, "Weight " + Canvas.red(FrameCard.num(t.weight)), tx, y + 50f,
                tw * 0.45f);
        boolean crewBelow = t.crew > 0 && t.isFabricator();
        if (t.crew > 0 && !crewBelow) {
            FrameCard.statLine(p, FrameCard.EMBARKED_ICON, crewLine(t), tx + tw * 0.45f, y + 50f, tw * 0.55f);
        }
        float sy = Math.max(y + 10f + t.h * cell, hy) + 6f;

        List<Modules.Synergy> syn = synergiesOf(t);
        // 0.12.0: "Synergies: none." on one line, so production modules' extra lines fit above the Build button.
        if (syn.isEmpty()) {
            p.marked("This module has no synergies.", Misc.getGrayColor(), x + 10f, sy, w - 20f);
            sy += 20f;
        } else {
            p.text("Synergies", Canvas.GOLD, x + 10f, sy, w - 20f);
            sy += 20f;
        }
        if (syn.size() > 2) {
            // 0.10.0: three or more (the labs) only fit by name; each one's line is on hover.
            StringBuilder names = new StringBuilder();
            String[] lines = new String[syn.size()];
            for (int i = 0; i < syn.size(); i++) {
                Modules.Synergy s = syn.get(i);
                if (i > 0) names.append(", ");
                names.append(good(s) ? Canvas.green(s.name) : Canvas.red(s.name));
                lines[i] = synergyLine(s, true);
            }
            float top = sy;
            LabelAPI l = p.marked(names.toString(), Misc.getTextColor(), x + 10f, sy, w - 20f);
            sy += Math.max(18f, l.autoSizeToWidth(w - 20f).getHeight() + 2f);
            p.tip(x + 10f, top, w - 20f, sy - top, lines);
        } else {
            for (Modules.Synergy s : syn) {
                // 0.15.0 (FZ-70): the name in green (red for a bad one), then a plain sentence.
                LabelAPI l = p.marked(synergyLine(s, true), Misc.getTextColor(), x + 10f, sy,
                        w - 20f);
                sy += Math.max(18f, l.autoSizeToWidth(w - 20f).getHeight() + 2f);
            }
        }
        sy += 4f;
        p.box(x + 10f, sy, w - 20f, 1f, Canvas.CARD_EDGE, null);
        sy += 7f;

        sy = FrameCard.statLine(p, effectIcon(t), Canvas.green(effectLine(t, t.amount)), x + 10f, sy, w - 20f);
        for (String[] line : produceLines(t, 1f)) {
            float top = sy;
            sy = FrameCard.statLine(p, line[0], line.length > 2 ? line[2] : line[1], x + 10f, sy, w - 20f);
            if (line.length > 2) p.tip(x + 10f, top, w - 20f, sy - top, line[3]);
        }
        if (crewBelow) sy = FrameCard.statLine(p, FrameCard.EMBARKED_ICON, crewLine(t), x + 10f, sy, w - 20f);
        sy += 2f;
        FrameCard.costIcons(p, t.cost(), GamePlayer.INSTANCE, x + 10f, sy, w - 20f);
        // 0.12.0: the fabricator's work on the cost icons' row, at its right (a line less, for production modules).
        // 0.27.0 (FZ-111): and the days that is now.
        float days = Workshop.buildDays(t);
        String takes = days < 0f ? "" : ", " + dayText(days);
        p.label(fromzero.RuleHooks.oneDay() ? "1 day" : FrameCard.num(t.work()) + " crew-days" + takes, Misc.getGrayColor(), x + 10f, sy + 22f, w - 20f, 20f,
                Alignment.RMID, Fonts.DEFAULT_SMALL);
        p.tip(x + 10f, sy + 22f, w - 20f, 20f, fromzero.RuleHooks.oneDay() ? "Any Module Fab with crew builds it in a day."
                : "Building it takes " + FrameCard.num(t.work()) + " crew-days of work."
                + (days < 0f ? "" : " Your fastest Module Fab would finish it in " + dayText(days) + "."));
        // 0.9.2 (FZ-62, the author: "the queued small hauler text to go under the build, if possible, or above it next to
        // the metals cost"): on the cost line, at its right.
        if (queuedNote != null && t.id.equals(queuedNoteId)) {
            p.label(queuedNote, queuedNoteColor, x + 10f, sy + 2f, w - 20f, 20f, Alignment.RMID, Fonts.DEFAULT_SMALL);
        }
        String why = Workshop.cannotBuild(t);
        // 0.27.0 (FZ-111): several at once.
        float bw = w - 20f - 104f;
        p.button("mod_build:" + t.id, "Build", x + 10f, y + DETAIL_H - 34f, bw, 26f, why == null);
        if (why != null) p.tip(x + 10f, y + DETAIL_H - 34f, bw, 26f, why);
        String whyMany = Workshop.cannotBuild(t, MANY);
        p.button("mod_buildmany:" + t.id, "Build " + MANY, x + 16f + bw, y + DETAIL_H - 34f, 98f, 26f, whyMany == null);
        if (whyMany != null) p.tip(x + 16f + bw, y + DETAIL_H - 34f, 98f, 26f, whyMany);
    }

    /** What the second Build button queues. */
    private static final int MANY = 5;

    /** "12 days", or "under a day". */
    private static String dayText(float days) {
        int d = (int) Math.ceil(days - 1e-3f);
        return days < 1f ? "under a day" : d + (d == 1 ? " day" : " days");
    }

    /** A synergy that helps: green; one that hurts: red. */
    static boolean good(Modules.Synergy s) {
        return s.good();
    }

    /**
     * 0.15.0 (FZ-70, the author: "Living decks: If adjacent to any berthing module, +1 embarked crew room"): the name,
     * green for a good synergy and red for a bad one when {@code lit}, then its sentence.
     */
    static String synergyLine(Modules.Synergy s, boolean lit) {
        return synergyLine(s, lit, gives(s));
    }

    private static String synergyLine(Modules.Synergy s, boolean lit, String gives) {
        String name = !lit ? s.name : good(s) ? Canvas.green(s.name) : Canvas.red(s.name);
        return name + ": " + s.desc.replace("{n}", gives);
    }

    /** 1.1.0 (FZ-123): "+15%", "-1", what a synergy gives with the research done so far. */
    static String gives(Modules.Synergy s) {
        return gives(Flotilla.plus(s), Flotilla.share(s));
    }

    private static String gives(int plus, float amount) {
        if (plus != 0) return (plus > 0 ? "+" : "") + plus;
        float share = amount * 100f;
        return (share < 0f ? "-" : "+") + FrameCard.short1(Math.abs(share)) + "%";
    }

    /** "Needs 3 crew" and, for a fabricator, what its crew does. */
    static String crewLine(Modules.Type t) {
        // 0.25.0 (FZ-101, Drone-assisted crews): the crew it needs for full strength.
        int crew = fromzero.research.Perks.crewNeeded(t);
        // 1.10.0 (FZ-140): the rules can take all of it away.
        if (crew <= 0) return "Needs no crew" + (t.isFabricator() ? ", does " + FrameCard.num(t.output()) + " crew-days of work a day" : "");
        if (t.isFabricator()) {
            return crew == t.crew && t.amount == 1f ? "Needs " + crew + " crew, who each do a crew-day of work a day"
                    : "Needs " + crew + " crew, who do " + FrameCard.num(t.output()) + " crew-days of work a day";
        }
        return "Needs " + crew + " crew";
    }

    /** 0.7.0: the synergies that lift this module (a Quarters is lifted by Berthing, not the other way round). */
    static List<Modules.Synergy> synergiesOf(Modules.Type t) {
        List<Modules.Synergy> out = new ArrayList<>();
        for (Modules.Synergy s : Modules.get().synergies) {
            // 0.17.0 (FZ-78, the author: "do not display the synergies until you know the thing that gives you that
            // technology"): a synergy with a kind of module you have no blueprint for stays hidden.
            // 1.1.0 (FZ-123): also one with a unique module you don't have.
            if (t.family.equals(s.family) && known(s.touching) && known(s.through)
                    && (s.touchingRule == null || fromzero.flotilla.Rares.owned(s.touchingRule))) out.add(s);
        }
        return out;
    }

    /** 0.17.0: you have a blueprint for some module of this family (or the synergy needs no other family). */
    static boolean known(String family) {
        if (family == null) return true;
        for (Modules.Type o : Modules.get().allTypes()) {
            if (family.equals(o.family) && State.get().blueprints().contains(o.id)) return true;
        }
        return false;
    }

    private void queueList(float y) {
        List<Build> builds = new ArrayList<>(State.get().builds());
        builds.removeIf(b -> b.type() == null);
        if (builds.isEmpty()) {
            p.text("The build queue is empty.", Misc.getGrayColor(), leftX, y + 4f, leftW);
            return;
        }
        // 0.25.1 (FZ-103): a queue longer than the page scrolls.
        int fit = Math.max(1, (int) ((bottom - y) / QUEUE_H));
        if (builds.size() > fit) fit = Math.max(1, (int) ((bottom - y - 18f) / QUEUE_H));
        queueFirst = Math.max(0, Math.min(queueFirst, builds.size() - fit));
        int last = Math.min(builds.size(), queueFirst + fit);
        if (builds.size() > fit) {
            p.text((queueFirst + 1) + " to " + last + " of " + builds.size() + " (scroll for more)", Misc.getGrayColor(), leftX,
                    y + fit * QUEUE_H, leftW);
        }
        for (int i = queueFirst; i < last; i++) {
            Build b = builds.get(i);
            Modules.Type t = b.type();
            Module fab = Workshop.fabricatorOf(b);
            Frame on = fab == null ? null : Workshop.frameOf(fab);
            p.box(leftX, y, leftW, QUEUE_H - 4f, Canvas.ROW, fab != null ? Canvas.GOLD : Canvas.CARD_EDGE);
            p.picture(GridView.art(t), leftX + 4f, y + 4f, QUEUE_H - 12f, QUEUE_H - 12f);
            float tx = leftX + QUEUE_H;
            float tw = leftW - QUEUE_H - 86f - 30f;
            p.text(t.name + ": " + Math.round(100f * Math.min(1f, b.done / t.work())) + "%", Misc.getTextColor(), tx, y + 5f,
                    tw);
            String status;
            if (fab == null) status = "It's waiting for a Module Fab";
            else if (Flotilla.strength(fab) <= 0f) status = "The Module Fab has no crew";
            else {
                int left = (int) Math.ceil(Workshop.daysLeft(b));
                status = left + (left == 1 ? " day left" : " days left");
            }
            p.text(status, Misc.getGrayColor(), tx, y + 24f, tw);
            p.button("mod_up:" + b.id, "^", leftX + leftW - 110f, y + 12f, 26f, QUEUE_H - 28f,
                    fab == null && i > 0 && builds.get(i - 1).fab == null);
            p.tip(leftX + leftW - 110f, y + 12f, 26f, QUEUE_H - 28f, UP_TIP);
            p.tip(leftX, y, leftW - 116f, QUEUE_H - 4f, fromzero.RuleHooks.oneDay() ? "Building it takes a day."
                    : FrameCard.num(b.done) + " of " + FrameCard.num(t.work())
                    + " crew-days of work are done.", on == null ? "It's waiting for a free Module Fab with crew that can build this size."
                    : "It's being built by the " + fab.type().name + " on " + on.name + ", which does "
                    + FrameCard.one(Flotilla.workRate(on, fab) * Workshop.share(b)) + " crew-days of work a day.");
            if (b.done <= 0f) {
                p.button("mod_cancel:" + b.id, "Cancel", leftX + leftW - 80f, y + 10f, 74f, QUEUE_H - 24f, true);
                p.tip(leftX + leftW - 80f, y + 10f, 74f, QUEUE_H - 24f, "You'll get back everything you paid.");
            }
            y += QUEUE_H;
        }
    }

    /** 0.27.0 (FZ-111): the ^ button of the module, research and production queues. */
    static final String[] UP_TIP = {"Click to move it to the top of the queue.", "Shift + click to move it up one place."};

    // ---- The right panel: this frame ----

    /**
     * The frame's grades, its specialization, its weight, supplies, fuel use, what its modules add (in the campaign
     * panel's order and colors), the crew, and Fill every module.
     */
    private void rightPanel(Frame f, float x, float y, float w) {
        List<Frame> all = Frames.owned();
        float cargo = 0f, fuel = 0f, crew = 0f, sensor = 0f;
        // 0.20.0 (FZ-84, FZ-34): what this frame does for the whole fleet.
        float fun = 0f, maint = 0f, recycle = 0f, mix = 0f, salvage = 0f;
        for (Module mod : f.modules()) {
            Modules.Family fam = mod.type() == null ? null : Modules.get().family(mod.type().family);
            if (fam == null) continue;
            float e = Flotilla.effect(f, mod, all);
            if (Modules.CARGO.equals(fam.effect)) cargo += e;
            else if (Modules.FUEL.equals(fam.effect)) fuel += e;
            else if (Modules.CREW.equals(fam.effect)) crew += e;
            else if (Modules.SENSOR.equals(fam.effect)) sensor += e;
            else if (Modules.STABILITY.equals(fam.effect)) fun += e;
            else if (Modules.MAINTENANCE.equals(fam.effect)) maint += e;
            else if (Modules.RECYCLE.equals(fam.effect)) recycle += e;
            else if (Modules.MIXTURE.equals(fam.effect)) mix += e;
            else if (Modules.SALVAGE.equals(fam.effect)) salvage += e;
        }
        y += 40f;
        // 0.8.0 (FZ-57, the author: "the text on the right doesn't have a background"): a dark panel, and the game's
        // section headings between the groups.
        p.panelBox(x - 8f, y - 8f, w + 16f, bottom - y + 8f);
        y = FrameCard.badges(p, f, x, y, SMALL_BADGE, 8f) + 10f;
        y = FrameCard.specializationLine(p, f, x, y, w) + 2f;
        // 0.28.0 (FZ-106): a unique frame's rule, when it is about the modules.
        String rule = fromzero.frames.Uniques.modulesLine(f);
        if (rule != null) {
            p.text(rule, Canvas.GOLD, x, y, w);
            p.tip(x, y, w, 20f, fromzero.frames.Uniques.text(f.model(), f));
            y += 24f;
        }
        float ly = y;
        y = FrameCard.statLine(p, FrameCard.WEIGHT_ICON, "Weight " + Canvas.red(FrameCard.num(Flotilla.weight(f))), x, y,
                w);
        y = FrameCard.statLine(p, FrameCard.THRUST_ICON, "Thrust " + FrameCard.num(Flotilla.thrust(f)), x, y, w);
        // 0.22.0 (the author: "Stop tutorializing things in 3 different places"): the fleet's burn as it is now.
        String burnLine = FrameCard.fleetBurnLine();
        if (burnLine != null) p.tip(x, ly, w, y - ly, burnLine);
        y += 4f;
        p.section("Consumption", x, y, w);
        y += Canvas.SECTION_H + 4f;
        ly = y;
        y = FrameCard.statLine(p, FrameCard.SUPPLIES_ICON, FrameCard.one(Flotilla.supplies(f)) + " / month", x, y, w);
        y = FrameCard.statLine(p, FrameCard.FUEL_ICON, FrameCard.one(Flotilla.fuelUse(f)) + " / ly", x, y, w);
        p.tip(x, ly, w, y - ly, "The supplies this frame uses each month and the fuel it burns per light-year.");
        if (cargo > 0 || crew > 0 || fuel > 0) {
            y += 4f;
            p.section("Capacity", x, y, w);
            y += Canvas.SECTION_H + 4f;
            ly = y;
            if (cargo > 0) y = FrameCard.statLine(p, FrameCard.CARGO_ICON, Canvas.green("+" + FrameCard.num(cargo)), x, y, w);
            if (crew > 0) y = FrameCard.statLine(p, FrameCard.CREW_ICON, Canvas.green("+" + FrameCard.num(crew)), x, y, w);
            if (fuel > 0) y = FrameCard.statLine(p, FrameCard.FUEL_ICON, Canvas.green("+" + FrameCard.num(fuel)), x, y, w);
            p.tip(x, ly, w, y - ly, "The space this frame's modules add to your fleet.");
        }
        y += 4f;
        p.section("Sensors", x, y, w);
        y += Canvas.SECTION_H + 4f;
        ly = y;
        if (sensor > 0) {
            y = FrameCard.statLine(p, FrameCard.SENSOR_ICON, Canvas.green("+" + FrameCard.num(sensor)), x, y, w);
        }
        y = FrameCard.statLine(p, FrameCard.PROFILE_ICON, FrameCard.num(Flotilla.profile(f)), x, y, w);
        p.tip(x, ly, w, y - ly, (sensor > 0 ? "The sensor range this frame adds to your fleet, and its sensor profile."
                : "This frame's sensor profile.") + " Only the " + Global.getSettings().getInt("maxSensorShips")
                + " biggest ships or frames in your fleet count.");
        // 0.12.0 (FZ-67): the frame's labs and production modules, each with its AI core.
        List<Module> takers = new ArrayList<>();
        // 0.27.0 (FZ-110): and the ones that take a colony item, once Colony item sockets are researched.
        boolean sockets = fromzero.flotilla.ColonyItems.on();
        for (Module mod : f.modules()) {
            if (Modules.get().takesCore(mod.type()) || (sockets && fromzero.flotilla.ColonyItems.takes(mod.type()))) {
                takers.add(mod);
            }
        }
        // 0.15.0 (FZ-71): the previous and next frame buttons are at the panel's foot.
        float end = all.size() > 1 ? bottom - 34f : bottom;
        // 0.25.1 (FZ-103): the AI cores always have room for one line; the whole fleet's block gives way.
        int lines = (fun > 0 ? 1 : 0) + (maint > 0 ? 1 : 0) + (recycle > 0 ? 1 : 0) + (mix > 0 ? 1 : 0) + (salvage > 0 ? 1 : 0);
        float crewBlock = 4f + Canvas.SECTION_H + 4f + 22f + 4f + 34f;
        boolean room = takers.isEmpty() || y + 4f + Canvas.SECTION_H + 4f + lines * 22f + crewBlock + Canvas.SECTION_H + 4f
                + 30f + 18f <= end;
        if (lines > 0 && room) {
            y += 4f;
            p.section("Whole fleet", x, y, w);
            y += Canvas.SECTION_H + 4f;
            ly = y;
            if (fun > 0) {
                y = FrameCard.statLine(p, FrameCard.STABILITY_ICON,
                        Canvas.green("+" + FrameCard.short1(fun) + " stability"), x, y, w);
            }
            if (maint > 0) {
                y = FrameCard.statLine(p, FrameCard.SUPPLIES_ICON, Canvas.green("-" + FrameCard.short1(maint) + "% supplies"), x, y, w);
            }
            if (recycle > 0) {
                y = FrameCard.statLine(p, FrameCard.FUEL_ICON, Canvas.green("-" + FrameCard.short1(recycle) + "% fuel use"), x, y, w);
            }
            if (mix > 0) {
                y = FrameCard.statLine(p, FrameCard.THRUST_ICON, Canvas.green("+" + FrameCard.short1(mix) + "% thrust"), x, y, w);
            }
            if (salvage > 0) {
                y = FrameCard.statLine(p, FrameCard.commodityIcon("metals"), Canvas.green("+" + FrameCard.short1(salvage) + "% salvage"),
                        x, y, w);
            }
            p.tip(x, ly, w, y - ly, "The bonuses this frame's modules give your whole fleet.",
                    "The more of the same bonus you have, the less each new module adds. You can see the total on the"
                            + " Fleet page.");
        }
        y += 4f;
        p.section("Crew", x, y, w);
        y += Canvas.SECTION_H + 4f;
        Flotilla.Totals t = Crew.totals();
        int embarked = Crew.embarked();
        boolean short_ = embarked < t.needed;
        String crewText = (short_ ? Canvas.red(String.valueOf(embarked)) : String.valueOf(embarked)) + " / " + t.needed;
        float cy = y;
        y = FrameCard.statLine(p, FrameCard.EMBARKED_ICON, crewText, x, y, w);
        p.tip(x, cy, w, y - cy, "How many embarked crew you have, and how many your modules need.",
                "Left click a module to add one crew, right click to take one out.");
        y += 4f;
        p.button("crew_fill", "Fill every module", x, y, w, 26f, Crew.spare() > 0 && lacking() > 0);
        p.tip(x, y, w, 26f, "Fills every module that still needs crew with your free crew.");
        y += 34f;
        // 0.15.0 (FZ-71, the author: "bring back the arrows to switch ships in the modules screen ... on the bottom right,
        // on the stats panel with 2 buttons"): previous and next frame at the panel's foot.
        if (all.size() > 1) {
            float bw = (w - 6f) / 2f;
            p.button("mframe_prev", "<  Previous frame", x, end + 4f, bw, 26f, true);
            p.button("mframe_next", "Next frame  >", x + bw + 6f, end + 4f, bw, 26f, true);
        }
        // A click puts in the next AI core. 0.25.1 (FZ-103): more modules than fit scroll.
        if (takers.isEmpty()) return;
        // 1.9.0 (FZ-138, the author: "With a button that switches the focus from metals to rare metals and vice versa"): a
        // module with two kinds of goods has a second row under its AI core, a button that says what it makes. The same
        // module twice in a row here: its core, then its goods.
        List<Module> rows = new ArrayList<>();
        boolean refines = false;
        for (Module mod : takers) {
            rows.add(mod);
            if (!mod.type().switches()) continue;
            rows.add(mod);
            refines = true;
        }
        p.section(refines ? (sockets ? "AI cores, items and refineries" : "AI cores and refineries")
                : sockets ? "AI cores and colony items" : "AI cores", x, y, w);
        y += Canvas.SECTION_H + 4f;
        int fit = Math.max(1, (int) ((end - y + 4f) / 30f));
        if (rows.size() > fit) fit = Math.max(1, (int) ((end - y - 14f) / 30f));
        coresFirst = Math.max(0, Math.min(coresFirst, rows.size() - fit));
        int last = Math.min(rows.size(), coresFirst + fit);
        if (rows.size() > fit) {
            coresX = x;
            coresTop = y;
            p.text((coresFirst + 1) + " to " + last + " of " + rows.size() + " (scroll for more)", Misc.getGrayColor(), x,
                    y + fit * 30f - 2f, w);
        }
        for (int i = coresFirst; i < last; i++) {
            Module mod = rows.get(i);
            if (i > 0 && rows.get(i - 1) == mod) {
                float sx = x + 28f;
                p.button("mswitch:" + mod.id, "", sx, y, w - 28f, 26f, true);
                p.picture(FrameCard.commodityIcon(first(mod.makes())), sx + 4f, y + 3f, 20f, 20f);
                p.text("Makes " + goodsNames(mod.makes()), Misc.getTextColor(), sx + 28f, y + 4f, w - 60f);
                p.tip(sx, y, w - 28f, 26f, "This " + mod.type().name + " makes " + goodsNames(mod.makes()) + " from "
                        + goodsNames(mod.uses()) + ".", "Click to switch it to " + goodsNames(mod.type().makes(!mod.alt)) + ".");
                y += 30f;
                continue;
            }
            String why = fromzero.flotilla.Cores.cannotChange(mod);
            boolean socket = sockets && fromzero.flotilla.ColonyItems.takes(mod.type());
            float cw = socket ? w - 30f : w;
            p.button("mcore:" + mod.id, "", x, y, cw, 26f, why == null);
            // 0.26.0 (FZ-104): the one that works in it, which may be the core of a Nexus Relay touching it.
            String core = fromzero.flotilla.Rares.core(Workshop.frameOf(mod), mod);
            // 1.16.0 (FZ-156): or none at all, with Isaura Venn in command.
            boolean venn = fromzero.flotilla.Rares.captainCore(Workshop.frameOf(mod), mod) != null;
            boolean relay = core != null && !venn && !core.equals(mod.core);
            // 1.4.0 (FZ-126): a core in a lab burns out; the row counts its days (its icon says which core it is).
            Module holder = fromzero.flotilla.Rares.coreHolder(Workshop.frameOf(mod), mod);
            boolean lab = Modules.get().isLab(mod.type());
            boolean burns = holder != null && (lab && !fromzero.flotilla.Cores.last() && !fromzero.RuleHooks.noLabCores() || fromzero.flotilla.Cores.burns(f, mod));
            boolean used = fromzero.flotilla.Cores.used(mod);
            String left = holder == null ? "" : fromzero.flotilla.Cores.days(fromzero.flotilla.Cores.daysLeft(holder));
            if (core != null) p.picture(FrameCard.commodityIcon(core), x + 4f, y + 3f, 20f, 20f);
            String name = mod.type().name + (!Modules.get().takesCore(mod.type()) ? "" : ": "
                    + (core == null ? "no core" : burns ? left + " left" : fromzero.flotilla.Cores.name(core)));
            p.text(name, core == null ? Misc.getGrayColor() : Misc.getTextColor(), x + 28f, y + 4f, cw - 32f);
            List<String> tip = new ArrayList<>();
            if (core != null) {
                tip.add(fromzero.flotilla.Cores.name(core) + (relay ? " of the Nexus Relay" : venn ? " (" + fromzero.captains.Captains.of(f).name() + ")" : "") + ": "
                        + fromzero.flotilla.Cores.effectText(mod.type(), Modules.get().effectiveCore(core) == null ? core
                                : Modules.get().effectiveCore(core).id) + "."
                        + (burns ? " Burns out after " + left + " of research." : ""));
            }
            if (lab && core == null && !fromzero.flotilla.Cores.last() && !fromzero.RuleHooks.noLabCores()) {
                tip.add("An AI core in a lab burns out after " + fromzero.flotilla.Cores.days(fromzero.flotilla.Cores.labCoreDays())
                        + " of research. Once it's been used, you can't get it back.");
            }
            if (venn && mod.core != null) tip.add("Your " + fromzero.flotilla.Cores.name(mod.core) + " isn't used.");
            tip.add(why != null ? why : used ? "Click twice to throw it out. It's been used, so you can't get it back."
                    : "Click to switch to your next AI core, or to none."
                            + (core == null ? "" : " The old one goes back to " + GamePlayer.goesTo(mod.coreFrom) + "."));
            p.tip(x, y, cw, 26f, tip.toArray(new String[0]));
            if (socket) {
                String none = fromzero.flotilla.ColonyItems.cannotChange(mod);
                p.button("mitem:" + mod.id, mod.item == null ? "+" : "", x + w - 26f, y, 26f, 26f, none == null);
                Modules.ColonyItem here = Modules.get().colonyItem(mod.item);
                if (here != null) {
                    p.picture(FrameCard.itemIcon(here.id), x + w - 24f, y + 2f, 22f, 22f);
                    p.tip(x + w - 26f, y, 26f, 26f, fromzero.flotilla.ColonyItems.name(here.id) + ": "
                            + fromzero.flotilla.ColonyItems.effectText(here, mod.type()) + ".",
                            "Click to switch to your next colony item, or to none. The old one goes back to "
                                    + GamePlayer.goesTo(mod.itemFrom) + ".");
                } else {
                    // 1.6.0 (FZ-131): which item, and what it does, before you have one.
                    List<String> what = new ArrayList<>();
                    for (Modules.ColonyItem c : fromzero.flotilla.ColonyItems.choices(mod.type())) {
                        what.add(fromzero.flotilla.ColonyItems.name(c.id) + ": "
                                + fromzero.flotilla.ColonyItems.effectText(c, mod.type()) + ".");
                    }
                    what.add(none != null ? none : "Click to put one in.");
                    p.tip(x + w - 26f, y, 26f, 26f, what.toArray(new String[0]));
                }
            }
            y += 30f;
        }
    }

    /** 1.4.0 (FZ-126): " Burns out after 62 days of research." for the module whose core it is, or "". */
    private static String burnText(Frame f, Module holder) {
        if (holder == null || holder.core == null || !fromzero.flotilla.Cores.burns(f, holder)) return "";
        return " Burns out after " + fromzero.flotilla.Cores.days(fromzero.flotilla.Cores.daysLeft(holder)) + " of research.";
    }

    /** "Beta Core and Catalytic Core": the AI core and colony item in a module, or "". */
    private static String inside(Module m) {
        // 1.4.0 (FZ-126): a core that worked in a lab doesn't come back.
        String core = m.core == null || fromzero.flotilla.Cores.used(m) ? "" : fromzero.flotilla.Cores.name(m.core);
        String item = m.item == null ? "" : fromzero.flotilla.ColonyItems.name(m.item);
        return core.isEmpty() || item.isEmpty() ? core + item : core + " and " + item;
    }

    static int lacking() {
        int n = 0;
        for (Frame f : Frames.owned()) {
            for (Module m : f.modules()) {
                Modules.Type t = m.type();
                int need = t == null || fromzero.research.Perks.unmanned(f, m) ? 0
                        : fromzero.research.Perks.crewNeeded(f, m);
                if (need > m.assigned) n += need - m.assigned;
            }
        }
        return n;
    }

    // ---- Drawing, every frame ----

    void drawUnder(float alpha) {
        if (view != null) {
            // 0.18.1 (FZ-85): the frame, zoomed and moved, stays inside its area.
            p.clipOn(boxX, boxY, boxW, boxH);
            view.drawPicture(p, alpha);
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
            p.clipOff();
        }
        if (!stockShown.isEmpty()) {
            // Inside the box's edge.
            p.clipOn(leftX + 1f, stockTop + 1f, leftW - 2f, bottom - stockTop - 2f);
            for (int i = 0; i < stockHeads.size(); i++) {
                if (!stockInView(stockHeadY.get(i), STOCK_HEAD_H)) continue;
                p.drawLabel(stockHeads.get(i), leftX + 8f, stockY(stockHeadY.get(i)), alpha);
            }
            for (Shown s : stockShown) {
                if (dragging && s.m == pressed) continue;
                if (!stockInView(s.y, s.m.type().height(s.rot) * stockCell)) continue;
                GridView.drawModule(p, s.m.type(), s.rot, s.x, stockY(s.y), stockCell, stockCell, alpha, null);
                outlineStock(s, STOCK_EDGE, 1f, alpha);
                if (!dragging && s.m == hover) outlineStock(s, GridView.HOVER, 2f, alpha);
            }
            p.clipOff();
        }
        if (shapeBox != null && shapeType != null) drawShape(shapeType, shapeBox[0], shapeBox[1], shapeBox[2], alpha);
    }

    /** A line around the outer edges of a stock module's cells, so modules packed side by side stay apart. */
    private void outlineStock(Shown s, Color col, float t, float alpha) {
        int[][] cells = s.m.type().cells(s.rot);
        float c = stockCell;
        for (int[] q : cells) {
            float cx = s.x + q[0] * c;
            float cy = stockY(s.y) + q[1] * c;
            if (!has(cells, q[0], q[1] - 1)) p.quad(cx, cy, c, t, col, alpha);
            if (!has(cells, q[0], q[1] + 1)) p.quad(cx, cy + c - t, c, t, col, alpha);
            if (!has(cells, q[0] - 1, q[1])) p.quad(cx, cy, t, c, col, alpha);
            if (!has(cells, q[0] + 1, q[1])) p.quad(cx + c - t, cy, t, c, col, alpha);
        }
    }

    private static boolean has(int[][] cells, int x, int y) {
        for (int[] q : cells) if (q[0] == x && q[1] == y) return true;
        return false;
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
            p.clipOn(boxX, boxY, boxW, boxH);
            GridView.drawModule(p, t, dragRot, view.cellX(snap[0], snap[1]), view.cellY(snap[0], snap[2]),
                    view.cw(snap[0]), view.ch(snap[0]), alpha * (snapOk ? 0.9f : 0.5f), null);
            p.clipOff();
        } else {
            float cell = view != null && !inLeft(p.mouseX(), p.mouseY()) ? view.typicalCell() : stockCell;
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

    private Shown stockAt(float x, float y) {
        // Not the parts cut off above and below the list.
        if (y < stockTop || y > bottom) return null;
        for (Shown s : stockShown) {
            float sy = stockY(s.y);
            int col = (int) Math.floor((x - s.x) / stockCell);
            int row = (int) Math.floor((y - sy) / stockCell);
            // Only the shape's own cells, not the empty corners of its box.
            if (x >= s.x && y >= sy && has(s.m.type().cells(s.rot), col, row)) return s;
        }
        return null;
    }

    /** 0.25.0 (FZ-101, Scrap converters): the module in Your modules one right click away from being scrapped. */
    private Module scrapArmed;
    /** 1.4.0 (FZ-126): the lab whose used AI core is one click away from being thrown out. */
    private Module coreArmed;

    /** The second click of two on the same used AI core. */
    boolean confirms(Object action) {
        return coreArmed != null && ("mcore:" + coreArmed.id).equals(action);
    }

    boolean onPress(int button, float x, float y) {
        if (button == 1) {
            if (dragging) {
                turn();
                return true;
            }
            if (tab == Tab.STOCK && fromzero.research.Perks.on("scrapConvert")) {
                Shown s = stockAt(x, y);
                // 0.26.0 (FZ-104): rare modules can't be scrapped.
                if (s != null && !s.m.type().rare) {
                    if (scrapArmed != s.m) {
                        scrapArmed = s.m;
                        p.say("Right click it again to scrap " + s.m.type().name + " for "
                                + Extraction.list(Workshop.scrapValue(s.m)) + "."
                                + (inside(s.m).isEmpty() ? "" : " You'll get " + inside(s.m) + " back in your cargo."),
                                Misc.getHighlightColor());
                    } else {
                        Map<String, Float> value = Workshop.scrapValue(s.m);
                        String kept = inside(s.m);
                        Map<String, Float> stores = Workshop.scrap(s.m);
                        scrapArmed = null;
                        // 0.25.1 (FZ-103): it may be held with the left button; it is gone now.
                        if (pressed == s.m) pressed = null;
                        hover = null;
                        if (stores != null) {
                            String where = Workshop.whereTo(stores, Workshop.overflow(value, stores));
                            if (!kept.isEmpty()) where += (where.isEmpty() ? "" : ", and ") + kept + " in your cargo";
                            Global.getSoundPlayer().playUISound("ui_cargo_metals_drop", 1f, 1f);
                            p.say("You scrapped the " + s.m.type().name + " and got " + where + ".", Misc.getPositiveHighlightColor());
                        }
                    }
                    p.rebuild();
                    return true;
                }
            }
            Module m = view == null || !inBox(x, y) ? null : view.moduleAt(x, y);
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
        Module m = view == null || !inBox(x, y) ? null : view.moduleAt(x, y);
        Shown fromStock = null;
        if (m == null && tab == Tab.STOCK) {
            fromStock = stockAt(x, y);
            if (fromStock != null) m = fromStock.m;
        }
        if (m == null && view != null && inBox(x, y)) {
            // 0.18.1 (FZ-85): an empty spot on the frame area: drag the picture.
            panning = true;
            panFromX = panX;
            panFromY = panY;
            panMouseX = x;
            panMouseY = y;
            return true;
        }
        if (m == null) return false;
        pressed = m;
        dragging = false;
        pressX = x;
        pressY = y;
        dragRot = fromStock != null ? fromStock.rot : m.rot;
        return true;
    }

    void onMouse(float x, float y) {
        if (panning) {
            if (view != null) {
                panX = panFromX + (x - panMouseX);
                panY = panFromY + (y - panMouseY);
                view = makeView(view.frame);
            }
            return;
        }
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
            hover = view == null || !inBox(x, y) ? null : view.moduleAt(x, y);
            if (hover == null && tab == Tab.STOCK) {
                Shown s = stockAt(x, y);
                hover = s == null ? null : s.m;
            }
        }
    }

    void onRelease(int button, float x, float y) {
        if (button == 0 && panning) {
            panning = false;
            // The Fit button lights up once the picture was moved.
            p.rebuild();
            return;
        }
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
                    if (off > 0) p.say(off == 1 ? "1 module was moved to Your modules." : off + " modules were moved to Your modules.",
                            Misc.getHighlightColor());
                } else {
                    refused();
                }
            } else if (inLeft(x, y) && onFrame) {
                if (Workshop.toStock(m)) Global.getSoundPlayer().playUISound("ui_cargo_special_industrial_drop", 1f, 1f);
                else refused();
            } else {
                Global.getSoundPlayer().playUISound("ui_button_disabled_pressed", 1f, 1f);
            }
        } else if (Workshop.frameOf(m) != null) {
            Modules.Type t = m.type();
            if (t != null && !fromzero.research.Perks.autonomous(m) && fromzero.research.Perks.crewNeeded(Workshop.frameOf(m), m) > m.assigned
                    && Crew.spare() > 0) {
                Workshop.assign(m, 1);
                Global.getSoundPlayer().playUISound("ui_cargo_crew", 1f, 1f);
            } else {
                Global.getSoundPlayer().playUISound("ui_button_disabled_pressed", 1f, 1f);
            }
        } else if (ctrl() && view != null && State.get().stock().contains(m)) {
            // 0.27.0 (FZ-111): straight onto this frame, where it first fits.
            int[] at = Grid.firstFit(view.frame, m.type());
            if (at != null && Workshop.place(m, view.frame, at[0], at[1], at[2], at[3])) {
                Global.getSoundPlayer().playUISound("ui_cargo_special_industrial_drop", 1f, 1f);
            } else if (at != null) {
                refused();
            } else {
                Global.getSoundPlayer().playUISound("ui_button_disabled_pressed", 1f, 1f);
                p.say("There's no room for it on " + view.frame.name + ".", Misc.getNegativeHighlightColor());
            }
        }
        snap = null;
        p.rebuild();
    }

    /** 0.27.0 (FZ-110): the module stays where it was: crew live in the Quarters that would go. */
    private void refused() {
        Global.getSoundPlayer().playUISound("ui_button_disabled_pressed", 1f, 1f);
        if (Workshop.refused != null) p.say(Workshop.refused, Misc.getNegativeHighlightColor());
    }

    private void turn() {
        dragRot = (dragRot + 1) & 3;
        Global.getSoundPlayer().playUISound("ui_button_mouseover", 1f, 1f);
        onMouse(p.mouseX(), p.mouseY());
    }

    /** 1.0.2 (FZ-122): Escape lets go of the module in hand (it stays where it was) or of a click not yet confirmed. */
    boolean onEscape() {
        if (dragging) {
            pressed = null;
            dragging = false;
            snap = null;
            pushed.clear();
            return true;
        }
        return disarm();
    }

    /** Takes back a scrap or a used core that waits for its second click, with its message. False when there is none. */
    boolean disarm() {
        if (scrapArmed == null && coreArmed == null) return false;
        scrapArmed = null;
        coreArmed = null;
        p.say("", Misc.getTextColor());
        return true;
    }

    /**
     * R turns a module being dragged. 0.7.0 (the author: "when you are not holding a module ... and you press R, you go
     * into refit"): R is this page's key either way, so it never opens the Refit screen from here.
     */
    boolean onKey(int key) {
        if (key != Keyboard.KEY_R) return false;
        if (dragging) turn();
        return true;
    }

    boolean onScroll(int dir, float x, float y) {
        if (dragging) {
            turn();
            return true;
        }
        if (view != null && inBox(x, y)) {
            // 0.18.1 (FZ-85): zoom toward the cursor: the point under it stays put.
            float z = Math.max(1f, Math.min(ZOOM_MAX, zoom * (dir > 0 ? 1.25f : 0.8f)));
            if (z == zoom) return true;
            float u = (x - view.x) / view.k;
            float v = (y - view.y) / view.k;
            zoom = z;
            if (zoom <= 1.001f) {
                zoom = 1f;
                panX = 0f;
                panY = 0f;
            } else {
                GridView base = GridView.at(view.frame, boxX, boxY, boxW, boxH, zoom, 0f, 0f);
                if (base != null) {
                    panX = x - u * base.k - base.x;
                    panY = y - v * base.k - base.y;
                }
            }
            view = makeView(view.frame);
            p.rebuild();
            return true;
        }
        if (coresTop >= 0f && x >= coresX && y >= coresTop) {
            coresFirst = Math.max(0, coresFirst - dir);
            p.rebuild();
            return true;
        }
        if (!inLeft(x, y)) return false;
        if (tab == Tab.BUILD) {
            page = Math.max(0, page - dir);
        } else if (tab == Tab.QUEUE) {
            queueFirst = Math.max(0, queueFirst - dir);
        } else if (tab == Tab.STOCK) {
            float max = Math.max(0f, stockContent - (bottom - stockTop) + 8f);
            stockScroll = Math.max(0f, Math.min(max, stockScroll - dir * 40f));
        } else {
            return false;
        }
        p.rebuild();
        return true;
    }

    // ---- Tooltips ----

    private static boolean ctrl() {
        return Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL);
    }

    static boolean shift() {
        return Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
    }

    Object hoverKey(float x, float y) {
        if (dragging || hover == null) return null;
        return hover.id + ":" + hover.assigned + ":" + hover.rot + ":" + hover.x + ":" + hover.y + ":" + shift()
                + ":" + hover.alt;
    }

    /**
     * What the module does and how to handle it. 0.7.0 (the author: "press and hold shift to see synergies"): its
     * synergies only while Shift is held, those it has in green (red when they hurt), the others in gray.
     */
    String[] hoverTip(Object key) {
        Module m = hover;
        if (m == null || m.type() == null) return null;
        Modules.Type t = m.type();
        Frame f = Workshop.frameOf(m);
        List<Frame> all = Frames.owned();
        List<String> out = new ArrayList<>();
        out.add(t.name);
        if (t.rare) out.add(Canvas.yellow("Unique") + ": this module is one of a kind. You can't build or scrap it.");
        if (t.like != null) out.add(likeLine(t));
        // 0.8.0 (the author: "Instead of saying weight 7, you can use the icon in the tooltips"): icons in front.
        boolean produce = Modules.PRODUCE.equals(Modules.get().family(t.family) == null ? null
                : Modules.get().family(t.family).effect);
        if (f == null) {
            out.add(Canvas.iconLine(effectIcon(t, m.alt), Canvas.green(effectLine(t, m.alt, t.amount))));
            for (String[] line : produceLines(t, m.alt, 1f)) out.add(Canvas.iconLine(line[0], line[1]));
            out.add(Canvas.iconLine(FrameCard.WEIGHT_ICON, Canvas.red(FrameCard.num(m.weight()))));
            if (t.crew > 0) out.add(Canvas.iconLine(FrameCard.EMBARKED_ICON, crewLine(t)));
            // 0.25.1 (FZ-103): a module in Your modules keeps its AI core.
            if (m.core != null) out.add("AI core: " + fromzero.flotilla.Cores.name(m.core) + "." + burnText(null, m));
            if (m.item != null) out.add("Colony item: " + fromzero.flotilla.ColonyItems.name(m.item) + ".");
            // 0.25.0 (FZ-101, Scrap converters).
            if (fromzero.research.Perks.on("scrapConvert") && !t.rare && State.get().stock().contains(m)) {
                out.add("Right click twice to scrap it for " + Extraction.list(Workshop.scrapValue(m)) + ".");
            }
        } else {
            // 0.12.0: a production module's goods with its crew, bonuses, AI core and the fleet's stability.
            float e = Flotilla.effect(f, m, all);
            // 0.27.2 (FZ-110): and how much of its production the fleet can run.
            float running = produce ? fromzero.flotilla.Stores.running(fromzero.flotilla.Stores.productionCells(all)) : 1f;
            float work = produce ? fromzero.flotilla.Stores.work() * running : 1f;
            boolean lab = Modules.get().family(t.family) != null
                    && Modules.RESEARCH.equals(Modules.get().family(t.family).effect);
            float shown = produce ? e * Flotilla.coreMakes(f, m) * work : e;
            // 1.4.0 (FZ-126): a lab's own research a day, and what its AI core adds.
            float labOwn = lab ? fromzero.research.Research.labPerDay(f, m, all, fromzero.flotilla.Stores.work()) : 0f;
            float labCore = lab ? Flotilla.coreResearch(f, m, labOwn) : 0f;
            out.add(Canvas.iconLine(effectIcon(t, m.alt), Canvas.green(lab ? "+" + FrameCard.one(labOwn + labCore) + " research a day"
                    : effectLine(t, m.alt, shown))));
            if (produce) {
                float useK = (t.amount > 0f ? e / t.amount : 1f) * Flotilla.coreUses(f, m) * work;
                for (String[] line : produceLines(t, m.alt, useK)) out.add(Canvas.iconLine(line[0], line[1]));
            } else {
                for (String[] line : extraLines(t, m.assigned)) out.add(Canvas.iconLine(line[0], line[1]));
            }
            // 0.26.0 (FZ-104): what the rare modules touching it do. 1.14.0 (FZ-150): Marta Keel and Corin Vash.
            boolean light = fromzero.flotilla.Rares.touches(f, m, fromzero.flotilla.Rares.WEIGHTLESS);
            float heavy = Flotilla.weight(f, m);
            String weight = heavy < m.weight() - 0.5f ? Canvas.green(FrameCard.num(heavy)) + " instead of " + FrameCard.num(m.weight())
                    : Canvas.red(FrameCard.num(heavy));
            out.add(Canvas.iconLine(FrameCard.WEIGHT_ICON, light ? Canvas.green("0") + " (Gravity Ring)"
                    : weight));
            if (fromzero.flotilla.Rares.mirrored(f, m)) out.add(Canvas.green("Works twice as well") + " (Fractal Mirror).");
            // 1.16.0 (FZ-156): the one module Caspian Rhode makes better.
            if (fromzero.captains.Captains.biggest(f) == m) {
                out.add(Canvas.green("Works " + Math.round(fromzero.captains.Captains.biggestBonus() * 100f) + "% better") + " ("
                        + fromzero.captains.Captains.of(f).name() + ").");
            }
            if (running < 1f) {
                out.add(Canvas.red("Works at " + Math.round(running * 100f) + "%") + " because your fleet has more production"
                        + " modules than it can run.");
            }
            // 0.27.2 (FZ-110): the one module of the fleet Fractal works doubles.
            if (fromzero.research.Perks.fractal(all) == m) out.add(Canvas.green("Works twice as fast") + " (Fractal works).");
            // 0.25.0 (FZ-101): Autonomous decks, Drone-assisted crews.
            if (fromzero.flotilla.Rares.touches(f, m, fromzero.flotilla.Rares.CREWLESS) && t.crew > 0) {
                out.add(Canvas.iconLine(FrameCard.EMBARKED_ICON, Canvas.green("Doesn't need crew") + " (Swarm Nest)"));
            } else if (fromzero.captains.Captains.runs(f, m)) {
                out.add(Canvas.iconLine(FrameCard.EMBARKED_ICON, Canvas.green("Doesn't need crew") + " ("
                        + fromzero.captains.Captains.of(f).name() + ")"));
            } else if (t.crew > 0 && fromzero.research.Perks.autonomous(m)) {
                out.add(Canvas.iconLine(FrameCard.EMBARKED_ICON, Canvas.green("Works without crew") + " (Autonomous decks)"));
            } else if (t.crew > 0 && fromzero.research.Perks.crewNeeded(t) <= 0) {
                out.add(Canvas.iconLine(FrameCard.EMBARKED_ICON, Canvas.green("Doesn't need crew")));
            } else if (t.crew > 0) {
                out.add(Canvas.iconLine(FrameCard.EMBARKED_ICON, "Crew " + m.assigned + " / "
                        + fromzero.research.Perks.crewNeeded(f, m)));
            }
            if (t.isFabricator()) out.addAll(fabricatorLines(f, m));
            if (Modules.get().takesCore(t)) {
                // 0.24.0 (FZ-100, Tesseract logic): the core may work as the next one up.
                // 0.26.0 (FZ-104): or it is the one in a Nexus Relay touching the module.
                String core = fromzero.flotilla.Rares.core(f, m);
                String works = core == null || Modules.get().effectiveCore(core) == null ? core
                        : Modules.get().effectiveCore(core).id;
                boolean venn = fromzero.flotilla.Rares.captainCore(f, m) != null;
                out.add(core == null ? "There's no AI core in it." : "AI core: " + fromzero.flotilla.Cores.name(core)
                        + (venn ? " (" + fromzero.captains.Captains.of(f).name() + ")" : core.equals(m.core) ? "" : " of the Nexus Relay")
                        + (core.equals(works) ? "" : " (works as " + fromzero.flotilla.Cores.name(works) + ")") + ", "
                        + Canvas.green(lab ? "+" + FrameCard.short1(labCore) + " research a day"
                                : fromzero.flotilla.Cores.effectText(t, works)) + "."
                        + burnText(f, lab ? fromzero.flotilla.Rares.coreHolder(f, m) : m));
            }
            // 0.27.0 (FZ-110): the colony item on this frame that works for it.
            Modules.ColonyItem item = fromzero.flotilla.ColonyItems.working(f, m);
            if (item != null) {
                out.add(fromzero.flotilla.ColonyItems.name(item.id) + ": "
                        + Canvas.green(fromzero.flotilla.ColonyItems.effectText(item, t)) + ".");
            }
            // 0.24.0 (FZ-100, Grown modules).
            float grown = fromzero.research.Perks.grown(m);
            if (grown > 0f) {
                out.add("Grown on this frame: " + Canvas.green("+" + Math.round(grown * 100f) + "%") + " (" + m.months
                        + (m.months == 1 ? " month" : " months") + ").");
            }
        }
        // 0.28.0 (FZ-116): bonuses that add up to more than counts in full.
        if (f != null) {
            float sum = Flotilla.bonuses(f, m, all);
            float full = Modules.get().bonusFull;
            if (sum > full) {
                out.add("All bonuses: " + Canvas.green("+" + Math.round((Flotilla.lift(sum) - 1f) * 100f) + "%") + " (+"
                        + Math.round(sum * 100f) + "% added up, but everything above +" + Math.round(full * 100f) + "% counts for less)");
            }
        }
        if (shift()) {
            List<Modules.Synergy> on = f == null ? new ArrayList<>() : Flotilla.synergies(f, m, all);
            List<Modules.Synergy> syn = synergiesOf(t);
            if (syn.isEmpty()) out.add("This module has no synergies.");
            for (Modules.Synergy y : syn) {
                boolean lit = on.contains(y);
                out.add(lit ? synergyLine(y, true, gives(Flotilla.plus(y, f, m), Flotilla.share(y, f, m))) : synergyLine(y, false));
            }
            Flotilla.Spec s = f == null ? null : Flotilla.specialization(f, m);
            if (s != null && Flotilla.specBonus(f, m) != 0f) {
                out.add(Canvas.green(FrameCard.specName(s) + ": " + FrameCard.specBonusText(s.spec, s.level)));
            }
        } else if (!synergiesOf(t).isEmpty() || (f != null && Flotilla.specBonus(f, m) != 0f)) {
            out.add(Canvas.yellow("Hold Shift") + " to see its synergies.");
        }
        // 0.8.0 (the author: "get rid of the tutorializing text ... People know how to do it"): no drag hints.
        if (f != null && fromzero.research.Perks.crewNeeded(t) > 0 && !fromzero.research.Perks.autonomous(m)) {
            out.add("Left click to add a crew, right click to take one out.");
        } else if (f != null && m.assigned > 0) {
            out.add("Right click to take a crew out.");
        } else if (f == null && view != null) {
            out.add("Ctrl + click to put it on this frame.");
        }
        return out.toArray(new String[0]);
    }

    /** What a fabricator's crew does now: its speed and its build. */
    private static List<String> fabricatorLines(Frame f, Module fab) {
        List<String> out = new ArrayList<>();
        float rate = Flotilla.workRate(f, fab);
        // 0.25.0 (FZ-101): Drone-assisted crews and Autonomous decks change the crew per crew-day, so no "each crew
        // does one"; Twin assembly lists both builds.
        out.add("Does " + Canvas.green(FrameCard.one(rate)) + " crew-days of work a day"
                + (Flotilla.specBonus(f, fab) > 0 ? " (Factory bonus included)." : "."));
        // 1.14.0 (FZ-150): Scrapjaw Nyx's sizes, and Tobiah Rusk's Module Fabs that build the same again.
        int bigger = fromzero.captains.Captains.biggerBuilds(f);
        if (bigger > 0) out.add(Canvas.green(Modules.get().buildsLine(fab.type(), bigger)) + " (" + fromzero.captains.Captains.of(f).name() + ").");
        Modules.Type row = fab.rowType == null ? null : Modules.get().type(fab.rowType);
        float again = row == null ? 1f : fromzero.captains.Captains.rowSpeed(fab, row);
        if (again > 1f) {
            out.add("The next " + row.name + " takes " + Canvas.green(Math.round((1f - 1f / again) * 100f) + "% less time")
                    + ", because this Module Fab just built " + (fab.row == 1 ? "one." : fab.row + " of them."));
        }
        boolean any = false;
        for (Build work : State.get().builds()) {
            if (!fab.id.equals(work.fab) || work.type() == null) continue;
            any = true;
            int pct = Math.round(100f * Math.min(1f, work.done / work.type().work()));
            float days = Flotilla.daysLeft(work, rate * Workshop.share(work));
            out.add("Building " + work.type().name + ": " + pct + "%"
                    + (Float.isInfinite(days) ? ", but it has no crew." : ", " + (int) Math.ceil(days) + " days left."));
        }
        if (!any) out.add("It has nothing to build.");
        return out;
    }

    // ---- Actions ----

    /** Handles this page's actions. False when the action is not one of them. */
    boolean act(String a) {
        if ("mframe_prev".equals(a) || "mframe_next".equals(a)) {
            // 0.15.0 (FZ-71): the frame before or after this one, going round.
            List<Frame> all = Frames.owned();
            Frame f = p.selectedFrameOrNull();
            if (f == null || all.size() < 2) return true;
            int i = all.indexOf(f) + ("mframe_next".equals(a) ? 1 : -1);
            p.selectFrame(all.get((i + all.size()) % all.size()).id);
            return true;
        }
        // 0.18.3 (FZ-85, the author: "when switching your module tabs scroll up to the max"): every switch starts the
        // list at the top.
        if (a.startsWith("mtab_") || a.startsWith("mcat:")) stockScroll = 0f;
        if ("mtab_stock".equals(a)) {
            tab = Tab.STOCK;
        } else if ("mtab_build".equals(a)) {
            tab = Tab.BUILD;
        } else if ("mtab_queue".equals(a)) {
            tab = Tab.QUEUE;
        } else if ("mplace".equals(a)) {
            placement = !placement;
        } else if ("mfit".equals(a)) {
            zoom = 1f;
            panX = 0f;
            panY = 0f;
        } else if (a.startsWith("mcat:")) {
            String id = a.substring(5);
            category = id.isEmpty() ? null : id;
            page = 0;
        } else if (a.startsWith("msize:")) {
            int picked = Integer.parseInt(a.substring(6));
            size = size == picked ? -1 : picked;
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
                queue(t, 1);
            }
        } else if (a.startsWith("mod_buildmany:")) {
            Modules.Type t = Modules.get().type(a.substring(14));
            if (t != null) queue(t, MANY);
        } else if (a.startsWith("mod_up:")) {
            String id = a.substring(7);
            for (Build b : State.get().builds()) {
                if (b.id.equals(id)) {
                    Workshop.moveUp(b, !shift());
                    break;
                }
            }
        } else if (a.startsWith("mod_cancel:")) {
            String id = a.substring(11);
            for (Build b : State.get().builds()) {
                if (b.id.equals(id)) {
                    if (Workshop.cancel(b)) p.say("Cancelled. You got back everything you paid." + GamePlayer.backAt(Workshop.backAt), Misc.getPositiveHighlightColor());
                    break;
                }
            }
        } else if (a.startsWith("mcore:")) {
            Module m = Workshop.find(a.substring(6));
            if (m != null && fromzero.flotilla.Cores.used(m)) {
                // 1.4.0 (FZ-126): it can't go back to the cargo, so the first click only asks.
                String core = fromzero.flotilla.Cores.name(m.core);
                if (coreArmed != m) {
                    coreArmed = m;
                    p.say("Click it again to throw out the used " + core + ". You won't get it back.", Misc.getHighlightColor());
                } else {
                    coreArmed = null;
                    fromzero.flotilla.Cores.set(m, null);
                    p.say("You threw out the used " + core + ".", Misc.getHighlightColor());
                }
            } else if (m != null) {
                String to = GamePlayer.goesTo(m.coreFrom);
                String now = fromzero.flotilla.Cores.cycle(m);
                p.say(now == null ? "AI core removed. It's back in " + to + "."
                        : fromzero.flotilla.Cores.name(now) + " installed.", Misc.getPositiveHighlightColor());
            }
        } else if (a.startsWith("mswitch:")) {
            Module m = Workshop.find(a.substring(8));
            if (m != null && m.type().switches()) {
                m.alt = !m.alt;
                p.say("Your " + m.type().name + " makes " + goodsNames(m.makes()) + " now.", Misc.getPositiveHighlightColor());
            }
        } else if (a.startsWith("mitem:")) {
            Module m = Workshop.find(a.substring(6));
            if (m != null) {
                String to = GamePlayer.goesTo(m.itemFrom);
                String now = fromzero.flotilla.ColonyItems.cycle(m);
                p.say(now == null ? "Colony item removed. It's back in " + to + "."
                        : fromzero.flotilla.ColonyItems.name(now) + " installed.", Misc.getPositiveHighlightColor());
            }
        } else if ("crew_fill".equals(a)) {
            int n = Workshop.fillAll();
            p.say(n + " crew started working in your modules.", Misc.getPositiveHighlightColor());
        } else {
            return false;
        }
        return true;
    }

    /** Queues {@code n} of a module and says so on its card. */
    private void queue(Modules.Type t, int n) {
        int done = 0;
        for (int i = 0; i < n; i++) if (Workshop.build(t) != null) done++;
        queuedNoteId = t.id;
        queuedNote = done == 0 ? "It couldn't be started." : "Added to the queue: " + (done > 1 ? done + " " : "") + t.name + ".";
        queuedNoteColor = done == 0 ? Misc.getNegativeHighlightColor() : Misc.getPositiveHighlightColor();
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

    /** 0.17.0: "20 to 140": the smallest and the biggest amount, times {@code k}. */
    static String range(java.util.Map<String, Float> amounts, float k, float most) {
        float lo = Float.MAX_VALUE;
        float hi = 0f;
        for (float v : amounts.values()) {
            lo = Math.min(lo, Math.min(most, v * k));
            hi = Math.max(hi, Math.min(most, v * k));
        }
        if (hi <= 0f) return "0";
        return lo >= hi ? num(hi) : num(lo) + " to " + num(hi);
    }

    /** "+110 cargo", "+60 fuel", "+50 crew space", "Room for 2 embarked crew" or "Builds small modules". */
    static String effectLine(Modules.Type t, float amount) {
        return effectLine(t, false, amount);
    }

    /** 1.9.0 (FZ-138): {@code alt}: with the module switched over to its second goods. */
    static String effectLine(Modules.Type t, boolean alt, float amount) {
        Modules.Family fam = Modules.get().family(t.family);
        String e = fam == null ? "" : fam.effect;
        // 0.26.0 (FZ-104, FZ-108).
        if (Modules.RULE.equals(e)) return t.ruleText;
        if (Modules.COLONIAL.equals(e)) {
            return "Counts as " + FrameCard.short1(amount) + " Research Facilit" + (amount == 1f ? "y" : "ies");
        }
        if (Modules.CARGO.equals(e)) return "+" + num(amount) + " cargo";
        if (Modules.FUEL.equals(e)) return "+" + num(amount) + " fuel";
        if (Modules.CREW.equals(e)) return "+" + num(amount) + " crew space";
        if (Modules.SENSOR.equals(e)) return "+" + num(amount) + " sensor range";
        if (Modules.FABRICATE.equals(e)) return Modules.get().buildsLine(t);
        // 0.10.0: a lab's points, with research's own bonus.
        if (Modules.RESEARCH.equals(e)) return "+" + FrameCard.one(fromzero.research.Research.pointsPerDay(amount)) + " research a day";
        // 0.11.0 (FZ-25).
        if (Modules.STORES.equals(e)) return "+" + num(amount) + " room in your stores";
        // 0.15.0 (FZ-71, the author: "*automatically* should be added").
        if (Modules.TRADE.equals(e)) return "Sells up to " + num(amount) + " goods a month automatically";
        if (Modules.PRODUCE.equals(e)) return "Makes " + goodsList(t.makes(alt), t.amount > 0f ? amount / t.amount : 1f) + " a month";
        // 0.17.0 (FZ-32, FZ-75): mining and suction work on their own near the fleet.
        if (Modules.MINE.equals(e)) return "Mines surveyed planets and asteroids nearby";
        if (Modules.SIPHON.equals(e)) {
            return t.clouds ? "Collects volatiles from surveyed gas giants, nebulae and hyperspace clouds automatically"
                    : "Collects volatiles from nearby surveyed gas giants and nebulae automatically";
        }
        // 0.18.0 (FZ-82): what a Nanoforge builds on the Production page.
        if (Modules.NANOFORGE.equals(e)) return nanoforgeLine(t);
        // 0.20.0 (FZ-84, FZ-34).
        if (Modules.STABILITY.equals(e)) return "+" + FrameCard.short1(amount) + " stability";
        if (Modules.MAINTENANCE.equals(e)) return "-" + FrameCard.short1(amount) + "% monthly supplies for the whole fleet";
        if (Modules.RECYCLE.equals(e)) return "-" + FrameCard.short1(amount) + "% fuel use for the whole fleet";
        if (Modules.MIXTURE.equals(e)) return "+" + FrameCard.short1(amount) + "% thrust from your frames' engines";
        if (Modules.SALVAGE.equals(e)) return "+" + FrameCard.short1(amount) + "% salvage";
        return "Room for " + num((float) Math.floor(amount)) + " embarked crew";
    }

    /** 0.18.0 (FZ-82): "Builds weapons, fighter wings and frigates" and up by size. */
    static String nanoforgeLine(Modules.Type t) {
        int r = t.forgeRank();
        if (r <= 0) return "Builds weapons, fighter wings and frigates";
        if (r == 1) return "Builds weapons, wings, frigates, destroyers and cruisers";
        return "Builds every ship, weapon and fighter wing";
    }

    /** 0.12.0 (FZ-29): "12 food" or "16 metals and 2 fuel", each amount times {@code k}. */
    static String goodsList(java.util.Map<String, Float> goods, float k) {
        List<String> parts = new ArrayList<>();
        for (java.util.Map.Entry<String, Float> e : goods.entrySet()) {
            parts.add(FrameCard.short1(e.getValue() * k) + " " + fromzero.flotilla.Stores.name(e.getKey()));
        }
        return String.join(" and ", parts);
    }

    /** 1.9.0 (FZ-138): "metals": the goods' names without amounts. */
    private static String goodsNames(java.util.Map<String, Float> goods) {
        List<String> names = new ArrayList<>();
        for (String id : goods.keySet()) names.add(fromzero.flotilla.Stores.name(id));
        return String.join(" and ", names);
    }

    private static String first(java.util.Map<String, Float> goods) {
        return goods.keySet().iterator().next();
    }

    /**
     * 0.12.0: a production module's lines after what it makes: what it uses up and what it needs in stock. 1.9.0 (FZ-138):
     * for a module you don't have yet, also what it makes when switched over.
     */
    static List<String[]> produceLines(Modules.Type t, float useK) {
        List<String[]> out = produceLines(t, false, useK);
        if (t.switches()) {
            // Right after what it uses.
            out.add(1, new String[] {FrameCard.commodityIcon(first(t.altMakes)), "Or makes "
                    + Canvas.green(goodsList(t.altMakes, useK)) + " from " + Canvas.red(goodsList(t.altUses, useK))});
        }
        return out;
    }

    static List<String[]> produceLines(Modules.Type t, boolean alt, float useK) {
        List<String[]> out = new ArrayList<>();
        // 0.17.0 (FZ-32, FZ-75): what one visit gives at full strength, and how long a place then rests.
        Modules.Family fam = Modules.get().family(t.family);
        String effect = fam == null ? "" : fam.effect;
        Modules.Extract ex = Modules.get().extract;
        if (Modules.MINE.equals(effect)) {
            out.add(new String[] {FrameCard.commodityIcon("ore"), range(ex.ore, t.yield, most(ex, "ore")) + " ore, "
                    + range(ex.rareOre, t.yield, most(ex, "rare_ore"))
                    + " transplutonic ore per planet"});
            out.add(new String[] {null, "You get at most " + num(most(ex, "ore")) + " ore and "
                    + num(most(ex, "rare_ore")) + " transplutonic ore from each place every "
                    + num(Extraction.mineRest(Math.min(ex.planetDays, ex.beltDays))) + " days"});
        } else if (Modules.SIPHON.equals(effect)) {
            out.add(new String[] {FrameCard.commodityIcon("volatiles"), range(ex.volatiles, t.yield, most(ex, "volatiles")) + " volatiles per gas giant, "
                    + num(Math.min(ex.nebula * t.yield, most(ex, "volatiles"))) + " per nebula"
                    + (t.clouds ? ", " + num(Math.min(ex.clouds * t.yield, most(ex, "volatiles"))) + " from clouds" : "")});
            out.add(new String[] {null, "You get at most " + num(most(ex, "volatiles"))
                    + " volatiles from each place every " + num(ex.planetDays) + " days"
                    + (t.clouds && ex.cloudDays != ex.planetDays ? " (" + num(ex.cloudDays) + " for clouds)" : "")});
        }
        if (Modules.NANOFORGE.equals(effect)) {
            out.add(new String[] {FrameCard.commodityIcon("heavy_machinery"), "Does " + Misc.getDGSCredits(t.amount * 1000f)
                    + " worth of work a day with a full crew"});
            out.add(new String[] {null, t.costMult < 1f ? Canvas.green("Builds everything " + Math.round((1f - t.costMult) * 100f)
                    + "% cheaper") : "Order ships and weapons on the Production page"});
        }
        if (!t.uses.isEmpty()) {
            out.add(new String[] {FrameCard.commodityIcon(first(t.uses(alt))),
                    Canvas.red("Uses " + goodsList(t.uses(alt), useK) + " a month")});
        }
        if (!t.tools.isEmpty()) {
            out.add(new String[] {FrameCard.commodityIcon(t.tools.keySet().iterator().next()),
                    "Needs " + goodsList(t.tools, 1f) + " in your stores"});
        }
        out.addAll(extraLines(t, t.crew));
        return out;
    }

    private static float most(Modules.Extract ex, String good) {
        Float v = ex.most.get(good);
        return v == null ? 0f : v;
    }

    /** 0.26.0 (FZ-104): what a module does, for its cargo item's tooltip. */
    public static List<String> itemLines(Modules.Type t) {
        List<String> out = new ArrayList<>();
        out.add(effectLine(t, t.amount));
        if (t.nanoforge && t.costMult < 1f) out.add("Builds everything " + Math.round((1f - t.costMult) * 100f) + "% cheaper");
        if (t.ruleText != null && !t.ruleText.equals(out.get(0))) out.add(t.ruleText);
        if (t.like != null) out.add(likeLine(t));
        return out;
    }

    /**
     * 0.26.0 (FZ-104 Changes 2): what a rare module is better than: "Does the work of a Module Fab (L) with 6 cells
     * instead of 10 and 4 crew instead of 10".
     */
    static String likeLine(Modules.Type t) {
        Modules.Type o = Modules.get().type(t.like);
        int n = t.likeCount;
        // The crew they need now: research can take some off both.
        int mine = fromzero.research.Perks.crewNeeded(t), theirs = fromzero.research.Perks.crewNeeded(o) * n;
        String line = "Does the work of " + (n > 1 ? n + " " + o.name.replace(" (", "s (") : "a " + o.name) + " with " + t.shape.length
                + (t.shape.length == 1 ? " cell" : " cells") + " instead of " + o.shape.length * n;
        if (mine >= theirs) return line;
        return line + (t.crew == 0 ? " and without any crew" : " and " + mine + " crew instead of " + theirs);
    }

    /**
     * 0.26.0: lines a module on a frame shows too: a rare module's rule beside its plain effect (FZ-104), the miners' drugs
     * for {@code crew} units (FZ-107), a Colonial Research Lab Module's upkeep (FZ-108). 1.9.0: a line can have a third
     * part, a shorter one for the build card, and a fourth, what the card says on hover instead.
     */
    static List<String[]> extraLines(Modules.Type t, int crew) {
        List<String[]> out = new ArrayList<>();
        Modules mods = Modules.get();
        String effect = mods.family(t.family) == null ? "" : mods.family(t.family).effect;
        if (t.ruleText != null && !Modules.RULE.equals(effect)) {
            out.add(new String[] {null, Canvas.green(t.ruleText)});
        }
        if (Modules.MINE.equals(effect) && !mods.minerGoods.isEmpty() && crew > 0) {
            out.add(new String[] {FrameCard.commodityIcon(mods.minerGoods.keySet().iterator().next()),
                    Canvas.red("Its crew use " + goodsList(mods.minerGoods, crew) + " a month") + " and mine "
                            + Math.round(mods.minerShort * 100f) + "% less without them",
                    Canvas.red("Uses " + goodsList(mods.minerGoods, crew) + " a month"),
                    "Its crew mine " + Math.round(mods.minerShort * 100f) + "% less without them."});
        }
        if (Modules.COLONIAL.equals(effect)) {
            out.add(new String[] {null, Canvas.red("Costs " + num(fromzero.flotilla.ColonialLabs.UPKEEP) + " credits a month")});
            out.add(new String[] {null, "If none of your colonies has a Research Facility, it uses Research Databanks from your cargo"});
        }
        return out;
    }

    static String effectIcon(Modules.Type t) {
        return effectIcon(t, false);
    }

    static String effectIcon(Modules.Type t, boolean alt) {
        Modules.Family fam = Modules.get().family(t.family);
        String e = fam == null ? "" : fam.effect;
        // 0.26.0 (FZ-104, FZ-108): the rare modules by what their rule changes.
        if (fromzero.flotilla.Rares.WEIGHTLESS.equals(t.rule)) return FrameCard.WEIGHT_ICON;
        if (fromzero.flotilla.Rares.SHARE_CORE.equals(t.rule)) return FrameCard.commodityIcon("gamma_core");
        if (fromzero.flotilla.Rares.CREWLESS.equals(t.rule)) return FrameCard.EMBARKED_ICON;
        if (fromzero.flotilla.Rares.UNSEEN.equals(t.rule)) return FrameCard.PROFILE_ICON;
        if (Modules.RULE.equals(e)) return null;
        if (Modules.COLONIAL.equals(e)) return FrameCard.commodityIcon("gamma_core");
        if (Modules.CARGO.equals(e)) return FrameCard.CARGO_ICON;
        if (Modules.FUEL.equals(e)) return FrameCard.FUEL_ICON;
        if (Modules.CREW.equals(e)) return FrameCard.CREW_ICON;
        if (Modules.SENSOR.equals(e)) return FrameCard.SENSOR_ICON;
        if (Modules.FABRICATE.equals(e)) return FrameCard.commodityIcon("heavy_machinery");
        if (Modules.RESEARCH.equals(e)) return FrameCard.commodityIcon("gamma_core");
        if (Modules.STORES.equals(e)) return FrameCard.commodityIcon("food");
        if (Modules.TRADE.equals(e)) return FrameCard.commodityIcon("luxury_goods");
        if (Modules.PRODUCE.equals(e) && !t.makes.isEmpty()) return FrameCard.commodityIcon(first(t.makes(alt)));
        if (Modules.MINE.equals(e)) return FrameCard.commodityIcon("ore");
        if (Modules.SIPHON.equals(e)) return FrameCard.commodityIcon("volatiles");
        if (Modules.NANOFORGE.equals(e)) return FrameCard.commodityIcon("heavy_machinery");
        if (Modules.STABILITY.equals(e)) return FrameCard.STABILITY_ICON;
        if (Modules.MAINTENANCE.equals(e)) return FrameCard.SUPPLIES_ICON;
        if (Modules.RECYCLE.equals(e)) return FrameCard.FUEL_ICON;
        if (Modules.MIXTURE.equals(e)) return FrameCard.THRUST_ICON;
        if (Modules.SALVAGE.equals(e)) return FrameCard.commodityIcon("metals");
        return FrameCard.EMBARKED_ICON;
    }
}
