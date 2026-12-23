package fromzero.ui;

import java.awt.Color;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CustomUIPanelPlugin;
import com.fs.starfarer.api.campaign.CustomVisualDialogDelegate;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.util.Misc;

import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.req.GamePlayer;
import fromzero.req.Requirements;
import fromzero.shop.Merchants;
import fromzero.shop.Shop;

/** The frame merchant's screen: frames for sale on the left, the chosen one large on the right. */
public final class FrameShop extends Canvas implements CustomVisualDialogDelegate {

    private static final float M = 16f;
    private static final float LIST_W = 300f;
    private static final float ROW_H = 62f;

    private final MarketAPI market;
    private final Shop shop;
    private DialogCallbacks callbacks;
    private int selected;
    private String message = "";
    private Color messageColor = Misc.getTextColor();

    public static float screenW() {
        return Math.max(1000f, Global.getSettings().getScreenWidth() - 80f);
    }

    public static float screenH() {
        return Math.max(680f, Global.getSettings().getScreenHeight() - 80f);
    }

    public FrameShop(MarketAPI market, Shop shop) {
        super(screenW(), screenH());
        this.market = market;
        this.shop = shop;
    }

    // ---- CustomVisualDialogDelegate ----

    @Override
    public void init(CustomPanelAPI panel, DialogCallbacks callbacks) {
        this.callbacks = callbacks;
        callbacks.getPanelFader().setDurationOut(0.3f);
        attach(panel);
    }

    @Override
    public CustomUIPanelPlugin getCustomPanelPlugin() {
        return this;
    }

    @Override
    public float getNoiseAlpha() {
        return 0f;
    }

    @Override
    public void reportDismissed(int option) {
    }

    // ---- Layout ----

    @Override
    protected void drawBackground(float alpha) {
        quad(0f, 0f, width, height, BG, alpha);
        frame(0f, 0f, width, height, GOLD, alpha * 0.5f);
    }

