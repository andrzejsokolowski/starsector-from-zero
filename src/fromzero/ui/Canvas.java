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
 * A panel that draws and hit-tests its own buttons, a trimmed copy of Landlordsector's ui/Canvas (same
 * author). Buttons made from tooltips inside custom panels can look right and never report a click, so
 * every control here is a rectangle this class draws, with a label on top, and clicks are read from the
 * mouse in {@link #advance}.
 *
 * <p>Coordinates are from the panel's top left, y growing downwards.
 */
public abstract class Canvas implements CustomUIPanelPlugin {

    public static final Color CARD = new Color(22, 30, 44, 255);
    public static final Color CARD_EDGE = new Color(70, 84, 110, 255);
    public static final Color BTN = new Color(30, 44, 66, 255);
    public static final Color BTN_HOVER = new Color(46, 66, 98, 255);
    public static final Color BTN_OFF = new Color(26, 28, 34, 255);
    public static final Color GOLD = new Color(200, 170, 80, 255);

    /** A control this panel draws itself. */
    protected static final class Btn {
        final Object action;
        final float x, y, w, h;
        boolean enabled = true;
        boolean hovered;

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

        Box(float x, float y, float w, float h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    private static final class Pic {
        final String path;
        final float x, y, w, h;

        Pic(String path, float x, float y, float w, float h) {
            this.path = path;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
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

    private static final float TIP_W = 340f;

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

    protected Canvas(float width, float height) {
        this.width = width;
        this.height = height;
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
        build();
    }

    protected abstract void build();

    protected abstract void onAction(Object action);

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

    protected LabelAPI title(String text, float x, float y, float w) {
        return label(text, GOLD, x, y, w, 26f, Alignment.LMID, Fonts.ORBITRON_20AA);
    }

    protected Btn button(Object action, String caption, float x, float y, float w, float h, boolean enabled) {
        Btn b = new Btn(action, x, y, w, h);
        b.enabled = enabled;
        label(caption, enabled ? Misc.getButtonTextColor() : Misc.getGrayColor(), x, y, w, h, Alignment.MID,
                Fonts.DEFAULT_SMALL);
        buttons.add(b);
        return b;
    }

    protected void box(float x, float y, float w, float h) {
        boxes.add(new Box(x, y, w, h));
    }

    /** A picture drawn to fill the box exactly: size the box to the picture's own shape. */
    protected void picture(String path, float x, float y, float w, float h) {
        if (path != null) pics.add(new Pic(path, x, y, w, h));
    }

    /** Tooltip lines shown while the mouse is over the area. */
    protected void tip(float x, float y, float w, float h, String... lines) {
        tips.add(new Tip(x, y, w, h, lines));
    }

    // ---- Tooltips ----

    private void hideTip() {
        if (tipPanel != null && panel != null) panel.removeComponent(tipPanel);
        tipPanel = null;
        shownTip = null;
    }

    private void showTip(Tip t, float mx, float my) {
        hideTip();
        float h = 12f + t.lines.length * 18f;
        tipPanel = panel.createCustomPanel(TIP_W, h, new TipPlugin());
        float y = 6f;
        for (String line : t.lines) {
            LabelAPI l = Global.getSettings().createLabel(line, Fonts.DEFAULT_SMALL);
            l.setColor(Misc.getTextColor());
            tipPanel.addComponent((UIComponentAPI) l).inTL(10f, y).setSize(TIP_W - 20f, 18f);
            y += 18f;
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
        boolean inside = mx >= 0 && my >= 0 && mx <= p.getWidth() && my <= p.getHeight();
        for (Btn b : buttons) b.hovered = inside && b.enabled && contains(b, mx, my);

        Tip over = null;
        if (inside) {
            for (Tip t : tips) {
                if (mx >= t.x && mx <= t.x + t.w && my >= t.y && my <= t.y + t.h) over = t;
            }
        }
        if (over != shownTip) {
            if (over == null) hideTip();
            else showTip(over, mx, my);
        }

        boolean down = Mouse.isButtonDown(0);
        boolean clicked = down && !wasDown;
        wasDown = down;
        if (!clicked || !inside) return;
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

    @Override
    public void processInput(List<InputEventAPI> events) {
        // Escape is left alone, so the Manage screen still closes on it.
        if (events == null) return;
        for (InputEventAPI e : events) {
            if (!e.isConsumed() && e.isKeyDownEvent() && e.getEventValue() == Keyboard.KEY_ESCAPE) return;
        }
    }

    @Override
    public void buttonPressed(Object buttonId) {
    }

    @Override
    public void render(float alphaMult) {
    }

    @Override
    public void renderBelow(float alphaMult) {
        if (p == null) return;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            for (Box b : boxes) {
                quad(b.x, b.y, b.w, b.h, CARD, alphaMult);
                frame(b.x, b.y, b.w, b.h, CARD_EDGE, alphaMult * 0.8f);
            }
            for (Btn b : buttons) {
                Color fill = !b.enabled ? BTN_OFF : b.hovered ? BTN_HOVER : BTN;
                quad(b.x, b.y, b.w, b.h, fill, alphaMult);
                frame(b.x, b.y, b.w, b.h, b.enabled ? GOLD : CARD_EDGE, alphaMult * (b.hovered ? 1f : 0.5f));
            }
            for (Pic pic : pics) sprite(pic.path, pic.x, pic.y, pic.w, pic.h, alphaMult);
        } finally {
            GL11.glPopAttrib();
        }
    }

    // ---- Drawing helpers, all in top-down panel coordinates ----

    private float glX(float x) {
        return p.getX() + x;
    }

    private float glY(float y, float h) {
        return p.getY() + p.getHeight() - y - h;
    }

    private void quad(float x, float y, float w, float h, Color c, float alpha) {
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

    private void frame(float x, float y, float w, float h, Color c, float alpha) {
        quad(x, y, w, 1f, c, alpha);
        quad(x, y + h - 1f, w, 1f, c, alpha);
        quad(x, y, 1f, h, c, alpha);
        quad(x + w - 1f, y, 1f, h, c, alpha);
    }

    private void sprite(String path, float x, float y, float w, float h, float alpha) {
        if (path == null || w <= 0f || h <= 0f) return;
        SpriteAPI s = Global.getSettings().getSprite(path);
        if (s == null) return;
        s.setTexX(0f);
        s.setTexY(0f);
        s.setTexWidth(s.getTextureWidth());
        s.setTexHeight(s.getTextureHeight());
        s.setSize(w, h);
        s.setAlphaMult(alpha);
        s.setNormalBlend();
        s.render(glX(x), glY(y, h));
    }
}
