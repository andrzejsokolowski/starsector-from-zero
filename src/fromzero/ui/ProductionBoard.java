package fromzero.ui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.util.Misc;

import fromzero.flotilla.Module;
import fromzero.production.Item;
import fromzero.production.ProdJob;
import fromzero.production.Production;

/**
 * 0.18.0 (FZ-82, the author: "make a production screen that resembles Kaysaar's Production overhaul screen ... sorting,
 * filtering, tables, scrolling, design/size filtering, totals, and timers for production"): the Production page. Left:
 * search and filters (kind, size, design, only what your Nanoforges build). Middle: every ship hull, weapon and fighter
 * wing you know, as a table sorted by any column, scrolled by the wheel or its scroll bar. Right: the chosen item with a
 * count and Add to queue, then the queue with a timer on every line and the totals. Our own layout and code.
 */
final class ProductionBoard {

    static final String SEARCH = "production_search";

    private static final float M = 20f;
    private static final float LEFT_W = 210f;
    private static final float RIGHT_W = 290f;
    private static final float ROW_H = 30f;
    private static final float HEAD_H = 26f;
    private static final float BAR_W = 9f;
    private static final float QUEUE_ROW = 46f;

    /** Table columns: Name, Size, Type, Design, Cost, Days. Widths of all but the name. */
    private static final String[] COLS = {"Name", "Size", "Type", "Design", "Cost", "Days"};
    private static final float[] COL_W = {0f, 76f, 84f, 118f, 86f, 54f};

    private final FromZeroPage.Panel p;
    /** 1.13.3: what the Nanoforges can do, once for each time the page is built. */
    private Production.Offer offer;

    // Kept between visits.
    private static String search = "";
    /** null for every kind, else ProdJob.SHIP, WEAPON or WING. */
    private static String kind;
    /** -1 for every size, else an Item.sizeOrder. */
    private static int size = -1;
    /** null for every design. */
    private static String design;
    private static boolean buildable;
    private static int sortCol = 1;
    private static boolean sortUp = true;
    private static String chosen;
    private static int qty = 1;
    private static int firstRow;
    private static int designFirst;
    private static int queueFirst;

    // Where things are, for the wheel and the scroll bar (set by build).
    private float tableX, tableY, tableW, tableH;
    private float designX, designY, designW, designH;
    private float queueX, queueY, queueW, queueH;
    private int rowsTotal;
    private int rowsShown;
    private boolean scrolls;
    private float barX, barTop, barH, thumbTop, thumbLen;
    private float dragAt = Float.NaN;

    ProductionBoard(FromZeroPage.Panel p) {
        this.p = p;
    }

    void build(float top) {
        float width = p.width();
        float height = p.height() - 60f;
        List<Item> all = Production.items();
        List<Module> forges = Production.forges();
        offer = new Production.Offer();
        if (p.typingLine(SEARCH)) search = p.typedNow();

        buildFilters(all, top, height);
        List<Item> shown = filtered(all);
        Item pick = null;
        for (Item it : all) if (it.key().equals(chosen)) pick = it;
        if (pick == null && !shown.isEmpty()) {
            pick = shown.get(0);
            chosen = pick.key();
        }

        // ---- Middle: the table ----
        float rx = width - M - RIGHT_W;
        float tx = M + LEFT_W + 14f;
        float tw = rx - 14f - tx - BAR_W - 4f;
        float ty = top + 4f;
        p.section(forges.isEmpty() ? "Blueprints (place a Nanoforge module on a frame to build them)"
                : "Blueprints: " + shown.size() + " of " + all.size(), tx, ty, tw + BAR_W + 4f);
        ty += Canvas.SECTION_H;
        p.panelBox(tx, ty, tw + BAR_W + 4f, height - ty);
        buildTable(shown, tx + 4f, ty + 4f, tw - 4f, height - ty - 8f);

        // ---- Right: the order card, then the queue ----
        float cy = top + 4f;
        p.section(pick == null ? "Order" : pick.name, rx, cy, RIGHT_W);
        cy += Canvas.SECTION_H;
        float cardH = 268f;
        p.panelBox(rx, cy, RIGHT_W, cardH);
        buildOrder(pick, rx + 8f, cy + 8f, RIGHT_W - 16f, cardH - 16f);
        cy += cardH + 8f;
        p.section("Queue (" + Production.unitsLeft() + ")", rx, cy, RIGHT_W);
        cy += Canvas.SECTION_H;
        p.panelBox(rx, cy, RIGHT_W, height - cy);
        buildQueue(forges, rx + 8f, cy + 8f, RIGHT_W - 16f, height - cy - 16f);
    }

