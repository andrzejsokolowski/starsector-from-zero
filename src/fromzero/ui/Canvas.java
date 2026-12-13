package fromzero.ui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CustomUIPanelPlugin;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.ui.PositionAPI;
import com.fs.starfarer.api.ui.UIComponentAPI;
import com.fs.starfarer.api.util.Misc;

/**
 * A panel that draws and hit-tests its own buttons, a trimmed copy of Landlordsector's ui/Canvas (same author).
 * Buttons made from tooltips inside custom panels can look right and never report a click, so every control here is
 * a rectangle this class draws, with a label on top, and clicks are read from the mouse in {@link #advance}.
 *
 * <p>Coordinates are from the panel's top left, y growing downwards.
 */
public abstract class Canvas implements CustomUIPanelPlugin {

    public static final Color BG = new Color(10, 14, 22, 250);
    public static final Color CARD = new Color(22, 30, 44, 255);
    public static final Color CARD_EDGE = new Color(70, 84, 110, 255);
    public static final Color ROW = new Color(26, 34, 50, 255);
    public static final Color ROW_SELECTED = new Color(64, 54, 26, 255);
    public static final Color BTN = new Color(30, 44, 66, 255);
    public static final Color BTN_HOVER = new Color(46, 66, 98, 255);
    public static final Color BTN_OFF = new Color(26, 28, 34, 255);
    public static final Color BTN_ON = new Color(80, 66, 28, 255);
    public static final Color GOLD = new Color(200, 170, 80, 255);

    /** A control this panel draws itself. */
    protected static final class Btn {
        final Object action;
        final float x, y, w, h;
        boolean enabled = true;
        boolean on;
        boolean hovered;
        LabelAPI label;

        Btn(Object action, float x, float y, float w, float h) {
            this.action = action;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    private static final class Box {
        final float x, y, w, h;
        final Color fill;
        final Color edge;

        Box(float x, float y, float w, float h, Color fill, Color edge) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.fill = fill;
            this.edge = edge;
        }
    }

    private static final class Pic {
        final SpriteAPI sprite;
        final float x, y, w, h;
        /** 0.7.0: null draws it as it is. */
        final Color tint;

        Pic(SpriteAPI sprite, float x, float y, float w, float h, Color tint) {
            this.sprite = sprite;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.tint = tint;
        }
    }

    private static final class Tip {
        final float x, y, w, h;
        final String[] lines;

        Tip(float x, float y, float w, float h, String[] lines) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.lines = lines;
        }
    }

    private static final float TIP_W = 380f;
    public static final int MAX_TYPED = 28;

    protected CustomPanelAPI panel;
    protected PositionAPI p;
    protected final float width;
    protected final float height;
    private final List<Btn> buttons = new ArrayList<>();
    private final List<UIComponentAPI> components = new ArrayList<>();
    private final List<Box> boxes = new ArrayList<>();
    private final List<Pic> pics = new ArrayList<>();
    private final List<Tip> tips = new ArrayList<>();
    private Tip shownTip;
    private CustomPanelAPI tipPanel;
    private boolean wasDown = true;
    private boolean wasRightDown = true;
    private float mouseX, mouseY;
    private Object typingKey;
    private StringBuilder typed;
    /** 0.4.0: how long Backspace has been held while typing, and the time towards the next repeat. */
    private float backHeld, backRepeat;
    /** 0.4.0: the key of the tooltip {@link #hoverTip} is showing, or null. */
    private Object dynKey;

    protected Canvas(float width, float height) {
        this.width = width;
        this.height = height;
    }

    public float width() {
        return width;
    }

    public float height() {
        return height;
    }

    /** Hands the panel over and builds the contents. */
    public void attach(CustomPanelAPI panel) {
        this.panel = panel;
        // A mouse button already held (the click that opened this panel) is not a new click.
        wasDown = Mouse.isButtonDown(0);
        rebuild();
    }

    /** Throws away everything and asks the subclass to lay it out again. */
    public final void rebuild() {
        if (panel == null) return;
        for (UIComponentAPI c : components) panel.removeComponent(c);
        components.clear();
        buttons.clear();
        boxes.clear();
        pics.clear();
        tips.clear();
        hideTip();
        try {
            build();
        } catch (RuntimeException e) {
            // A drawing bug must not end the game: say so on the page and keep the log.
            Global.getLogger(Canvas.class).error("From Zero: a page could not be drawn", e);
            text("This page hit an error and could not be drawn. The details are in starsector.log.",
                    Misc.getNegativeHighlightColor(), 20f, height - 60f, width - 40f);
        }
    }

