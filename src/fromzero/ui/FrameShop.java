package fromzero.ui;

import java.awt.Color;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CustomUIPanelPlugin;
import com.fs.starfarer.api.campaign.CustomVisualDialogDelegate;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.ui.CustomPanelAPI;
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
        title("Frames for sale on " + market.getName(), M, 12f, width - 2 * M - 140f);
        button("leave", "Leave", width - M - 120f, 12f, 120f, 30f, true);
        text("Credits: " + Misc.getDGSCredits(GamePlayer.INSTANCE.credits()) + ". Frames have no effect yet:"
                + " modules, crew and production come in later versions.", Misc.getGrayColor(), M, 46f, width - 2 * M);
        float y = 76f;

        List<Shop.Listing> list = shop.listings();
        if (list.isEmpty()) {
            float days = Catalog.get().shopRefreshDays
                    - Global.getSector().getClock().getElapsedDaysSince(shop.rolledAt);
            text("Nothing for sale right now. New frames arrive in " + Math.max(1, Math.round(days)) + " days.",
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
            text("Tier " + m.tier + " " + m.name, GOLD, M + 10f, ry + 6f, LIST_W - 20f);
            text(Misc.getDGSCredits(l.price), M + 10f, ry + 24f, LIST_W - 20f);
            text(traitNames(l.traits()), Misc.getGrayColor(), M + 10f, ry + 40f, LIST_W - 20f);
        }

        Shop.Listing l = list.get(selected);
        Catalog.Model m = Catalog.get().model(l.model);
        if (m == null) return;
        float dx = M + LIST_W + 24f;
        float dw = Math.min(680f, width - dx - M);
        Requirements cost = Merchants.cost(l);
        float below = FrameCard.sheetHeight(l.traits().size()) + 8f + 26f
                + cost.lines(GamePlayer.INSTANCE).size() * 19f + 8f + 32f + 50f;
        float picH = Math.max(80f, Math.min(300f, height - y - 10f - below));
        FrameCard.picture(this, m, dx, y, dw, picH);
        float cy = FrameCard.sheet(this, dx, y + picH + 10f, dw, m, l.traits(), null, null);
        cy += 8f;
        heading("Price", dx, cy, dw);
        cy += 26f;
        cy = FrameCard.requirements(this, cost, GamePlayer.INSTANCE, dx, cy, dw);
        cy += 8f;
        boolean ok = cost.met(GamePlayer.INSTANCE);
        button("buy", "Buy the " + m.name, dx, cy, 260f, 32f, ok);
        if (!ok) tip(dx, cy, 260f, 32f, "You are missing something on the list.");
        showMessage();
    }

    private void showMessage() {
        if (message != null && !message.isEmpty()) text(message, messageColor, M, height - 32f, width - 2 * M);
    }

    private static String traitNames(List<String> traits) {
        if (traits.isEmpty()) return "No traits";
        StringBuilder sb = new StringBuilder();
        for (String id : traits) {
            Catalog.Trait t = Catalog.get().trait(id);
            if (t == null) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(t.name);
        }
        return sb.toString();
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
                    message = "You cannot buy this one.";
                    messageColor = Misc.getNegativeHighlightColor();
                } else {
                    message = "Bought the " + f.model().name + " " + f.name
                            + ". It is on the Frames page of the From Zero tab (Manage).";
                    messageColor = Misc.getPositiveHighlightColor();
                    selected = 0;
                }
            }
        }
        rebuild();
    }
}
