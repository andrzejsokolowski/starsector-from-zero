package fromzero.ui;

import java.awt.Color;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.util.Misc;

import fromzero.Leader;
import fromzero.Settings;
import fromzero.State;
import fromzero.flotilla.Crew;
import fromzero.flotilla.Flotilla;
import fromzero.flotilla.Module;
import fromzero.flotilla.Workshop;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Frames;
import fromzero.hullmods.FleetRules;
import fromzero.req.GamePlayer;
import fromzero.req.Requirements;
import fromzero.shop.Merchants;
import fromzero.yard.Job;
import fromzero.yard.Yards;
import oddiszcommons.manage.ManagePage;

/**
 * The From Zero tab on the Manage (Y) screen. 0.5.0 (FZ-49): Fleet, Frames (your frames and orders), Modules, Crew and
 * Leader pages.
 */
public final class FromZeroPage implements ManagePage {

    public static final String TAB_NAME = "From Zero";

    enum Mode { FLEET, FRAMES, MODULES, CREW, LEADER }

    /** The page shown last, so the tab opens where the player left it. */
    private static Mode last = Mode.FLEET;
    /** The frame chosen last, shared by the Frames and Modules pages. */
    private static String lastFrame;
    /** 0.5.0: Order frames instead of Your frames on the Frames page. */
    private static boolean ordering;
    /** 0.5.0: Show hull (false) is the Frames page's default. */
    private static boolean framesPlacement;

    @Override
    public CustomPanelAPI createPanel(float width, float height) {
        Panel canvas = new Panel(width, height);
        CustomPanelAPI root = Global.getSettings().createCustom(width, height, canvas);
        try {
            canvas.attach(root);
        } catch (RuntimeException e) {
            Global.getLogger(FromZeroPage.class).error("From Zero: the page could not be drawn", e);
        }
        return root;
    }

    static final class Panel extends Canvas {
        private static final float M = 20f;
        private static final float TOP = 56f;
        private static final float LIST_W = 280f;
        private static final float GAP = 4f;
        private static final String NAME = "name";

        private Mode mode = last;
        private int framesFirst;
        Object armed;
        private String message = "";
        private Color messageColor = Misc.getTextColor();
        private int yardIndex;
        private String selectedModel;
        private int modelsFirst;
        private final ModuleBoard board = new ModuleBoard(this);
        /** The frame picture on the Frames page, for hover tooltips and its cells. */
        private GridView framesView;
        private Module framesHover;

        Panel(float width, float height) {
            super(width, height);
        }

        @Override
        protected void build() {
            String[] names = {"Fleet", "Frames (" + Frames.owned().size() + ")",
                    "Modules (" + State.get().stock().size() + ")", "Crew (" + Crew.embarked() + ")", "Leader"};
            Mode[] modes = Mode.values();
            for (int i = 0; i < modes.length; i++) {
                toggle(modes[i], names[i], M + i * 140f, 12f, 132f, 30f, mode == modes[i]);
            }
            framesView = null;
            ModuleViews.strip = null;
            if (mode == Mode.FLEET) FleetView.build(this, TOP);
            else if (mode == Mode.FRAMES) buildFrames();
            else if (mode == Mode.MODULES) board.build(TOP);
            else if (mode == Mode.CREW) ModuleViews.crewPage(this, TOP);
            else buildLeader();
            // Next to the page buttons: the bottom of the page sits under the game's own button bar.
            float mx = M + modes.length * 140f + 10f;
            if (message != null && !message.isEmpty()) text(message, messageColor, mx, 18f, width - mx - M);
        }

        void say(String text, Color color) {
            message = text;
            messageColor = color;
        }

        /** The frame shown on the Frames and Modules pages, or null when there are none. */
        Frame selectedFrameOrNull() {
            return selected();
        }

        void selectFrame(String id) {
            lastFrame = id;
        }

        /** Opens a page (the Fleet page's frame pictures open the Frames page on that frame). */
        void open(Mode m) {
            mode = m;
            last = m;
            armed = null;
            message = "";
        }

        // ---- The module search line (ModuleBoard) ----