    protected abstract void build();

    protected abstract void onAction(Object action);

    /** The mouse wheel over the panel: 1 up, -1 down, at x, y from the top left. True when used. */
    protected boolean onScroll(int dir, float x, float y) {
        return false;
    }

    /** Enter was pressed while typing a line. */
    protected void onTyped(Object key, String text) {
    }

    // ---- 0.4.0: the mouse and keys for dragging, and drawing every frame ----

    /**
     * A mouse button went down inside the panel (0 left, 1 right), before any button takes it. True when used: then no
     * button gets the click.
     */
    protected boolean onPress(int button, float x, float y) {
        return false;
    }

    /** A mouse button came up, anywhere. */
    protected void onRelease(int button, float x, float y) {
    }

    /** Every frame: where the mouse is. */
    protected void onMouse(float x, float y) {
    }

    /** A key went down while nothing is being typed. True when used. */
    protected boolean onKey(int key) {
        return false;
    }

    /** Drawn every frame over the pictures and boxes, under the text. */
    protected void drawUnder(float alpha) {
    }

    /** Drawn every frame over everything, such as a module being dragged. */
    protected void drawOver(float alpha) {
    }

    /**
     * Where no tooltip area is: something under the mouse that has its own tooltip, or null. The tooltip is made again
     * only when the key changes.
     */
    protected Object hoverKey(float x, float y) {
        return null;
    }

    protected String[] hoverTip(Object key) {
        return null;
    }

    protected float mouseX() {
        return mouseX;
    }

    protected float mouseY() {
        return mouseY;
    }

    // ---- Typing a line (a frame's name) ----

    /** Starts taking keys for a line; Enter ends it in {@link #onTyped}, Escape cancels. */
    protected void startTyping(Object key, String start) {
        typingKey = key;
        typed = new StringBuilder(start == null ? "" : start);
        rebuild();
    }

    protected boolean isTyping(Object key) {
        return typed != null && key != null && key.equals(typingKey);
    }

    protected String typedText() {
        return typed == null ? "" : typed.toString();
    }

    protected void stopTyping() {
        typed = null;
        typingKey = null;
    }

    /** All keys go to the line while typing. True when the line took the event. */
    private boolean typeKey(InputEventAPI e) {
        if (typed == null || !e.isKeyboardEvent()) return false;
        if (e.isKeyDownEvent()) {
            int k = e.getEventValue();
            if (k == Keyboard.KEY_ESCAPE) {
                stopTyping();
                rebuild();
            } else if (k == Keyboard.KEY_RETURN || k == Keyboard.KEY_NUMPADENTER) {
                Object key = typingKey;
                String text = typed.toString().trim();
                stopTyping();
                onTyped(key, text);
                rebuild();
            } else if (k == Keyboard.KEY_BACK) {
                if (typed.length() > 0) typed.setLength(typed.length() - 1);
                rebuild();
            } else {
                char ch = e.getEventChar();
                if (ch >= 32 && ch != 127 && typed.length() < MAX_TYPED) {
                    typed.append(ch);
                    rebuild();
                }
            }
        }
        e.consume();
        return true;
    }

    // ---- Building ----

    protected LabelAPI label(String text, Color color, float x, float y, float w, float h, Alignment align, String font) {
        LabelAPI label = Global.getSettings().createLabel(text == null ? "" : text, font);
        label.setColor(color);
        label.setAlignment(align);
        panel.addComponent((UIComponentAPI) label).inTL(x, y).setSize(w, h);
        components.add((UIComponentAPI) label);
        return label;
    }

    protected LabelAPI text(String text, Color color, float x, float y, float w) {
        return label(text, color, x, y, w, 18f, Alignment.LMID, Fonts.DEFAULT_SMALL);
    }

    protected LabelAPI text(String text, float x, float y, float w) {
        return text(text, Misc.getTextColor(), x, y, w);
    }