    // ---- Left: search and filters ----

    private void buildFilters(List<Item> all, float top, float height) {
        float x = M;
        float y = top + 4f;
        p.section("Find", x, y, LEFT_W);
        y += Canvas.SECTION_H;
        p.panelBox(x, y, LEFT_W, height - y);
        float ix = x + 8f;
        float iw = LEFT_W - 16f;
        y += 8f;
        boolean typing = p.typingLine(SEARCH);
        p.button("psearch", "", ix, y, iw - 30f, 26f, true);
        String text = search.isEmpty() && !typing ? "Search" : search + (typing ? "_" : "");
        p.text(text, search.isEmpty() && !typing ? Misc.getGrayColor() : Misc.getTextColor(), ix + 6f, y + 4f, iw - 42f);
        p.button("psearch_clear", "x", ix + iw - 26f, y, 26f, 26f, !search.isEmpty());
        y += 34f;

        p.text("Show", Canvas.GOLD, ix, y, iw);
        y += 20f;
        String[][] kinds = {{"", "All"}, {ProdJob.SHIP, "Ships"}, {ProdJob.WEAPON, "Weapons"}, {ProdJob.WING, "Wings"}};
        float hw = (iw - 4f) / 2f;
        for (int i = 0; i < kinds.length; i++) {
            String k = kinds[i][0];
            boolean on = k.isEmpty() ? kind == null : k.equals(kind);
            p.toggle("pkind:" + k, kinds[i][1], ix + (i % 2) * (hw + 4f), y + (i / 2) * 28f, hw, 24f, on);
        }
        y += 60f;

        String[] sizes = ProdJob.SHIP.equals(kind) ? new String[] {"Frigate", "Destroyer", "Cruiser", "Capital"}
                : ProdJob.WEAPON.equals(kind) ? new String[] {"Small", "Medium", "Large"} : null;
        p.text("Size", Canvas.GOLD, ix, y, iw);
        y += 20f;
        if (sizes == null) {
            p.text("Pick ships or weapons first.", Misc.getGrayColor(), ix, y, iw);
            y += 22f;
        } else {
            p.toggle("psize:-1", "Any", ix, y, hw, 24f, size < 0);
            for (int i = 0; i < sizes.length; i++) {
                int slot = i + 1;
                p.toggle("psize:" + i, sizes[i], ix + (slot % 2) * (hw + 4f), y + (slot / 2) * 28f, hw, 24f, size == i);
            }
            y += ((sizes.length + 2) / 2) * 28f;
        }
        y += 4f;
        p.toggle("pbuildable", "Only what I can build", ix, y, iw, 24f, buildable);
        p.tip(ix, y, iw, 24f, "Only shows what your Nanoforges can build. S builds weapons, wings and frigates, M also builds "
                + "destroyers and cruisers, and L and XL build everything.");
        y += 32f;

        // Designs among the items of the chosen kind, most first.
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Item it : all) {
            if (kind != null && !kind.equals(it.kind)) continue;
            counts.merge(it.design, 1, Integer::sum);
        }
        List<String> designs = new ArrayList<>(counts.keySet());
        designs.sort(Comparator.comparing((String d) -> -counts.get(d)).thenComparing(d -> d));
        if (design != null && !counts.containsKey(design)) design = null;
        p.text("Design", Canvas.GOLD, ix, y, iw);
        y += 20f;
        designX = ix;
        designY = y;
        designW = iw;
        designH = height - y - 8f;
        int fit = Math.max(1, (int) (designH / 26f));
        int total = designs.size() + 1;
        designFirst = Math.max(0, Math.min(designFirst, total - fit));
        for (int i = designFirst; i < total && i < designFirst + fit; i++) {
            float ry = y + (i - designFirst) * 26f;
            if (i == 0) {
                p.toggle("pdesign:", "Any", ix, ry, iw, 22f, design == null);
            } else {
                String d = designs.get(i - 1);
                p.toggle("pdesign:" + d, d + " (" + counts.get(d) + ")", ix, ry, iw, 22f, d.equals(design));
            }
        }
        if (total > fit) {
            p.tip(ix, y, iw, designH, "Scroll for more designs.");
        }
    }

    private List<Item> filtered(List<Item> all) {
        String s = search.trim().toLowerCase();
        List<Item> out = new ArrayList<>();
        for (Item it : all) {
            if (kind != null && !kind.equals(it.kind)) continue;
            if (kind != null && size >= 0 && it.sizeOrder != size && !ProdJob.WING.equals(kind)) continue;
            if (design != null && !design.equals(it.design)) continue;
            if (buildable && !offer.builds(it)) continue;
            if (!s.isEmpty() && !it.name.toLowerCase().contains(s) && !it.design.toLowerCase().contains(s)) continue;
            out.add(it);
        }
        Map<String, Float> price = new java.util.HashMap<>();
        Map<String, Float> days = new java.util.HashMap<>();
        for (Item it : out) {
            price.put(it.key(), offer.price(it));
            days.put(it.key(), offer.days(it));
        }
        Comparator<Item> c;
        switch (sortCol) {
            case 0: c = Comparator.comparing(it -> it.name.toLowerCase()); break;
            case 2: c = Comparator.comparing(it -> it.type); break;
            case 3: c = Comparator.comparing(it -> it.design); break;
            case 4: c = Comparator.comparing(it -> price.get(it.key())); break;
            case 5: c = Comparator.comparing(it -> days.get(it.key())); break;
            default: c = Comparator.comparing((Item it) -> kindOrder(it.kind)).thenComparingInt(it -> it.sizeOrder);
        }
        if (!sortUp) c = c.reversed();
        out.sort(c.thenComparing(it -> it.name.toLowerCase()));
        return out;
    }

    private static int kindOrder(String k) {
        return ProdJob.SHIP.equals(k) ? 0 : ProdJob.WEAPON.equals(k) ? 1 : 2;
    }

    // ---- Middle: the table ----

    private void buildTable(List<Item> items, float x, float y, float w, float h) {
        float nameW = w - (COL_W[1] + COL_W[2] + COL_W[3] + COL_W[4] + COL_W[5]);
        float[] cx = new float[COLS.length];
        float[] cw = new float[COLS.length];
        float at = x;
        for (int i = 0; i < COLS.length; i++) {
            cw[i] = i == 0 ? nameW : COL_W[i];
            cx[i] = at;
            at += cw[i];
        }
        for (int i = 0; i < COLS.length; i++) {
            String cap = COLS[i] + (sortCol == i ? (sortUp ? " ^" : " v") : "");
            p.toggle("psort:" + i, cap, cx[i], y, cw[i] - 2f, HEAD_H, sortCol == i);
        }
        float ry = y + HEAD_H + 4f;
        tableX = x;
        tableY = ry;
        tableW = w;
        tableH = y + h - ry;
        rowsTotal = items.size();
        rowsShown = Math.max(1, (int) (tableH / ROW_H));
        scrolls = rowsTotal > rowsShown;
        firstRow = scrolls ? Math.max(0, Math.min(firstRow, rowsTotal - rowsShown)) : 0;
        if (items.isEmpty()) {
            p.text(Production.items().isEmpty() ? "You don't know any blueprints yet." : "Nothing matches your search.",
                    Misc.getGrayColor(), x + 8f, ry + 6f, w - 16f);
        }
        for (int i = firstRow; i < items.size() && i < firstRow + rowsShown; i++) {
            Item it = items.get(i);
            float yy = ry + (i - firstRow) * ROW_H;
            boolean can = offer.builds(it);
            p.toggle("pitem:" + it.key(), "", x, yy, w, ROW_H - 2f, it.key().equals(chosen));
            icon(it.sprite, x + 3f, yy + 1f, ROW_H - 4f, ROW_H - 4f);
            Color c = can ? Misc.getTextColor() : Misc.getGrayColor();
            cell(it.name, c, cx[0] + ROW_H + 2f, yy, cw[0] - ROW_H - 6f, Alignment.LMID);
            cell(it.size, Misc.getGrayColor(), cx[1], yy, cw[1] - 4f, Alignment.LMID);
            cell(it.type, Misc.getGrayColor(), cx[2], yy, cw[2] - 4f, Alignment.LMID);
            cell(it.design, Misc.getGrayColor(), cx[3], yy, cw[3] - 4f, Alignment.LMID);
            cell(Misc.getDGSCredits(offer.price(it)), Misc.getHighlightColor(), cx[4], yy, cw[4] - 6f, Alignment.RMID);
            float d = offer.days(it);
            cell(days(d), can ? Misc.getTextColor() : Misc.getGrayColor(), cx[5], yy, cw[5] - 6f, Alignment.RMID);
            p.tip(x, yy, w, ROW_H - 2f, itemTip(it));
        }
        // The scroll bar, as on the Research page: drag the thumb or click the bar.
        barX = x + w + 6f;
        barTop = ry;
        barH = tableH;
        if (scrolls) {
            thumbLen = Math.max(24f, barH * rowsShown / rowsTotal);
            thumbTop = barTop + (barH - thumbLen) * firstRow / Math.max(1, rowsTotal - rowsShown);
            p.box(barX, barTop, BAR_W, barH, new Color(0, 0, 0, 200), Canvas.CARD_EDGE);
            p.box(barX + 1f, thumbTop, BAR_W - 2f, thumbLen, Misc.getDarkPlayerColor(), Misc.getBasePlayerColor());
        }
    }

    private void cell(String text, Color c, float x, float y, float w, Alignment a) {
        p.label(text, c, x, y, w, ROW_H - 2f, a, Fonts.DEFAULT_SMALL);
    }

    private String[] itemTip(Item it) {
        List<String> out = new ArrayList<>();
        out.add(Canvas.yellow(it.name));
        out.add(it.size + ", " + it.type + ", " + it.design + ".");
        // 0.22.0 (the author: "add a way to hover over an item in the production screen to view it's codex entry ...
        // Right now I can click on a ship and have no idea wtf im doing"): its main numbers here, the Codex from the card.
        out.addAll(stats(it));
        out.add("Base value " + Misc.getDGSCredits(it.value) + ".");
        out.add(needsLine(it));
        return out.toArray(new String[0]);
    }

    /** The item's main numbers: a hull's mounts, defense, OP, hull, armor, flux; a weapon's or a wing's own. */
    private static List<String> stats(Item it) {
        List<String> out = new ArrayList<>();
        try {
            if (ProdJob.SHIP.equals(it.kind)) {
                out.addAll(LeaderBoard.facts(Global.getSettings().getHullSpec(it.id)));
            } else if (ProdJob.WEAPON.equals(it.kind)) {
                com.fs.starfarer.api.loading.WeaponSpecAPI w = Global.getSettings().getWeaponSpec(it.id);
                com.fs.starfarer.api.combat.WeaponAPI.DerivedWeaponStatsAPI d = w.getDerivedStats();
                out.add("Range " + Canvas.yellow(Misc.getWithDGS(w.getMaxRange())) + ", ordnance points "
                        + Canvas.yellow(Misc.getWithDGS(w.getOrdnancePointCost(null))) + ".");
                out.add("Damage per second " + Canvas.yellow(Misc.getWithDGS(d.getDps())) + " (" + w.getDamageType().getDisplayName()
                        + "), flux per second " + Canvas.yellow(Misc.getWithDGS(d.getFluxPerSecond())) + ".");
            } else if (ProdJob.WING.equals(it.kind)) {
                com.fs.starfarer.api.loading.FighterWingSpecAPI w = Global.getSettings().getFighterWingSpec(it.id);
                out.add(w.getNumFighters() + " x " + w.getVariant().getHullSpec().getHullName() + ", ordnance points "
                        + Canvas.yellow(Misc.getWithDGS(w.getOpCost(null))) + ", range " + Canvas.yellow(Misc.getWithDGS(w.getRange()))
                        + ".");
            }
        } catch (RuntimeException e) {
            // A spec a mod removed: just the name.
        }
        return out;
    }

    /** 0.22.0: the item's Codex entry id, or null when the Codex has none (hidden from it). */
    private static String codexId(Item it) {
        try {
            String id;
            if (ProdJob.SHIP.equals(it.kind)) {
                com.fs.starfarer.api.combat.ShipHullSpecAPI h = Global.getSettings().getHullSpec(it.id);
                id = com.fs.starfarer.api.impl.codex.CodexDataV2.getShipEntryId(
                        h.getBaseHullId() != null ? h.getBaseHullId() : h.getHullId());
            } else if (ProdJob.WEAPON.equals(it.kind)) {
                id = com.fs.starfarer.api.impl.codex.CodexDataV2.getWeaponEntryId(it.id);
            } else {
                id = com.fs.starfarer.api.impl.codex.CodexDataV2.getFighterEntryId(it.id);
            }
            return com.fs.starfarer.api.impl.codex.CodexDataV2.getEntry(id) != null ? id : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private String needsLine(Item it) {
        String need = "Needs a Nanoforge (" + Production.smallestFor(it.cls) + ")" + (it.cls < 2 ? " or bigger." : " or (XL).");
        return offer.builds(it) ? Canvas.green(need) : Canvas.red(need);
    }

    // ---- Right: the order card ----

    private void buildOrder(Item it, float x, float y, float w, float h) {
        if (it == null) {
            p.text("Pick something from the list.", Misc.getGrayColor(), x, y, w);
            return;
        }
        float pic = 88f;
        p.box(x, y, pic, pic, new Color(0, 0, 0, 160), Canvas.CARD_EDGE);
        icon(it.sprite, x + 4f, y + 4f, pic - 8f, pic - 8f);
        float lx = x + pic + 10f;
        float lw = w - pic - 10f;
        p.text(it.size + " " + it.type.toLowerCase(), Misc.getTextColor(), lx, y, lw);
        p.text(it.design, Misc.getGrayColor(), lx, y + 20f, lw);
        p.marked(Canvas.yellow(Misc.getDGSCredits(offer.price(it))) + " each", Misc.getTextColor(), lx, y + 40f, lw);
        float d = offer.days(it);
        // 0.22.0 (the author: ""No nanoforge of yours builds it" Why the weird english? ... "You don't own a nanoforge
        // capable of building this"").
        com.fs.starfarer.api.ui.LabelAPI when = p.text(Float.isInfinite(d)
                ? "You don't own a nanoforge capable of building this." : "Your fastest Nanoforge builds one in " + days(d) + " days",
                Float.isInfinite(d) ? Misc.getNegativeHighlightColor() : Misc.getGrayColor(), lx, y + 60f, lw);
        // Long lines wrap: each is measured so the next sits under it (the Codex button covered "wings").
        y = Math.max(y + pic, y + 60f + when.autoSizeToWidth(lw).getHeight()) + 8f;
        com.fs.starfarer.api.ui.LabelAPI need = p.marked(needsLine(it), Misc.getTextColor(), x, y, w);
        y += Math.max(18f, need.autoSizeToWidth(w).getHeight()) + 2f;
        if (ProdJob.SHIP.equals(it.kind)) {
            com.fs.starfarer.api.ui.LabelAPI bare = p.text("You'll get the bare hull, without weapons or wings.",
                    Misc.getGrayColor(), x, y, w);
            y += Math.max(18f, bare.autoSizeToWidth(w).getHeight()) + 4f;
        }
        // 0.22.0: the game's own Codex entry for it.
        String codex = codexId(it);
        if (codex != null) {
            p.button("pcodex:" + codex, "View in the Codex", x, y, Math.min(200f, w), 26f, true);
            y += 30f;
        }
        y += 6f;
        p.text("Amount", Misc.getTextColor(), x, y + 4f, 80f);
        p.button("pqty:-1", "-", x + 84f, y, 30f, 26f, qty > 1);
        p.label(String.valueOf(qty), Misc.getHighlightColor(), x + 118f, y, 44f, 26f, Alignment.MID, Fonts.DEFAULT_SMALL);
        p.button("pqty:1", "+", x + 166f, y, 30f, 26f, qty < 99);
        p.button("pqty:5", "+5", x + 200f, y, 40f, 26f, qty < 99);
        y += 34f;
        float total = offer.price(it) * qty;
        p.button("padd", "Add " + qty + " to the queue", x, y, w, 30f, true);
        p.tip(x, y, w, 30f, "You pay for each one when a Nanoforge starts building it. That's " + Misc.getDGSCredits(total)
                + " for " + qty + " at today's best price.", "If you don't own a nanoforge capable of building it, it waits in the queue.");
    }

    // ---- Right: the queue ----

    private void buildQueue(List<Module> forges, float x, float y, float w, float h) {
        float bottom = y + h;
        // Your Nanoforges and their speed.
        if (forges.isEmpty()) {
            p.text("None of your frames has a Nanoforge.", Misc.getNegativeHighlightColor(), x, y, w);
        } else {
            Map<String, Integer> bySize = new LinkedHashMap<>();
            for (String letter : new String[] {"S", "M", "L", "XL"}) bySize.put(letter, 0);
            float rate = 0f;
            for (Module m : forges) {
                bySize.merge(Production.sizeLetter(m), 1, Integer::sum);
                rate += Production.rate(m);
            }
            List<String> parts = new ArrayList<>();
            for (Map.Entry<String, Integer> e : bySize.entrySet()) {
                if (e.getValue() > 0) parts.add(e.getValue() + " " + e.getKey());
            }
            p.marked("Nanoforges: " + String.join(", ", parts) + ", " + Canvas.green(Misc.getDGSCredits(rate)) + " of work a day",
                    Misc.getTextColor(), x, y, w);
            p.tip(x, y, w, 20f, "Each Nanoforge works on one line of the queue at a time. With less crew, it works slower.",
                    "S builds weapons, wings and frigates, M also builds destroyers and cruisers, and L and XL build"
                    + " everything. XL also builds it 25% cheaper.");
        }
        y += 24f;

        List<ProdJob> q = Production.queue();
        Map<String, Float> eta = Production.schedule();
        float totalsH = 44f;
        queueX = x;
        queueY = y;
        queueW = w;
        queueH = bottom - totalsH - y;
        int fit = Math.max(1, (int) (queueH / QUEUE_ROW));
        queueFirst = Math.max(0, Math.min(queueFirst, q.size() - fit));
        if (q.isEmpty()) p.text("The queue is empty.", Misc.getGrayColor(), x, y, w);
        for (int i = queueFirst; i < q.size() && i < queueFirst + fit; i++) {
            ProdJob j = q.get(i);
            Item it = Production.item(j);
            float yy = y + (i - queueFirst) * QUEUE_ROW;
            p.box(x, yy, w, QUEUE_ROW - 4f, Canvas.ROW, Canvas.CARD_EDGE);
            if (it != null) icon(it.sprite, x + 3f, yy + 3f, 36f, 36f);
            String name = (it == null ? j.spec : it.name) + (j.count > 1 ? " x" + j.count : "");
            p.text(name, Misc.getTextColor(), x + 44f, yy + 2f, w - 104f);
            Module f = Production.forgeById(j.forge);
            Float e = eta.get(j.id);
            String status;
            Color sc = Misc.getGrayColor();
            String tip = f != null ? "Your Nanoforge (" + Production.sizeLetter(f) + ") is building this. The time shown is until the last one is done."
                    : "This is waiting for a free Nanoforge that can build it. The time shown is an estimate.";
            if (f != null && Production.waitingForCredits(j)) {
                status = "Waiting for credits";
                sc = Misc.getNegativeHighlightColor();
            } else if (e == null || Float.isInfinite(e)) {
                status = it == null ? "Unknown item" : "Needs a Nanoforge (" + Production.smallestFor(it.cls) + ")";
                if (it != null) tip = "This is waiting for a Nanoforge (" + Production.smallestFor(it.cls) + ") or bigger that has crew.";
                sc = Misc.getNegativeHighlightColor();
            } else if (f != null) {
                status = "Nanoforge " + Production.sizeLetter(f) + ": " + days(e) + " days";
            } else {
                status = "Waiting: about " + days(e) + " days";
            }
            p.text(status, sc, x + 44f, yy + 20f, w - 104f);
            p.tip(x, yy, w - 60f, QUEUE_ROW - 4f, (it == null ? j.spec : it.name) + (j.count > 1 ? " (" + j.count + " left to build)" : ""), tip);
            if (it != null && j.done > 0f) {
                float frac = Math.max(0f, Math.min(1f, j.done / Production.work(it.value)));
                p.box(x + 44f, yy + QUEUE_ROW - 9f, (w - 104f) * Math.max(0.03f, frac), 2f, Misc.getPositiveHighlightColor(), null);
            }
            p.button("pup:" + j.id, "^", x + w - 56f, yy + 9f, 24f, 24f,
                    j.forge == null && i > 0 && q.get(i - 1).forge == null);
            p.tip(x + w - 56f, yy + 9f, 24f, 24f, ModuleBoard.UP_TIP);
            p.button("pcancel:" + j.id, "x", x + w - 28f, yy + 9f, 24f, 24f, true);
            p.tip(x + w - 28f, yy + 9f, 24f, 24f, j.paid > 0f ? "Cancel it. You'll get back the credits for the work that isn't done yet."
                    : "Cancel it. You haven't paid anything for it yet.");
        }
        if (q.size() > fit) {
            p.text((queueFirst + 1) + " to " + Math.min(q.size(), queueFirst + fit) + " of " + q.size() + " (scroll for more)",
                    Misc.getGrayColor(), x, bottom - totalsH - 18f, w);
        }
        // Totals.
        float done = 0f;
        boolean stuck = false;
        for (ProdJob j : q) {
            Float e = eta.get(j.id);
            if (e == null || Float.isInfinite(e)) stuck = true;
            else done = Math.max(done, e);
        }
        float ty = bottom - totalsH + 4f;
        p.marked("Still to pay: " + Canvas.yellow(Misc.getDGSCredits(Production.costLeft())), Misc.getTextColor(), x, ty, w);
        String when = q.isEmpty() || (stuck && forges.isEmpty()) ? "" : stuck ? "Some of these need a bigger Nanoforge."
                : "Everything will be done in about " + days(done) + " days.";
        p.text(when, stuck ? Misc.getNegativeHighlightColor() : Misc.getGrayColor(), x, ty + 20f, w);
    }

    /** "0.5", "4.2", "17" or "-". */
    static String days(float d) {
        if (Float.isInfinite(d) || Float.isNaN(d)) return "-";
        if (d > 0f && d < 0.1f) return "<0.1";
        if (d < 10f) return String.valueOf(Math.round(d * 10f) / 10f);
        return String.valueOf(Math.round(d));
    }

    /** Ship and weapon pictures are loaded once, the first time they are shown. */
    private static final Set<String> tried = new HashSet<>();

    private void icon(String path, float x, float y, float w, float h) {
        if (path == null || path.isEmpty()) return;
        SpriteAPI s = Canvas.sprite(path);
        if ((s == null || s.getWidth() <= 0f || s.getTextureId() == 0) && tried.add(path)) {
            try {
                Global.getSettings().loadTexture(path);
            } catch (Exception e) {
                // Not every item has a picture; leave the space empty.
            }
            s = Canvas.sprite(path);
        }
        if (s != null && s.getWidth() > 0f) p.picture(s, x, y, w, h);
    }

    // ---- Input ----

    boolean act(String a) {
        if ("psearch".equals(a)) {
            p.startLine(SEARCH, search);
        } else if ("psearch_clear".equals(a)) {
            search = "";
            firstRow = 0;
        } else if (a.startsWith("pkind:")) {
            String k = a.substring(6);
            kind = k.isEmpty() ? null : k;
            size = -1;
            design = null;
            firstRow = 0;
            designFirst = 0;
        } else if (a.startsWith("psize:")) {
            size = Integer.parseInt(a.substring(6));
            firstRow = 0;
        } else if (a.startsWith("pdesign:")) {
            String d = a.substring(8);
            design = d.isEmpty() ? null : d;
            firstRow = 0;
        } else if ("pbuildable".equals(a)) {
            buildable = !buildable;
            firstRow = 0;
        } else if (a.startsWith("psort:")) {
            int c = Integer.parseInt(a.substring(6));
            if (c == sortCol) {
                sortUp = !sortUp;
            } else {
                sortCol = c;
                sortUp = true;
            }
            firstRow = 0;
        } else if (a.startsWith("pitem:")) {
            chosen = a.substring(6);
        } else if (a.startsWith("pcodex:")) {
            Global.getSettings().showCodex(a.substring(7));
        } else if (a.startsWith("pqty:")) {
            qty = Math.max(1, Math.min(99, qty + Integer.parseInt(a.substring(5))));
        } else if ("padd".equals(a)) {
            Item it = chosenItem();
            if (it != null && Production.add(it, qty) != null) {
                p.say("Added to the queue: " + (qty > 1 ? qty + " " : "") + it.name + ".", Misc.getPositiveHighlightColor());
                Global.getSoundPlayer().playUISound("ui_button_pressed", 1f, 1f);
            }
        } else if (a.startsWith("pcancel:")) {
            ProdJob j = job(a.substring(8));
            if (j != null) {
                float back = Production.cancel(j);
                p.say(back > 0f ? "Cancelled. You got " + Misc.getDGSCredits(back) + " back." : "Cancelled.",
                        Misc.getPositiveHighlightColor());
            }
        } else if (a.startsWith("pup:")) {
            ProdJob j = job(a.substring(4));
            if (j != null) Production.moveUp(j, !ModuleBoard.shift());
        } else {
            return false;
        }
        return true;
    }

    private static Item chosenItem() {
        if (chosen == null) return null;
        for (Item it : Production.items()) if (it.key().equals(chosen)) return it;
        return null;
    }

    private static ProdJob job(String id) {
        for (ProdJob j : Production.queue()) if (j.id.equals(id)) return j;
        return null;
    }

    /** The typed search line (Enter). */
    static void searched(String text) {
        search = text == null ? "" : text;
        firstRow = 0;
    }

    /** The wheel: the table by three rows, the design list and the queue by one. */
    boolean onScroll(int dir, float x, float y) {
        if (in(x, y, tableX, tableY, tableW + BAR_W + 8f, tableH)) {
            if (!scrolls) return false;
            firstRow = Math.max(0, Math.min(rowsTotal - rowsShown, firstRow - dir * 3));
            return true;
        }
        if (in(x, y, designX, designY, designW, designH)) {
            designFirst = Math.max(0, designFirst - dir);
            return true;
        }
        if (in(x, y, queueX, queueY, queueW, queueH)) {
            queueFirst = Math.max(0, queueFirst - dir);
            return true;
        }
        return false;
    }

    private static boolean in(float x, float y, float bx, float by, float bw, float bh) {
        return x >= bx && x <= bx + bw && y >= by && y <= by + bh;
    }

    /** A press on the table's scroll bar: on the thumb it takes it, elsewhere the thumb jumps there. */
    boolean onPress(int button, float x, float y) {
        if (!scrolls || button != 0 || x < barX - 3f || x > barX + BAR_W + 3f || y < barTop || y > barTop + barH) return false;
        if (y >= thumbTop && y <= thumbTop + thumbLen) {
            dragAt = y - thumbTop;
            return true;
        }
        dragAt = thumbLen / 2f;
        return moveThumb(y);
    }

    boolean onMouse(float x, float y) {
        return !Float.isNaN(dragAt) && moveThumb(y);
    }

    void onRelease(int button, float x, float y) {
        dragAt = Float.NaN;
    }

    private boolean moveThumb(float y) {
        float room = barH - thumbLen;
        int span = rowsTotal - rowsShown;
        if (room <= 0f || span <= 0) return false;
        float frac = Math.max(0f, Math.min(1f, (y - dragAt - barTop) / room));
        int row = Math.round(frac * span);
        if (row == firstRow) return false;
        firstRow = row;
        return true;
    }
}