        boolean typingSearch() {
            return isTyping(ModuleBoard.SEARCH);
        }

        String typedNow() {
            return typedText();
        }

        void startSearch(String now) {
            startTyping(ModuleBoard.SEARCH, now);
        }

        @Override
        protected void onAction(Object action) {
            boolean armable = "sell".equals(action) || "destroy".equals(action);
            if (!(action instanceof Mode) && !armable) armed = null;
            boolean naming = "rename".equals(action) || "rename_save".equals(action)
                    || "rename_cancel".equals(action);
            if (!naming && !"msearch".equals(action)) stopTyping();
            if (action instanceof Mode) {
                open((Mode) action);
            } else if (action instanceof String) {
                act((String) action);
            }
            rebuild();
        }

        private void act(String a) {
            if (board.act(a)) return;
            if ("bring_back".equals(a)) {
                Leader.bringBack();
            } else if (a.startsWith("frame:")) {
                lastFrame = a.substring(6);
                message = "";
            } else if (a.startsWith("fleetframe:")) {
                lastFrame = a.substring(11);
                ordering = false;
                open(Mode.FRAMES);
            } else if ("open_modules".equals(a)) {
                open(Mode.MODULES);
            } else if ("ftab_own".equals(a)) {
                ordering = false;
            } else if ("ftab_order".equals(a)) {
                ordering = true;
            } else if ("fplace".equals(a)) {
                framesPlacement = !framesPlacement;
            } else if ("up".equals(a)) {
                framesFirst = Math.max(0, framesFirst - 1);
            } else if ("down".equals(a)) {
                framesFirst++;
            } else if ("rename".equals(a)) {
                Frame f = selected();
                if (f != null) startTyping(NAME, f.name);
            } else if ("rename_save".equals(a)) {
                onTyped(NAME, typedText());
                stopTyping();
            } else if ("rename_cancel".equals(a)) {
                stopTyping();
            } else if ("sell".equals(a) || "destroy".equals(a)) {
                sellOrDestroy(a);
            } else if (a.startsWith("yard:")) {
                yardIndex = Integer.parseInt(a.substring(5));
            } else if (a.startsWith("model:")) {
                selectedModel = a.substring(6);
                message = "";
            } else if ("models_up".equals(a)) {
                modelsFirst = Math.max(0, modelsFirst - 1);
            } else if ("models_down".equals(a)) {
                modelsFirst++;
            } else if ("order".equals(a)) {
                order();
            } else if (a.startsWith("cancel:")) {
                cancel(a.substring(7));
            }
        }

        @Override
        protected void onTyped(Object key, String text) {
            if (ModuleBoard.SEARCH.equals(key)) {
                ModuleBoard.searched(text);
                return;
            }
            Frame f = selected();
            if (NAME.equals(key) && f != null) Frames.rename(f, text);
        }

        // ---- The mouse, keys and drawing every frame (the Modules page's dragging, the Crew page's icons) ----

        @Override
        protected boolean onPress(int button, float x, float y) {
            if (mode == Mode.MODULES) return board.onPress(button, x, y);
            if (mode == Mode.CREW) return ModuleViews.click(this, button, x, y);
            if (mode == Mode.FRAMES && !ordering && button == 0 && framesView != null
                    && framesView.moduleAt(x, y) != null) {
                // A click on the frame's modules opens them on the Modules page.
                open(Mode.MODULES);
                rebuild();
                return true;
            }
            return false;
        }

        @Override
        protected void onRelease(int button, float x, float y) {
            if (mode == Mode.MODULES) board.onRelease(button, x, y);
        }

        @Override
        protected void onMouse(float x, float y) {
            if (mode == Mode.MODULES) board.onMouse(x, y);
            else framesHover = framesView == null || ordering ? null : framesView.moduleAt(x, y);
        }

        @Override
        protected boolean onKey(int key) {
            return mode == Mode.MODULES && board.onKey(key);
        }

