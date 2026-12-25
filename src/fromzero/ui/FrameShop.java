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

import fromzero.flotilla.Modules;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.req.GamePlayer;
import fromzero.req.Requirements;
import fromzero.shop.Merchants;
import fromzero.shop.Shop;

/**
 * The frame merchant's screen: what is for sale on the left, the chosen one large on the right. 1.2.0 (FZ-125): two tabs,
 * frames and modules.
 */
public final class FrameShop extends Canvas implements CustomVisualDialogDelegate {

    private static final float M = 16f;
    private static final float LIST_W = 300f;
    private static final float ROW_H = 62f;

    private final MarketAPI market;
    private final Shop shop;
    private DialogCallbacks callbacks;
    private int selected;
    /** 1.2.0 (FZ-125): the modules' tab is open, and the module chosen there. */
    private boolean modules;
    private int selectedModule;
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
        shown = null;
        title((modules ? "Modules" : "Frames") + " for sale on " + market.getName(), M, 12f, width - 2 * M - 140f);
        button("leave", "Leave", width - M - 120f, 12f, 120f, 30f, true);
        text("Credits: " + Misc.getDGSCredits(GamePlayer.INSTANCE.credits()), Misc.getGrayColor(), M, 46f,
                width - 2 * M);
        float tabW = (LIST_W - 4f) / 2f;
        toggle("tab:frames", "Frames (" + shop.listings().size() + ")", M, 70f, tabW, 30f, !modules);
        toggle("tab:modules", "Modules (" + shop.modules().size() + ")", M + tabW + 4f, 70f, tabW, 30f, modules);
        float y = 110f;
        if (modules) {
            buildModules(y);
            showMessage();
            return;
        }