    /** Text with some parts in another color, such as a grade. */
    protected LabelAPI highlighted(String text, Color base, Color hl, float x, float y, float w, String... parts) {
        LabelAPI l = text(text, base, x, y, w);
        if (parts.length > 0) {
            l.setHighlight(parts);
            Color[] colors = new Color[parts.length];
            for (int i = 0; i < colors.length; i++) colors[i] = hl;
            l.setHighlightColors(colors);
        }
        return l;
    }

    protected LabelAPI title(String text, float x, float y, float w) {
        return label(text, GOLD, x, y, w, 26f, Alignment.LMID, Fonts.ORBITRON_20AA);
    }

    protected LabelAPI heading(String text, float x, float y, float w) {
        return label(text, GOLD, x, y, w, 22f, Alignment.LMID, Fonts.INSIGNIA_LARGE);
    }

    protected Btn button(Object action, String caption, float x, float y, float w, float h, boolean enabled) {
        Btn b = new Btn(action, x, y, w, h);
        b.enabled = enabled;
        b.label = label(caption, enabled ? Misc.getButtonTextColor() : Misc.getGrayColor(), x, y, w, h, Alignment.MID,
                Fonts.DEFAULT_SMALL);
        buttons.add(b);
        return b;
    }

    /** A tab or toggle: drawn lit while {@code on}. */
    protected Btn toggle(Object action, String caption, float x, float y, float w, float h, boolean on) {
        Btn b = button(action, caption, x, y, w, h, true);
        b.on = on;
        return b;
    }

    protected void box(float x, float y, float w, float h) {
        boxes.add(new Box(x, y, w, h, CARD, CARD_EDGE));
    }

    protected void box(float x, float y, float w, float h, Color fill, Color edge) {
        boxes.add(new Box(x, y, w, h, fill, edge));
    }

    /** A sprite drawn as large as fits in the box, keeping its shape, centred. False when there is no sprite. */
    protected boolean picture(SpriteAPI s, float x, float y, float maxW, float maxH) {
        return picture(s, x, y, maxW, maxH, null);
    }

    /** 0.7.0: tinted, as the game colors its white icons. */
    protected boolean picture(SpriteAPI s, float x, float y, float maxW, float maxH, Color tint) {
        if (s == null || s.getWidth() <= 0f || s.getHeight() <= 0f) return false;
        float scale = Math.min(maxW / s.getWidth(), maxH / s.getHeight());
        float w = s.getWidth() * scale;
        float h = s.getHeight() * scale;
        pics.add(new Pic(s, x + (maxW - w) / 2f, y + (maxH - h) / 2f, w, h, tint));
        return true;
    }

    protected boolean picture(String path, float x, float y, float maxW, float maxH) {
        if (path == null) return false;
        return picture(sprite(path), x, y, maxW, maxH, null);
    }

    protected boolean picture(String path, float x, float y, float maxW, float maxH, Color tint) {
        if (path == null) return false;
        return picture(sprite(path), x, y, maxW, maxH, tint);
    }

    /** Tooltip lines shown while the mouse is over the area. */
    protected void tip(float x, float y, float w, float h, String... lines) {
        if (lines == null || lines.length == 0) return;
        tips.add(new Tip(x, y, w, h, lines));
    }

    // ---- 0.5.0: colored parts in a line: {g:green} {r:red} {y:highlight} ----

    public static String green(String s) {
        return "{g:" + s + "}";
    }

    public static String red(String s) {
        return "{r:" + s + "}";
    }

    public static String yellow(String s) {
        return "{y:" + s + "}";
    }