        @Override
        protected void drawUnder(float alpha) {
            if (mode == Mode.MODULES) {
                board.drawUnder(alpha);
            } else if (mode == Mode.CREW) {
                ModuleViews.drawStrip(this, alpha);
            } else if (mode == Mode.FLEET) {
                FleetView.draw(this, alpha);
            } else if (framesView != null) {
                if (framesPlacement) framesView.drawCells(this, alpha);
                framesView.drawModules(this, alpha, null);
                if (framesHover != null) framesView.highlight(this, framesHover, alpha);
            }
        }

        @Override
        protected void drawOver(float alpha) {
            if (mode == Mode.MODULES) board.drawOver(alpha);
        }

        @Override
        protected Object hoverKey(float x, float y) {
            if (mode == Mode.MODULES) return board.hoverKey(x, y);
            if (mode == Mode.FRAMES && framesHover != null) return "f:" + framesHover.id;
            return null;
        }

        @Override
        protected String[] hoverTip(Object key) {
            if (mode == Mode.MODULES) return board.hoverTip(key);
            Module m = framesHover;
            Frame f = selected();
            if (m == null || m.type() == null || f == null) return null;
            return new String[] {m.type().name, Canvas.green(ModuleBoard.effectLine(m.type(),
                    Flotilla.effect(f, m, Frames.owned()))), "Click to open the Modules page."};
        }

        @Override
        protected boolean onScroll(int dir, float x, float y) {
            if (mode == Mode.MODULES) return board.onScroll(dir, x, y);
            if (x > M + LIST_W || y < TOP) return false;
            if (mode == Mode.FRAMES && !ordering) framesFirst = Math.max(0, framesFirst - dir);
            else if (mode == Mode.FRAMES) modelsFirst = Math.max(0, modelsFirst - dir);
            else return false;
            rebuild();
            return true;
        }

        // ---- Leader ----

        private void buildLeader() {
            float cardW = Math.min(width - 2 * M, 620f);
            float y = TOP + 4f;
            box(M, y, cardW, 220f);

            FleetMemberAPI member = Leader.inFleet();
            State state = State.get();
            ShipVariantAPI variant = member != null ? member.getVariant() : state.getLeaderSnapshot();
            if (variant == null) variant = Global.getSettings().getVariant(Leader.START_VARIANT);
            ShipHullSpecAPI hull = variant.getHullSpec();
            String name = member != null ? member.getShipName() : state.getLeaderName();

            SpriteAPI s = Global.getSettings().getSprite(hull.getSpriteName());
            picture(s, M + 20f, y + 20f, 150f, 180f);

            float x = M + 190f;
            float w = cardW - 190f - 20f;
            label(name == null ? hull.getHullName() : name, GOLD, x, y + 18f, w, 24f, Alignment.LMID,
                    Fonts.INSIGNIA_LARGE);
            text(hull.getHullName() + ", tier " + tier(hull), x, y + 48f, w);

            Leader.Where where = Leader.where();
            if (where == Leader.Where.FLEET) {
                text("In your fleet", Misc.getPositiveHighlightColor(), x, y + 76f, w);
            } else if (where == Leader.Where.STORAGE) {
                MarketAPI at = Leader.inStorage();
                text("In storage at " + (at == null ? "a market" : at.getName()), x, y + 76f, w);
            } else {
                text("Not in your fleet", Misc.getNegativeHighlightColor(), x, y + 76f, w);
                float fee = Leader.fee();
                MarketAPI dock = Leader.dock();
                boolean rich = Leader.credits() >= fee;
                button("bring_back", "Bring it back: " + Misc.getDGSCredits(fee), x, y + 112f, 260f, 32f,
                        dock != null && rich);
                if (dock == null) {
                    tip(x, y + 112f, 260f, 32f, "Dock at a market with a spaceport or station.");
                } else if (!rich) {
                    tip(x, y + 112f, 260f, 32f, "You have " + Misc.getDGSCredits(Leader.credits()) + ".");
                }
            }
        }

        /** The number after "_t" in the hull id, such as 0 for fz_leader_t0. */
        private static String tier(ShipHullSpecAPI hull) {
            String id = hull.getBaseHullId() != null ? hull.getBaseHullId() : hull.getHullId();
            int at = id.lastIndexOf("_t");
            return at < 0 ? "0" : id.substring(at + 2);
        }

