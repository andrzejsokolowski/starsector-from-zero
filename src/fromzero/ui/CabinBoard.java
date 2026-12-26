package fromzero.ui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.util.Misc;

import fromzero.cabin.Cabin;
import oddiszcommons.furniture.Furniture;

/**
 * 0.9.0 (FZ-47): the Quarters page, the captain's cabin on the leader ship. The cabin's slots and what its furniture
 * does on the left, the shared furniture storage on the right. Pieces are dragged from the storage onto a slot and
 * between slots; a click on a stored piece puts it in the first empty slot; a right click or a drag back to the storage
 * takes a piece out.
 */
final class CabinBoard {

    static final String CABIN_ART = "graphics/from_zero/cabin/cabin.jpg";
    private static final float M = 20f;
    private static final float SLOT = 76f;
    private static final float SLOT_GAP = 10f;
    private static final float TILE = 64f;
    private static final float TILE_GAP = 8f;
    private static final float LINE = 20f;

    private final FromZeroPage.Panel p;

    /** {x, y} of each slot, laid out by {@link #build}. */
    private final List<float[]> slots = new ArrayList<>();
    /** The stored pieces shown, with {x, y} of their tiles. */
    private final List<String> tileIds = new ArrayList<>();
    private final List<float[]> tiles = new ArrayList<>();
    /** {x, y, w, h} of the storage column, where a piece dragged from a slot is dropped to take it out. */
    private float[] storageArea;
    private int skipRows;
    /** 0.9.2: the effect list's first shown line, and where it is (for the wheel). */
    private int skipLines;
    private float[] linesArea;

    /** What the mouse took: a stored piece's id, or a slot number; null for nothing. */
    private String pressedId;
    private int pressedSlot = -1;
    private float pressX, pressY;
    private boolean dragging;

    CabinBoard(FromZeroPage.Panel p) {
        this.p = p;
    }