    /** The line without its marks; the marked parts and their colors are added to the lists. */
    static String unmark(String line, List<String> parts, List<Color> colors) {
        if (line == null || line.indexOf('{') < 0) return line;
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < line.length()) {
            int open = line.indexOf('{', i);
            int close = open < 0 ? -1 : line.indexOf('}', open);
            if (open < 0 || close < 0 || open + 2 >= line.length() || line.charAt(open + 2) != ':') {
                out.append(line.substring(i));
                break;
            }
            out.append(line, i, open);
            char k = line.charAt(open + 1);
            String part = line.substring(open + 3, close);
            out.append(part);
            if (!part.isEmpty()) {
                parts.add(part);
                colors.add(k == 'g' ? Misc.getPositiveHighlightColor() : k == 'r' ? Misc.getNegativeHighlightColor()
                        : Misc.getHighlightColor());
            }
            i = close + 1;
        }
        return out.toString();
    }

    /** A line of text with {g:..} {r:..} {y:..} parts in color. */
    protected LabelAPI marked(String text, Color base, float x, float y, float w) {
        List<String> parts = new ArrayList<>();
        List<Color> colors = new ArrayList<>();
        LabelAPI l = text(unmark(text, parts, colors), base, x, y, w);
        if (!parts.isEmpty()) {
            l.setHighlight(parts.toArray(new String[0]));
            l.setHighlightColors(colors.toArray(new Color[0]));
        }
        return l;
    }

    // ---- Tooltips ----

    private void hideTip() {
        if (tipPanel != null && panel != null) panel.removeComponent(tipPanel);
        tipPanel = null;
        shownTip = null;
        dynKey = null;
    }

    private void showTip(Tip t, float mx, float my) {
        hideTip();
        // Long lines wrap: size each label to its text so nothing spills out of the box.
        List<LabelAPI> labels = new ArrayList<>();
        List<Float> heights = new ArrayList<>();
        float h = 12f;
        for (String line : t.lines) {
            List<String> parts = new ArrayList<>();
            List<Color> colors = new ArrayList<>();
            LabelAPI l = Global.getSettings().createLabel(unmark(line, parts, colors), Fonts.DEFAULT_SMALL);
            l.setColor(Misc.getTextColor());
            if (!parts.isEmpty()) {
                l.setHighlight(parts.toArray(new String[0]));
                l.setHighlightColors(colors.toArray(new Color[0]));
            }
            float lh = Math.max(18f, l.autoSizeToWidth(TIP_W - 20f).getHeight() + 2f);
            labels.add(l);
            heights.add(lh);
            h += lh;
        }
        tipPanel = panel.createCustomPanel(TIP_W, h, new TipPlugin());
        float y = 6f;
        for (int i = 0; i < labels.size(); i++) {
            tipPanel.addComponent((UIComponentAPI) labels.get(i)).inTL(10f, y);
            y += heights.get(i);
        }
        float px = Math.min(mx + 18f, width - TIP_W - 4f);
        float py = my + 18f;
        if (py + h > height - 4f) py = Math.max(4f, my - h - 8f);
        panel.addComponent(tipPanel).inTL(Math.max(4f, px), py);
        panel.bringComponentToTop(tipPanel);
        shownTip = t;
    }

    /** Draws its own dark box under the tooltip's labels. */
    private static final class TipPlugin implements CustomUIPanelPlugin {
        private PositionAPI pos;

        @Override
        public void positionChanged(PositionAPI position) {
            pos = position;
        }

        @Override
        public void renderBelow(float alphaMult) {
            if (pos == null) return;
            GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
            try {
                GL11.glDisable(GL11.GL_TEXTURE_2D);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                rect(pos.getX(), pos.getY(), pos.getWidth(), pos.getHeight(), new Color(8, 12, 20, 245), alphaMult);
                rect(pos.getX(), pos.getY(), pos.getWidth(), 1f, GOLD, alphaMult);
                rect(pos.getX(), pos.getY() + pos.getHeight() - 1f, pos.getWidth(), 1f, GOLD, alphaMult);
                rect(pos.getX(), pos.getY(), 1f, pos.getHeight(), GOLD, alphaMult);
                rect(pos.getX() + pos.getWidth() - 1f, pos.getY(), 1f, pos.getHeight(), GOLD, alphaMult);
            } finally {
                GL11.glPopAttrib();
            }
        }

        private static void rect(float x, float y, float w, float h, Color c, float a) {
            GL11.glColor4f(c.getRed() / 255f, c.getGreen() / 255f, c.getBlue() / 255f, c.getAlpha() / 255f * a);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glVertex2f(x, y);
            GL11.glVertex2f(x + w, y);
            GL11.glVertex2f(x + w, y + h);
            GL11.glVertex2f(x, y + h);
            GL11.glEnd();
        }

        @Override
        public void render(float alphaMult) {
        }

        @Override
        public void advance(float amount) {
        }

        @Override
        public void processInput(List<InputEventAPI> events) {
        }

        @Override
        public void buttonPressed(Object buttonId) {
        }
    }

    // ---- Engine callbacks ----

    @Override
    public void positionChanged(PositionAPI position) {
        this.p = position;
    }

    @Override
    public void advance(float amount) {
        if (p == null || panel == null) return;
        float scale = Global.getSettings().getScreenScaleMult();
        float mx = Mouse.getX() / scale - p.getX();
        float my = p.getY() + p.getHeight() - Mouse.getY() / scale;
        mouseX = mx;
        mouseY = my;
        boolean inside = mx >= 0 && my >= 0 && mx <= p.getWidth() && my <= p.getHeight();
        for (Btn b : buttons) b.hovered = inside && b.enabled && contains(b, mx, my);
        holdBackspace(amount);
        onMouse(mx, my);

        Tip over = null;
        if (inside) {
            for (Tip t : tips) {
                if (mx >= t.x && mx <= t.x + t.w && my >= t.y && my <= t.y + t.h) over = t;
            }
        }
        Object key = over == null && inside ? hoverKey(mx, my) : null;
        if (over != null) {
            if (over != shownTip) showTip(over, mx, my);
        } else if (key != null) {
            if (!key.equals(dynKey)) {
                String[] lines = hoverTip(key);
                if (lines != null && lines.length > 0) showTip(new Tip(mx, my, 0f, 0f, lines), mx, my);
                dynKey = key;
            }
        } else if (shownTip != null || dynKey != null) {
            hideTip();
        }

        boolean down = Mouse.isButtonDown(0);
        boolean clicked = down && !wasDown;
        boolean released = !down && wasDown;
        wasDown = down;
        boolean right = Mouse.isButtonDown(1);
        boolean rightClicked = right && !wasRightDown;
        boolean rightReleased = !right && wasRightDown;
        wasRightDown = right;
        if (released) onRelease(0, mx, my);
        if (rightReleased) onRelease(1, mx, my);
        if (rightClicked && inside) onPress(1, mx, my);
        if (!clicked || !inside) return;
        if (onPress(0, mx, my)) return;
        for (Btn b : new ArrayList<>(buttons)) {
            if (!contains(b, mx, my)) continue;
            if (!b.enabled) {
                Global.getSoundPlayer().playUISound("ui_button_disabled_pressed", 1f, 1f);
                return;
            }
            Global.getSoundPlayer().playUISound("ui_button_pressed", 1f, 1f);
            onAction(b.action);
            return;
        }
    }

    private static boolean contains(Btn b, float x, float y) {
        return x >= b.x && x <= b.x + b.w && y >= b.y && y <= b.y + b.h;
    }

    /**
     * 0.4.0 (the author: "the naming doesn't work with holding backspace"): the game sends one key event per press, so a
     * held Backspace keeps deleting from here, after a short wait.
     */
    private void holdBackspace(float amount) {
        if (typed == null || !Keyboard.isKeyDown(Keyboard.KEY_BACK)) {
            backHeld = 0f;
            backRepeat = 0f;
            return;
        }
        backHeld += amount;
        if (backHeld < 0.4f) return;
        backRepeat += amount;
        boolean changed = false;
        while (backRepeat >= 0.035f && typed.length() > 0) {
            backRepeat -= 0.035f;
            typed.setLength(typed.length() - 1);
            changed = true;
        }
        if (typed.length() == 0) backRepeat = 0f;
        if (changed) rebuild();
    }

    @Override
    public void processInput(List<InputEventAPI> events) {
        if (events == null) return;
        for (InputEventAPI e : events) {
            if (e.isConsumed()) continue;
            if (e.isMouseScrollEvent()) {
                if (onScroll(e.getEventValue() > 0 ? 1 : -1, mouseX, mouseY)) e.consume();
                continue;
            }
            // While typing every key is the line's; otherwise Escape is left to the Manage screen.
            if (typeKey(e)) continue;
            if (e.isKeyDownEvent() && e.getEventValue() != Keyboard.KEY_ESCAPE && onKey(e.getEventValue())) e.consume();
        }
    }

    @Override
    public void buttonPressed(Object buttonId) {
    }

    @Override
    public void render(float alphaMult) {
        if (p == null) return;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT);
        try {
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            drawOver(alphaMult);
        } finally {
            GL11.glPopAttrib();
        }
    }

    @Override
    public void renderBelow(float alphaMult) {
        if (p == null) return;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            drawBackground(alphaMult);
            for (Box b : boxes) {
                quad(b.x, b.y, b.w, b.h, b.fill, alphaMult);
                if (b.edge != null) frame(b.x, b.y, b.w, b.h, b.edge, alphaMult * 0.8f);
            }
            for (Btn b : buttons) {
                Color fill = !b.enabled ? BTN_OFF : b.hovered ? BTN_HOVER : b.on ? BTN_ON : BTN;
                quad(b.x, b.y, b.w, b.h, fill, alphaMult);
                frame(b.x, b.y, b.w, b.h, b.enabled ? GOLD : CARD_EDGE, alphaMult * (b.hovered || b.on ? 1f : 0.5f));
            }
            for (Pic pic : pics) sprite(pic, alphaMult);
            drawUnder(alphaMult);
        } finally {
            GL11.glPopAttrib();
        }
    }

    /** Drawn before everything else: nothing on a Manage page, a dark backdrop on a screen of its own. */
    protected void drawBackground(float alpha) {
    }

    // ---- Drawing helpers, all in top-down panel coordinates ----

    private float glX(float x) {
        return p.getX() + x;
    }

    private float glY(float y, float h) {
        return p.getY() + p.getHeight() - y - h;
    }

    protected void quad(float x, float y, float w, float h, Color c, float alpha) {
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(c.getRed() / 255f, c.getGreen() / 255f, c.getBlue() / 255f, c.getAlpha() / 255f * alpha);
        float gx = glX(x);
        float gy = glY(y, h);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(gx, gy);
        GL11.glVertex2f(gx + w, gy);
        GL11.glVertex2f(gx + w, gy + h);
        GL11.glVertex2f(gx, gy + h);
        GL11.glEnd();
    }

    protected void frame(float x, float y, float w, float h, Color c, float alpha) {
        quad(x, y, w, 1f, c, alpha);
        quad(x, y + h - 1f, w, 1f, c, alpha);
        quad(x, y, 1f, h, c, alpha);
        quad(x + w - 1f, y, 1f, h, c, alpha);
    }

    private void sprite(Pic pic, float alpha) {
        SpriteAPI s = pic.sprite;
        s.setTexX(0f);
        s.setTexY(0f);
        s.setTexWidth(s.getTextureWidth());
        s.setTexHeight(s.getTextureHeight());
        float ow = s.getWidth();
        float oh = s.getHeight();
        s.setSize(pic.w, pic.h);
        s.setAlphaMult(alpha);
        s.setColor(pic.tint == null ? Color.WHITE : pic.tint);
        s.setNormalBlend();
        s.render(glX(pic.x), glY(pic.y, pic.h));
        // Sprites are shared by the game: give it back its own size and color.
        s.setSize(ow, oh);
        s.setColor(Color.WHITE);
    }

    /**
     * A sprite drawn w x h around a centre (panel coordinates), turned {@code angle} degrees counter-clockwise, tinted.
     * For drawing every frame from {@link #drawUnder} and {@link #drawOver}.
     */
    protected void drawSprite(SpriteAPI s, float cx, float cy, float w, float h, float angle, Color tint, float alpha) {
        if (s == null) return;
        float ow = s.getWidth();
        float oh = s.getHeight();
        float oa = s.getAngle();
        s.setTexX(0f);
        s.setTexY(0f);
        s.setTexWidth(s.getTextureWidth());
        s.setTexHeight(s.getTextureHeight());
        s.setSize(w, h);
        s.setAngle(angle);
        s.setColor(tint == null ? Color.WHITE : tint);
        s.setAlphaMult(alpha);
        s.setNormalBlend();
        s.renderAtCenter(glX(cx), p.getY() + p.getHeight() - cy);
        s.setSize(ow, oh);
        s.setAngle(oa);
        s.setColor(Color.WHITE);
        s.setAlphaMult(1f);
    }

    /** A sprite by its path, or null when it is missing. */
    protected static SpriteAPI sprite(String path) {
        if (path == null) return null;
        try {
            return Global.getSettings().getSprite(path);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