    @Override
    protected void build() {
        preview = null;
        tape = null;
        title("Frames for sale on " + market.getName(), M, 12f, width - 2 * M - 140f);
        button("leave", "Leave", width - M - 120f, 12f, 120f, 30f, true);
        text("Credits: " + Misc.getDGSCredits(GamePlayer.INSTANCE.credits()), Misc.getGrayColor(), M, 46f,
                width - 2 * M);
        float y = 76f;

        List<Shop.Listing> list = shop.listings();
        if (list.isEmpty()) {
            float days = Catalog.get().shopRefreshDays
                    - Global.getSector().getClock().getElapsedDaysSince(shop.rolledAt);
            text("There are no frames for sale right now. New ones will arrive in " + Math.max(1, Math.round(days)) + " days.",
                    M, y, width - 2 * M);
            showMessage();
            return;
        }
        selected = Math.max(0, Math.min(selected, list.size() - 1));
        for (int i = 0; i < list.size(); i++) {
            Shop.Listing l = list.get(i);
            Catalog.Model m = Catalog.get().model(l.model);
            if (m == null) continue;
            float ry = y + i * (ROW_H + 4f);
            toggle("pick:" + i, "", M, ry, LIST_W, ROW_H, i == selected);
            text("Tier " + fromzero.frames.Catalog.tierName(m) + " " + m.name, GOLD, M + 10f, ry + 6f, LIST_W - 20f);
            text(Misc.getDGSCredits(l.price), M + 10f, ry + 24f, LIST_W - 20f);
            // 0.9.2 (FZ-60): the traits as icons, like Landlordsector's homes; their names on hover.
            float tx = M + LIST_W - 10f;
            int shown = 0;
            for (int k = l.traits().size() - 1; k >= 0; k--) {
                Catalog.Trait t = Catalog.get().trait(l.traits().get(k));
                if (t == null) continue;
                tx -= 26f;
                FrameCard.traitIcon(this, t, tx, ry + 22f, 24f);
                shown++;
            }
            // 0.23.0: frames your research does not cover yet are listed, taped off.
            if (Merchants.locked(m) != null) {
                text("Unable to operate yet", new Color(242, 196, 24), M + 10f, ry + 40f, LIST_W - 20f);
            } else if (shown == 0) {
                text("No traits", Misc.getGrayColor(), M + 10f, ry + 40f, LIST_W - 20f);
            }
        }

        Shop.Listing l = list.get(selected);
        Catalog.Model m = Catalog.get().model(l.model);
        if (m == null) return;
        float dx = M + LIST_W + 24f;
        float dw = Math.min(760f, width - dx - M);
        Requirements cost = Merchants.cost(l);
        // The picture on the left, the sheet and the price on its right.
        float picH = Math.max(200f, Math.min(520f, height - y - 60f));
        float picW = Math.min(dw * 0.45f, picH * 0.75f);
        preview = GridView.preview(this, m, dx, y, picW, picH);
        // 0.23.0 (the author: "put "Unable to operate yet" when the research is not fulfilled, kinda like yellow tape
        // across the ship with this text"): the band is drawn over the picture in drawUnder, the words on it here.
        String locked = Merchants.locked(m);
        tape = null;
        if (locked != null) {
            float th = 46f;
            tape = new float[] {dx, y + picH / 2f - th / 2f, picW, th};
            label("UNABLE TO OPERATE YET", new Color(16, 16, 16), dx, tape[1] + th * 0.2f, picW, th * 0.6f,
                    Alignment.MID, Fonts.ORBITRON_20AABOLD);
        }
        float sx = dx + picW + 20f;
        float sw = dw - picW - 20f;
        float cy = FrameCard.sheet(this, sx, y, sw, m, l.traits(), null, null);
        cy += 8f;
        heading("Price", sx, cy, sw);
        cy += 26f;
        cy += FrameCard.costIcons(this, cost, GamePlayer.INSTANCE, sx, cy, sw);
        cy += 8f;
        dx = sx;
        // 0.23.0: research first, then the drive bubble's top tier (0.14.0, FZ-31), then the frame limit.
        String bubble = locked != null ? locked : fromzero.frames.Bubble.cannotHold(m);
        // 0.22.0: the frame limit (4, research to 8).
        if (bubble == null) bubble = fromzero.frames.Frames.cannotAdd();
        boolean ok = bubble == null && cost.met(GamePlayer.INSTANCE);
        button("buy", "Buy the " + m.name, dx, cy, 260f, 32f, ok);
        if (!ok) tip(dx, cy, 260f, 32f, bubble != null ? bubble : "You don't have everything on the list.");
        showMessage();
    }

    /** The chosen frame's cells, drawn over its picture every frame. */
    private GridView preview;
    /** 0.23.0: x, y, w, h of the caution tape across a locked frame's picture, or null. */
    private float[] tape;

    @Override
    protected void drawUnder(float alpha) {
        if (preview != null) preview.drawCells(this, alpha);
        if (tape != null) cautionTape(tape[0], tape[1], tape[2], tape[3], alpha);
    }

    private void showMessage() {
        if (message != null && !message.isEmpty()) text(message, messageColor, M, height - 32f, width - 2 * M);
    }

    /** 1.0.2 (FZ-122): Escape is the Leave button. */
    @Override
    protected boolean onEscape() {
        onAction("leave");
        return true;
    }

    @Override
    protected void onAction(Object action) {
        String a = String.valueOf(action);
        if ("leave".equals(a)) {
            if (callbacks != null) callbacks.dismissDialog();
            return;
        }
        if (a.startsWith("pick:")) {
            selected = Integer.parseInt(a.substring(5));
            message = "";
        } else if ("buy".equals(a)) {
            List<Shop.Listing> list = shop.listings();
            if (selected < list.size()) {
                Shop.Listing l = list.get(selected);
                Frame f = Merchants.buy(shop, l, market);
                if (f == null) {
                    message = "You can't buy this frame.";
                    messageColor = Misc.getNegativeHighlightColor();
                } else {
                    message = "You bought the " + f.model().name + " " + f.name + ".";
                    messageColor = Misc.getPositiveHighlightColor();
                    selected = 0;
                }
            }
        }
        rebuild();
    }
}