        // ---- Frames ----

        private Frame selected() {
            Frame f = Frames.find(lastFrame);
            if (f == null && !Frames.owned().isEmpty()) f = Frames.owned().get(0);
            if (f != null) lastFrame = f.id;
            return f;
        }

        private void buildFrames() {
            float y = TOP;
            float half = LIST_W / 2f - 2f;
            toggle("ftab_own", "Your frames (" + Frames.owned().size() + ")", M, y, half, 30f, !ordering);
            toggle("ftab_order", "Order frames", M + half + 4f, y, half, 30f, ordering);
            y += 40f;
            if (ordering) buildOrders(y);
            else buildOwn(y);
        }

        private void buildOwn(float y) {
            List<Frame> frames = Frames.owned();
            if (frames.isEmpty()) {
                text("You have no frames.", Misc.getGrayColor(), M, y, LIST_W);
                return;
            }
            Frame sel = selected();
            float bottom = height - 60f;

            float rowH = 50f;
            int fit = Math.max(1, (int) ((bottom - y - 30f) / (rowH + GAP)));
            framesFirst = Math.max(0, Math.min(framesFirst, frames.size() - fit));
            for (int i = framesFirst; i < frames.size() && i < framesFirst + fit; i++) {
                Frame f = frames.get(i);
                float ry = y + (i - framesFirst) * (rowH + GAP);
                toggle("frame:" + f.id, "", M, ry, LIST_W, rowH, f == sel);
                Catalog.Model m = f.model();
                text(f.name, GOLD, M + 10f, ry + 6f, LIST_W - 20f);
                text(m == null ? f.model : "Tier " + m.tier + " " + m.name, Misc.getGrayColor(), M + 10f, ry + 26f,
                        LIST_W - 20f);
            }
            if (frames.size() > fit) {
                float by = y + fit * (rowH + GAP);
                button("up", "Up", M, by, LIST_W / 2f - 2f, 26f, framesFirst > 0);
                button("down", "Down", M + LIST_W / 2f + 2f, by, LIST_W / 2f - 2f, 26f,
                        framesFirst + fit < frames.size());
            }

            Catalog.Model m = sel.model();
            if (m == null) return;
            float dx = M + LIST_W + 24f;
            float available = width - dx - M;
            // The frame in the middle, big; its sheet on the right.
            float sheetW = Math.min(380f, Math.max(300f, available * 0.36f));
            float picW = available - sheetW - 24f;
            float picTop = TOP + 40f;
            framesView = GridView.at(sel, dx, picTop, picW, bottom - picTop);
            if (framesView != null) framesView.addPicture(this);
            button("fplace", framesPlacement ? "Show hull" : "Show placement", dx + picW - 140f, TOP, 140f, 30f, true);

            float sx = dx + picW + 24f;
            float sy = TOP;
            if (isTyping(NAME)) {
                box(sx, sy, sheetW - 190f, 28f, ROW, GOLD);
                text(typedText() + "_", sx + 8f, sy + 5f, sheetW - 200f);
                button("rename_save", "Save", sx + sheetW - 180f, sy, 84f, 28f, true);
                button("rename_cancel", "Cancel", sx + sheetW - 90f, sy, 84f, 28f, true);
            } else {
                heading(sel.name, sx, sy + 3f, sheetW - 100f);
                button("rename", "Rename", sx + sheetW - 90f, sy, 84f, 28f, true);
            }
            sy += 40f;
            sy = FrameCard.sheet(this, sx, sy, sheetW, m, sel.traits(), sel.steps(), sel);
            sy += 8f;
            button("open_modules", "Modules", sx, sy, sheetW, 32f, true);
            sy += 42f;

            MarketAPI dock = Leader.dock();
            boolean merchantHere = dock != null && Merchants.shopAt(dock) != null;
            String sellCap = "sell".equals(armed) ? "Click again to sell"
                    : "Sell: " + Misc.getDGSCredits(Frames.sellValue(sel));
            String modulesLine = sel.modules().isEmpty() ? "" : "Its modules go to Your modules.";
            float bw = (sheetW - 10f) / 2f;
            button("sell", sellCap, sx, sy, bw, 30f, merchantHere);
            if (!merchantHere) tip(sx, sy, bw, 30f, "Dock at a market with a frame merchant to sell.");
            else if (!modulesLine.isEmpty()) tip(sx, sy, bw, 30f, modulesLine);
            String destroyCap = "destroy".equals(armed) ? "Click again to destroy" : "Destroy";
            button("destroy", destroyCap, sx + bw + 10f, sy, bw, 30f, true);
            if (!modulesLine.isEmpty()) tip(sx + bw + 10f, sy, bw, 30f, modulesLine);
        }