        List<Shop.Listing> list = shop.listings();
        if (list.isEmpty()) {
            text("There are no frames for sale right now. New ones will arrive in " + refreshDays() + " days.",
                    M, y, width - 2 * M);
            showMessage();
            return;
        }
        selected = Math.max(0, Math.min(selected, list.size() - 1));
        // 1.5.0 (FZ-128): up to 12 frames; on a low screen the rows are two lines high, not three.
        float rowH = Math.min(ROW_H, (height - y - 40f) / list.size() - 4f);
        boolean low = rowH < 58f;
        float top = low ? Math.max(2f, (rowH - 36f) / 2f) : 6f;
        float icon = low ? 18f : 24f;
        for (int i = 0; i < list.size(); i++) {
            Shop.Listing l = list.get(i);
            Catalog.Model m = Catalog.get().model(l.model);
            if (m == null) continue;
            float ry = y + i * (rowH + 4f);
            toggle("pick:" + i, "", M, ry, LIST_W, rowH, i == selected);
            text("Tier " + fromzero.frames.Catalog.tierName(m) + " " + m.name, GOLD, M + 10f, ry + top, LIST_W - 20f);
            text(Misc.getDGSCredits(l.price), M + 10f, ry + top + 18f, LIST_W - 20f);
            // 0.9.2 (FZ-60): the traits as icons, like Landlordsector's homes; their names on hover.
            float tx = M + LIST_W - 10f;
            int shown = 0;
            for (int k = l.traits().size() - 1; k >= 0; k--) {
                Catalog.Trait t = Catalog.get().trait(l.traits().get(k));
                if (t == null) continue;
                tx -= icon + 2f;
                FrameCard.traitIcon(this, t, tx, low ? ry + top - 1f : ry + 22f, icon);
                shown++;
            }
            // 0.23.0: frames your research does not cover yet are listed, taped off.
            if (Merchants.locked(m) != null) {
                float lx = low ? M + 120f : M + 10f;
                text("Unable to operate yet", new Color(242, 196, 24), lx, low ? ry + top + 18f : ry + 40f, M + LIST_W - 10f - lx);
            } else if (shown == 0 && !low) {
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

    /** Days until the merchant has new frames and modules. */
    private int refreshDays() {
        return Math.max(1, Math.round(Catalog.get().shopRefreshDays
                - Global.getSector().getClock().getElapsedDaysSince(shop.rolledAt)));
    }

    /** 1.2.0 (FZ-125): the modules for sale, and the chosen one with what it does and its price. */
    private void buildModules(float y) {
        List<Shop.ModuleListing> list = shop.modules();
        if (list.isEmpty()) {
            text("There are no modules for sale right now. New ones will arrive in " + refreshDays() + " days.", M, y,
                    width - 2 * M);
            return;
        }
        selectedModule = Math.max(0, Math.min(selectedModule, list.size() - 1));
        float rowH = Math.min(ROW_H, (height - y - 40f) / list.size() - 4f);
        for (int i = 0; i < list.size(); i++) {
            Shop.ModuleListing l = list.get(i);
            Modules.Type t = l.type();
            if (t == null) continue;
            float ry = y + i * (rowH + 4f);
            toggle("pickm:" + i, "", M, ry, LIST_W, rowH, i == selectedModule);
            float pic = rowH - 10f;
            picture(GridView.art(t), M + 8f, ry + 5f, pic, pic);
            float tx = M + 16f + ROW_H - 10f;
            float tw = LIST_W - (tx - M) - 10f;
            float ty = ry + (rowH - 38f) / 2f;
            text(t.name, GOLD, tx, ty, tw);
            text(Misc.getDGSCredits(l.price), tx, ty + 19f, tw);
        }

        Shop.ModuleListing l = list.get(selectedModule);
        Modules.Type t = l.type();
        if (t == null) return;
        Modules mods = Modules.get();
        float dx = M + LIST_W + 24f;
        float dw = Math.min(760f, width - dx - M);
        float picW = dw * 0.4f;
        float cell = (float) Math.floor(Math.min(80f, Math.min(picW / t.w, Math.min(420f, height - y - 60f) / t.h)));
        shown = l;
        shownAt = new float[] {dx + (picW - t.w * cell) / 2f, y, cell};

        float x = dx + picW + 20f;
        float w = dw - picW - 20f;
        float cy = y;
        text(t.name, GOLD, x, cy, w);
        cy += 19f;
        Modules.Category cat = mods.category(mods.categoryOf(t));
        text("Size " + Modules.sizeName(t.size) + (cat == null ? "" : ", " + cat.name), Misc.getGrayColor(), x, cy, w);
        cy += 26f;
        cy = FrameCard.statLine(this, ModuleBoard.effectIcon(t), green(ModuleBoard.effectLine(t, t.amount)), x, cy, w);
        for (String[] line : ModuleBoard.produceLines(t, 1f)) {
            cy = FrameCard.statLine(this, line[0], line[1], x, cy, w);
        }
        cy = FrameCard.statLine(this, FrameCard.WEIGHT_ICON, "Weight " + red(FrameCard.num(t.weight)), x, cy, w);
        if (t.crew > 0) cy = FrameCard.statLine(this, FrameCard.EMBARKED_ICON, ModuleBoard.crewLine(t), x, cy, w);
        cy += 8f;
        List<Modules.Synergy> syn = ModuleBoard.synergiesOf(t);
        if (!syn.isEmpty()) {
            heading("Synergies", x, cy, w);
            cy += 26f;
            for (Modules.Synergy s : syn) {
                com.fs.starfarer.api.ui.LabelAPI line = marked(ModuleBoard.synergyLine(s, true), Misc.getTextColor(), x, cy, w);
                cy += Math.max(18f, line.autoSizeToWidth(w).getHeight() + 2f);
            }
            cy += 8f;
        }
        heading("Price", x, cy, w);
        cy += 26f;
        Requirements cost = Merchants.cost(l);
        cy += FrameCard.costIcons(this, cost, GamePlayer.INSTANCE, x, cy, w);
        cy += 8f;
        boolean ok = cost.met(GamePlayer.INSTANCE);
        button("buym", "Buy the " + t.name, x, cy, 260f, 32f, ok);
        if (!ok) tip(x, cy, 260f, 32f, "You don't have enough credits.");
    }

    /** 1.2.0 (FZ-125): the chosen module and where its picture goes: x, y, cell. */
    private Shop.ModuleListing shown;
    private float[] shownAt;

    /** The chosen frame's cells, drawn over its picture every frame. */
    private GridView preview;
    /** 0.23.0: x, y, w, h of the caution tape across a locked frame's picture, or null. */
    private float[] tape;

    @Override
    protected void drawUnder(float alpha) {
        if (shown != null && shown.type() != null) {
            Modules.Type t = shown.type();
            GridView.drawModule(this, t, 0, shownAt[0], shownAt[1], shownAt[2], shownAt[2], alpha, null);
            for (int[] c : t.cells(0)) {
                frame(shownAt[0] + c[0] * shownAt[2], shownAt[1] + c[1] * shownAt[2], shownAt[2], shownAt[2], GridView.CELL_EDGE,
                        alpha);
            }
        }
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
        } else if (a.startsWith("tab:")) {
            modules = "tab:modules".equals(a);
            message = "";
        } else if (a.startsWith("pickm:")) {
            selectedModule = Integer.parseInt(a.substring(6));
            message = "";
        } else if ("buym".equals(a)) {
            List<Shop.ModuleListing> list = shop.modules();
            if (selectedModule < list.size()) {
                Shop.ModuleListing l = list.get(selectedModule);
                boolean got = Merchants.buy(shop, l) != null;
                message = got ? "You bought the " + l.type().name + ". It's in Your modules now." : "You can't buy this module.";
                messageColor = got ? Misc.getPositiveHighlightColor() : Misc.getNegativeHighlightColor();
            }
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