    void build(float top) {
        slots.clear();
        tiles.clear();
        tileIds.clear();
        float width = p.width();
        // As the other pages: the bottom 60 pixels sit under the game's own button bar.
        float height = p.height() - 60f;
        float leftW = Math.min(640f, Math.max(420f, (width - 3 * M) * 0.52f));
        float y = top + 4f;
        p.section("Captain's cabin", M, y, leftW);
        y += Canvas.SECTION_H;
        p.panelBox(M, y, leftW, height - y);
        y += 8f;
        float ix = M + 8f;
        float iw = leftW - 16f;

        SpriteAPI art = Canvas.sprite(CABIN_ART);
        picRect = null;
        if (art != null && art.getWidth() > 0f) {
            float picH = Math.min(230f, iw / 3f + 4f);
            p.box(ix, y, iw, picH, Canvas.CARD, Canvas.CARD_EDGE);
            p.picture(art, ix + 2f, y + 2f, iw - 4f, picH - 4f);
            // Where picture() put it (as large as fits, centred): the furniture is drawn over it at these numbers.
            float k = Math.min((iw - 4f) / art.getWidth(), (picH - 4f) / art.getHeight());
            float dw = art.getWidth() * k, dh = art.getHeight() * k;
            picRect = new float[] {ix + 2f + (iw - 4f - dw) / 2f, y + 2f + (picH - 4f - dh) / 2f, dw, dh};
            y += picH + 10f;
        }

        int n = Cabin.slots();
        int perRow = Math.max(1, (int) ((iw + SLOT_GAP) / (SLOT + SLOT_GAP)));
        for (int i = 0; i < n; i++) {
            float sx = ix + (i % perRow) * (SLOT + SLOT_GAP);
            float sy = y + (i / perRow) * (SLOT + SLOT_GAP);
            slots.add(new float[] {sx, sy});
            p.box(sx, sy, SLOT, SLOT, new Color(0, 0, 0, 255), Canvas.CARD_EDGE);
        }
        y += ((n + perRow - 1) / perRow) * (SLOT + SLOT_GAP) + 4f;

        // 0.9.1: research raises the furniture's power (100% before any, since 1.6.0).
        p.section("In the cabin (" + Math.round(Cabin.power() * fromzero.RuleHooks.furniture() * 100f) + "% power)", ix, y, iw);
        y += Canvas.SECTION_H + 6f;
        if (!Cabin.working()) {
            p.text(fromzero.RuleHooks.furniture() <= 0f ? "Your rules turn furniture off." : "Your leader ship isn't in your fleet.", Misc.getNegativeHighlightColor(), ix, y, iw);
            y += LINE;
        }
        List<String> placed = Cabin.placed();
        if (placed.isEmpty()) {
            p.text("Your cabin is empty.", Misc.getGrayColor(), ix, y, iw);
        }
        Color text = Cabin.working() ? Misc.getTextColor() : Misc.getGrayColor();
        // 0.9.2: with research's extra slots the list can pass the bottom: the wheel scrolls it.
        List<String> all = new ArrayList<>();
        for (String id : placed) {
            for (String line : Cabin.lines(id)) {
                all.add(Furniture.name(id) + ": " + (Cabin.working() ? Canvas.green(line) : line));
            }
        }
        int fitLines = Math.max(1, (int) ((height - y - 4f) / LINE));
        boolean more = all.size() > fitLines;
        if (more) fitLines = Math.max(1, fitLines - 1);
        skipLines = Math.max(0, Math.min(skipLines, all.size() - fitLines));
        linesArea = new float[] {ix, y, iw, height - y};
        for (int i = skipLines; i < all.size() && i < skipLines + fitLines; i++) {
            p.marked(all.get(i), text, ix, y, iw);
            y += LINE;
        }
        if (more) {
            p.text((skipLines + 1) + "-" + Math.min(all.size(), skipLines + fitLines) + " of " + all.size() + " lines",
                    Misc.getGrayColor(), ix, y, iw);
        }

        // ---- The storage ----
        float px = M + leftW + 20f;
        float pw = width - px - M;
        float y2 = top + 4f;
        p.section("Furniture storage", px, y2, pw);
        y2 += Canvas.SECTION_H;
        p.panelBox(px, y2, pw, height - y2);
        storageArea = new float[] {px, y2, pw, height - y2};
        y2 += 8f;
        float x2 = px + 8f;
        float w2 = pw - 16f;
        Map<String, Integer> stored = Cabin.storage();
        if (stored.isEmpty()) {
            p.text("You don't have any furniture in storage.", Misc.getGrayColor(), x2, y2, w2);
            return;
        }
        int per = Math.max(1, (int) ((w2 + TILE_GAP) / (TILE + TILE_GAP)));
        int rows = (stored.size() + per - 1) / per;
        int fit = Math.max(1, (int) ((height - y2 - 30f) / (TILE + TILE_GAP)));
        skipRows = Math.max(0, Math.min(skipRows, rows - fit));
        int i = 0;
        for (Map.Entry<String, Integer> e : stored.entrySet()) {
            int row = i / per - skipRows;
            int col = i % per;
            i++;
            if (row < 0 || row >= fit) continue;
            float tx = x2 + col * (TILE + TILE_GAP);
            float ty = y2 + row * (TILE + TILE_GAP);
            tileIds.add(e.getKey());
            tiles.add(new float[] {tx, ty});
            p.box(tx, ty, TILE, TILE, new Color(0, 0, 0, 255), Canvas.CARD_EDGE);
            if (e.getValue() > 1) {
                p.label("x" + e.getValue(), Color.WHITE, tx, ty + TILE - 18f, TILE - 4f, 16f, Alignment.RMID,
                        Fonts.DEFAULT_SMALL);
            }
        }
        if (rows > fit) {
            p.text((skipRows + 1) + "-" + Math.min(rows, skipRows + fit) + " of " + rows + " rows",
                    Misc.getGrayColor(), x2, height - 24f, w2);
        }
    }

    /** {x, y, w, h} of the cabin picture as drawn, or null without one. */
    private float[] picRect;
    /** The pieces in the cabin are lit like the room: a little darker and warmer than their icons. */
    private static final Color ROOM_LIGHT = new Color(225, 215, 200);

