package fromzero.ui;

import java.util.function.Consumer;

import com.fs.starfarer.api.campaign.CustomUIPanelPlugin;
import com.fs.starfarer.api.campaign.CustomVisualDialogDelegate;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.util.Misc;

import fromzero.flotilla.Module;
import fromzero.frames.Catalog;
import fromzero.frames.Derelicts;
import fromzero.frames.Frame;
import fromzero.req.GamePlayer;

/** 0.26.0 (FZ-105): one derelict frame: its picture, its grades with the damage, and what can be done with it. */
public final class DerelictScreen extends Canvas implements CustomVisualDialogDelegate {

    public enum Result { NONE, RUNNING, STRIPPED }

    private static final float M = 16f;

    private final Frame frame;
    private final Consumer<Result> done;
    private Result result = Result.NONE;
    private DialogCallbacks callbacks;
    private GridView view;

    public DerelictScreen(Frame frame, Consumer<Result> done) {
        super(Math.min(1000f, FrameShop.screenW()), Math.min(700f, FrameShop.screenH()));
        this.frame = frame;
        this.done = done;
    }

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
        done.accept(result);
    }

    @Override
    protected void drawBackground(float alpha) {
        quad(0f, 0f, width, height, BG, alpha);
        frame(0f, 0f, width, height, GOLD, alpha * 0.5f);
    }

    @Override
    protected void drawUnder(float alpha) {
        if (view == null) return;
        view.drawCells(this, alpha);
        view.drawBare(this, alpha);
    }

    @Override
    protected void build() {
        Catalog.Model m = frame.model();
        view = null;
        title("Derelict " + m.name, M, 12f, width - 2 * M - 140f);
        button("leave", "Leave", width - M - 120f, 12f, 120f, 30f, true);
        float top = 60f;
        float picW = width * 0.46f;
        float picH = height - top - M;
        box(M, top, picW, picH);
        view = GridView.at(frame, M + 8f, top + 8f, picW - 16f, picH - 16f);
        if (view != null) view.addPicture(this);

        float x = M + picW + 24f;
        float w = width - x - M;
        float y = FrameCard.sheet(this, x, top, w, m, frame.traits(), null, frame);
        for (Module aboard : frame.modules()) {
            if (aboard.type() == null) continue;
            highlighted("Aboard: " + aboard.type().name, Misc.getGrayColor(), GOLD, x, y, w, aboard.type().name);
            tip(x, y, w, 20f, ModuleBoard.itemLines(aboard.type()).toArray(new String[0]));
            y += 20f;
        }
        y += 10f;
        heading("Get it running", x, y, w);
        y += 26f;
        y += FrameCard.costIcons(this, Derelicts.runCost(frame), GamePlayer.INSTANCE, x, y, w);
        y += 6f;
        fromzero.research.ResearchDefs.Node node = fromzero.shop.Merchants.locked(m) == null ? null
                : fromzero.research.Research.frameNode(m.id);
        text("It joins your fleet with the damage above. Repair it on the Frames page"
                + (node == null ? "." : " once you have researched " + node.name + "."), Misc.getGrayColor(), x, y, w);
        y += 40f;
        String no = Derelicts.cannotRun(frame);
        button("run", "Get it running", x, y, 220f, 32f, no == null);
        if (no != null) tip(x, y, 220f, 32f, no);
        y += 52f;
        heading("Strip it for parts", x, y, w);
        y += 26f;
        y += FrameCard.costIcons(this, Derelicts.materials(m, Catalog.get().derelictStrip, false), null, x, y, w);
        y += 6f;
        button("strip", "Strip it", x, y, 220f, 32f, true);
    }

    @Override
    protected void onAction(Object action) {
        if ("run".equals(action)) {
            if (!Derelicts.run(frame)) {
                rebuild();
                return;
            }
            result = Result.RUNNING;
        } else if ("strip".equals(action)) {
            result = Result.STRIPPED;
        } else if (!"leave".equals(action)) {
            return;
        }
        if (callbacks != null) callbacks.dismissDialog();
    }
}