        private void sellOrDestroy(String what) {
            Frame f = selected();
            if (f == null) return;
            if (!what.equals(armed)) {
                armed = what;
                return;
            }
            armed = null;
            if ("sell".equals(what)) {
                MarketAPI dock = Leader.dock();
                if (dock == null || Merchants.shopAt(dock) == null) return;
                float v = Frames.sellValue(f);
                Frames.remove(f, v);
                say("Sold " + f.name + " for " + Misc.getDGSCredits(v) + ".", Misc.getPositiveHighlightColor());
            } else {
                Frames.remove(f, 0f);
                say("Destroyed " + f.name + ".", Misc.getHighlightColor());
            }
            lastFrame = null;
            // Its modules went to the stock: the fleet's space follows at once.
            Workshop.refreshFleet();
        }

        // ---- Order frames (0.5.0: the Yard, merged into the Frames page) ----

        private Catalog.Model selectedModel(List<Catalog.Model> models) {
            Catalog.Model m = selectedModel == null ? null : Catalog.get().model(selectedModel);
            if ((m == null || !models.contains(m)) && !models.isEmpty()) m = models.get(0);
            selectedModel = m == null ? null : m.id;
            return m;
        }

        private MarketAPI yard(List<MarketAPI> yards) {
            if (yards.isEmpty()) return null;
            yardIndex = Math.max(0, Math.min(yardIndex, yards.size() - 1));
            return yards.get(yardIndex);
        }