    /**
     * 0.9.2 (the author: "it would be nice if we could overlay the sprites of the furniture on top of the image ... the cat
     * always spawns here, the bed always is added"): every piece in the cabin at its kind's spot in the picture, the
     * back of the room first. A second piece of a kind takes the kind's next spot; past the last spot it does not show.
     */
    private void drawRoom(float alpha) {
        if (picRect == null) return;
        Map<String, Integer> used = new java.util.HashMap<>();
        List<Object[]> draw = new ArrayList<>();
        for (String id : Cabin.placed()) {
            Furniture.Piece piece = Furniture.get(id);
            if (piece == null) continue;
            List<float[]> spots = fromzero.cabin.CabinDefs.get().spots.get(piece.kind);
            if (spots == null) continue;
            int n = used.getOrDefault(piece.kind, 0);
            if (n >= spots.size()) continue;
            used.put(piece.kind, n + 1);
            draw.add(new Object[] {piece, spots.get(n)});
        }
        draw.sort((a, b) -> Float.compare(((float[]) a[1])[1], ((float[]) b[1])[1]));
        float fade = Cabin.working() ? 1f : 0.6f;
        for (Object[] d : draw) {
            Furniture.Piece piece = (Furniture.Piece) d[0];
            float[] s = (float[]) d[1];
            SpriteAPI sprite = Canvas.sprite(piece.picture);
            if (sprite == null || sprite.getWidth() <= 0f) continue;
            float h = s[2] * picRect[3];
            float w = h * sprite.getWidth() / sprite.getHeight();
            p.drawSprite(sprite, picRect[0] + s[0] * picRect[2], picRect[1] + s[1] * picRect[3], w, h, 0f, ROOM_LIGHT,
                    alpha * fade);
        }
    }

    // ---- Drawing, every frame ----

    void drawUnder(float alpha) {
        drawRoom(alpha);
        for (int i = 0; i < slots.size(); i++) {
            String id = Cabin.at(i);
            if (id.isEmpty() || (dragging && pressedSlot == i)) continue;
            float[] s = slots.get(i);
            icon(id, s[0] + SLOT / 2f, s[1] + SLOT / 2f, SLOT - 10f, Cabin.working() ? 1f : 0.5f, alpha);
        }
        for (int i = 0; i < tiles.size(); i++) {
            float[] t = tiles.get(i);
            String id = tileIds.get(i);
            boolean last = dragging && id.equals(pressedId) && Furniture.stored(id) <= 1;
            icon(id, t[0] + TILE / 2f, t[1] + TILE / 2f, TILE - 8f, last ? 0.3f : 1f, alpha);
        }
        float mx = p.mouseX(), my = p.mouseY();
        int slot = slotAt(mx, my);
        if (slot >= 0) {
            float[] s = slots.get(slot);
            p.frame(s[0], s[1], SLOT, SLOT, dragging ? Misc.getPositiveHighlightColor() : GridView.HOVER, alpha);
        } else if (!dragging) {
            int t = tileAt(mx, my);
            if (t >= 0) p.frame(tiles.get(t)[0], tiles.get(t)[1], TILE, TILE, GridView.HOVER, alpha);
        }
    }

    void drawOver(float alpha) {
        if (!dragging) return;
        String id = pressedId != null ? pressedId : Cabin.at(pressedSlot);
        if (id.isEmpty()) return;
        icon(id, p.mouseX(), p.mouseY(), SLOT - 10f, 0.85f, alpha);
    }

    private void icon(String id, float cx, float cy, float size, float fade, float alpha) {
        Furniture.Piece piece = Furniture.get(id);
        SpriteAPI s = piece == null ? null : Canvas.sprite(piece.picture);
        if (s == null || s.getWidth() <= 0f || s.getHeight() <= 0f) return;
        float k = Math.min(size / s.getWidth(), size / s.getHeight());
        p.drawSprite(s, cx, cy, s.getWidth() * k, s.getHeight() * k, 0f, null, alpha * fade);
    }

    // ---- The mouse ----

    private int slotAt(float x, float y) {
        for (int i = 0; i < slots.size(); i++) {
            float[] s = slots.get(i);
            if (x >= s[0] && x <= s[0] + SLOT && y >= s[1] && y <= s[1] + SLOT) return i;
        }
        return -1;
    }

    private int tileAt(float x, float y) {
        for (int i = 0; i < tiles.size(); i++) {
            float[] t = tiles.get(i);
            if (x >= t[0] && x <= t[0] + TILE && y >= t[1] && y <= t[1] + TILE) return i;
        }
        return -1;
    }

    private boolean inStorage(float x, float y) {
        return storageArea != null && x >= storageArea[0] && x <= storageArea[0] + storageArea[2]
                && y >= storageArea[1] && y <= storageArea[1] + storageArea[3];
    }

    boolean onPress(int button, float x, float y) {
        int slot = slotAt(x, y);
        if (button == 1) {
            if (slot >= 0 && Cabin.remove(slot)) {
                Global.getSoundPlayer().playUISound("ui_cargo_special_industrial_drop", 1f, 1f);
                p.rebuild();
                return true;
            }
            return false;
        }
        if (button != 0) return false;
        pressedId = null;
        pressedSlot = -1;
        dragging = false;
        if (slot >= 0 && !Cabin.at(slot).isEmpty()) {
            pressedSlot = slot;
        } else {
            int t = tileAt(x, y);
            if (t < 0) return false;
            pressedId = tileIds.get(t);
        }
        pressX = x;
        pressY = y;
        return true;
    }

    void onMouse(float x, float y) {
        if ((pressedId != null || pressedSlot >= 0) && !dragging
                && (Math.abs(x - pressX) > 5f || Math.abs(y - pressY) > 5f)) {
            dragging = true;
        }
    }

    /** 1.0.2 (FZ-122): Escape lets go of the piece in hand: it stays where it was. */
    boolean onEscape() {
        if (!dragging) return false;
        pressedId = null;
        pressedSlot = -1;
        dragging = false;
        return true;
    }

    void onRelease(int button, float x, float y) {
        if (button != 0 || (pressedId == null && pressedSlot < 0)) return;
        boolean changed = false;
        if (pressedId != null) {
            int slot = dragging ? slotAt(x, y) : Cabin.firstEmpty();
            if (slot >= 0) changed = Cabin.place(pressedId, slot);
        } else if (dragging) {
            String id = Cabin.at(pressedSlot);
            int slot = slotAt(x, y);
            if (slot >= 0) changed = Cabin.place(id, slot);
            else if (inStorage(x, y)) changed = Cabin.remove(pressedSlot);
        }
        pressedId = null;
        pressedSlot = -1;
        dragging = false;
        if (changed) Global.getSoundPlayer().playUISound("ui_cargo_special_industrial_pickup", 1f, 1f);
        p.rebuild();
    }

    boolean onScroll(int dir, float x, float y) {
        float[] a = linesArea;
        if (a != null && x >= a[0] && x <= a[0] + a[2] && y >= a[1] && y <= a[1] + a[3]) {
            skipLines = Math.max(0, skipLines - dir);
            p.rebuild();
            return true;
        }
        if (!inStorage(x, y)) return false;
        skipRows = Math.max(0, skipRows - dir);
        p.rebuild();
        return true;
    }

    // ---- Tooltips ----

    Object hoverKey(float x, float y) {
        if (dragging) return null;
        int slot = slotAt(x, y);
        if (slot >= 0) return Cabin.at(slot).isEmpty() ? null : "c:" + Cabin.at(slot);
        int t = tileAt(x, y);
        return t >= 0 ? "s:" + tileIds.get(t) : null;
    }

    String[] hoverTip(Object key) {
        if (!(key instanceof String) || ((String) key).length() < 3) return null;
        String id = ((String) key).substring(2);
        List<String> out = new ArrayList<>();
        String kind = Cabin.kindName(id);
        out.add(Canvas.yellow(Furniture.name(id)) + (kind.isEmpty() ? "" : " (" + kind + ")"));
        for (String line : Cabin.lines(id)) out.add(Canvas.green(line));
        return out.toArray(new String[0]);
    }
}