        private void buildOrders(float y) {
            float bottom = height - 60f;
            List<MarketAPI> yards = Yards.yards();
            MarketAPI yard = yard(yards);
            for (int i = 0; i < yards.size() && i < 4; i++) {
                MarketAPI m = yards.get(i);
                toggle("yard:" + i, m.getName(), M, y, LIST_W, 28f, i == yardIndex);
                Catalog.YardBonus b = Yards.bonus(m);
                String head = m.getName() + ": up to tier " + Yards.maxTier(m) + ".";
                if (b == null) {
                    tip(M, y, LIST_W, 28f, head);
                } else {
                    tip(M, y, LIST_W, 28f, head, Canvas.green("Every grade +" + b.grades) + (b.goodTraits > 0 ? ", "
                            + Canvas.green(b.goodTraits + " good trait" + (b.goodTraits > 1 ? "s" : "")) : "") + ".");
                }
                y += 32f;
            }
            if (yard == null) text("No colony of yours has Heavy Industry.", Misc.getGrayColor(), M, y, LIST_W);
            y += 10f;

            List<Catalog.Model> models = Yards.orderable();
            Catalog.Model sel = selectedModel(models);
            float rowH = 34f;
            int fit = Math.max(1, (int) ((bottom - y - 30f) / (rowH + GAP)));
            modelsFirst = Math.max(0, Math.min(modelsFirst, models.size() - fit));
            for (int i = modelsFirst; i < models.size() && i < modelsFirst + fit; i++) {
                Catalog.Model m = models.get(i);
                float ry = y + (i - modelsFirst) * (rowH + GAP);
                toggle("model:" + m.id, "", M, ry, LIST_W, rowH, m == sel);
                boolean ok = yard != null && Yards.maxTier(yard) >= m.tier;
                text("Tier " + m.tier + "   " + m.name, ok ? Misc.getTextColor() : Misc.getGrayColor(), M + 10f, ry + 8f,
                        LIST_W - 20f);
            }
            if (models.size() > fit) {
                float by = y + fit * (rowH + GAP);
                button("models_up", "Up", M, by, LIST_W / 2f - 2f, 26f, modelsFirst > 0);
                button("models_down", "Down", M + LIST_W / 2f + 2f, by, LIST_W / 2f - 2f, 26f,
                        modelsFirst + fit < models.size());
            }
            if (sel == null) return;

            // The model: its picture in the middle, its sheet, cost and Order on the right, then the orders.
            float dx = M + LIST_W + 24f;
            float available = width - dx - M;
            float sheetW = Math.min(380f, Math.max(300f, available * 0.36f));
            float picW = available - sheetW - 24f;
            Frame shown = new Frame();
            shown.model = sel.id;
            framesView = GridView.at(shown, dx, TOP + 40f, picW, bottom - TOP - 40f);
            if (framesView != null) framesView.addPicture(this);
            button("fplace", framesPlacement ? "Show hull" : "Show placement", dx + picW - 140f, TOP, 140f, 30f, true);

            float sx = dx + picW + 24f;
            float sy = TOP;
            heading(sel.name, sx, sy + 3f, sheetW);
            sy += 40f;
            Catalog.YardBonus b = Yards.bonus(yard);
            java.util.Map<String, Integer> steps = null;
            if (b != null && b.grades != 0) {
                steps = new java.util.HashMap<>();
                for (String p : Catalog.get().properties.keySet()) steps.put(p, b.grades);
            }
            sy = FrameCard.sheet(this, sx, sy, sheetW, sel, null, steps, null);
            if (b != null && b.goodTraits > 0) {
                marked(Canvas.green("+" + b.goodTraits + " good trait" + (b.goodTraits > 1 ? "s" : "")),
                        Misc.getTextColor(), sx, sy, sheetW);
                sy += 22f;
            }
            Requirements cost = Yards.orderCost(sel);
            sy += FrameCard.costIcons(this, cost, GamePlayer.INSTANCE, sx, sy, sheetW) + 4f;
            String why = Yards.cannotOrder(sel, yard);
            button("order", "Order: " + Catalog.get().tier(sel.tier).days + " days", sx, sy, sheetW, 30f, why == null);
            if (why != null) tip(sx, sy, sheetW, 30f, why);
            sy += 42f;

            List<Job> jobs = State.get().jobs();
            if (jobs.isEmpty()) return;
            heading("Orders", sx, sy, sheetW);
            sy += 28f;
            for (Job j : jobs) {
                if (!j.isOrder() || sy + 46f > bottom) continue;
                box(sx, sy, sheetW, 42f, ROW, CARD_EDGE);
                text(Yards.describe(j), sx + 8f, sy + 3f, sheetW - 100f);
                String status = Yards.working(j) ? "Day " + j.done + " of " + j.days
                        : "Waiting, done in " + Yards.daysLeft(j) + " days";
                text(status, Misc.getGrayColor(), sx + 8f, sy + 21f, sheetW - 100f);
                if (j.done == 0) {
                    button("cancel:" + j.id, "Cancel", sx + sheetW - 88f, sy + 7f, 80f, 28f, true);
                    tip(sx + sheetW - 88f, sy + 7f, 80f, 28f, "Everything paid comes back.");
                }
                sy += 46f;
            }
        }

        private void order() {
            List<MarketAPI> yards = Yards.yards();
            MarketAPI yard = yard(yards);
            Catalog.Model m = selectedModel(Yards.orderable());
            if (m == null) return;
            Job j = Yards.order(m, yard);
            if (j == null) {
                say("The order could not be placed.", Misc.getNegativeHighlightColor());
                return;
            }
            say("Ordered a " + m.name + " at " + yard.getName() + ".", Misc.getPositiveHighlightColor());
        }

        private void cancel(String jobId) {
            for (Job j : State.get().jobs()) {
                if (j.id.equals(jobId)) {
                    if (Yards.cancel(j)) say("Cancelled. Everything paid is back.", Misc.getPositiveHighlightColor());
                    return;
                }
            }
        }
    }
}
