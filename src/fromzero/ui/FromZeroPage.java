package fromzero.ui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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
import fromzero.State;
import fromzero.flotilla.Crew;
import fromzero.flotilla.Module;
import fromzero.flotilla.Workshop;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Frames;
import fromzero.req.GamePlayer;
import fromzero.req.Requirements;
import fromzero.shop.Merchants;
import fromzero.yard.Job;
import fromzero.yard.Yards;
import oddiszcommons.manage.ManagePage;

/** The From Zero tab on the Manage (Y) screen: Leader, Frames, Modules, Crew and Yard pages. */
public final class FromZeroPage implements ManagePage {

    public static final String TAB_NAME = "From Zero";

    enum Mode { LEADER, FRAMES, MODULES, CREW, YARD }

    /** The page shown last, so the tab opens where the player left it. */
    private static Mode last = Mode.LEADER;
    /** The frame chosen last, shared by the Frames and Modules pages. */
    private static String lastFrame;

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
        /** The frame picture on the Frames page, for hover tooltips and the click to the Modules page. */
        private GridView framesView;
        private Module framesHover;

        Panel(float width, float height) {
            super(width, height);
        }

        @Override
        protected void build() {
            String[] names = {"Leader", "Frames (" + Frames.owned().size() + ")",
                    "Modules (" + State.get().stock().size() + ")", "Crew (" + Crew.embarked() + ")", "Yard"};
            Mode[] modes = Mode.values();
            for (int i = 0; i < modes.length; i++) {
                toggle(modes[i], names[i], M + i * 140f, 12f, 132f, 30f, mode == modes[i]);
            }
            framesView = null;
            ModuleViews.strip = null;
            if (mode == Mode.LEADER) buildLeader();
            else if (mode == Mode.FRAMES) buildFrames();
            else if (mode == Mode.MODULES) board.build(TOP);
            else if (mode == Mode.CREW) ModuleViews.crewPage(this, TOP);
            else buildYard();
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

        @Override
        protected void onAction(Object action) {
            boolean armable = "sell".equals(action) || "scrap".equals(action);
            if (!(action instanceof Mode) && !armable) armed = null;
            boolean naming = "rename".equals(action) || "rename_save".equals(action)
                    || "rename_cancel".equals(action);
            if (!naming) stopTyping();
            if (action instanceof Mode) {
                mode = (Mode) action;
                last = mode;
                armed = null;
                message = "";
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
            } else if (a.startsWith("improve:")) {
                improve(a.substring(8));
            } else if ("sell".equals(a) || "scrap".equals(a)) {
                sellOrScrap(a);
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
            Frame f = selected();
            if (NAME.equals(key) && f != null) Frames.rename(f, text);
        }

        // ---- The mouse, keys and drawing every frame (the Modules page's dragging, the Crew page's icons) ----

        @Override
        protected boolean onPress(int button, float x, float y) {
            if (mode == Mode.MODULES) return board.onPress(button, x, y);
            if (mode == Mode.CREW) return ModuleViews.click(this, button, x, y);
            if (mode == Mode.FRAMES && button == 0 && framesView != null && framesView.moduleAt(x, y) != null) {
                // A click on the frame's modules opens them on the Modules page.
                mode = Mode.MODULES;
                last = mode;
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
            else framesHover = framesView == null ? null : framesView.moduleAt(x, y);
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
            } else if (framesView != null) {
                framesView.drawCells(this, alpha);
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
            if (framesHover != null) return "f:" + framesHover.id;
            return null;
        }

        @Override
        protected String[] hoverTip(Object key) {
            if (mode == Mode.MODULES) return board.hoverTip(key);
            Module m = framesHover;
            Frame f = selected();
            if (m == null || m.type() == null || f == null) return null;
            return new String[] {m.type().name + ": " + ModuleBoard.effectLine(m.type(),
                    fromzero.flotilla.Flotilla.effect(f, m, Frames.owned())) + ".", "Click to open the Modules page."};
        }

        @Override
        protected boolean onScroll(int dir, float x, float y) {
            if (mode == Mode.MODULES) return board.onScroll(dir, x, y);
            if (x > M + LIST_W || y < TOP) return false;
            if (mode == Mode.FRAMES) framesFirst = Math.max(0, framesFirst - dir);
            else if (mode == Mode.YARD) modelsFirst = Math.max(0, modelsFirst - dir);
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
            List<Frame> frames = Frames.owned();
            if (frames.isEmpty()) {
                text("You have no frames.", M, y, width - 2 * M);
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
                String line = m == null ? f.model : "Tier " + m.tier + " " + m.name;
                if (Frames.busy(f)) line += ", frame-wrights at work";
                text(line, Misc.getGrayColor(), M + 10f, ry + 26f, LIST_W - 20f);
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
            // The frame on the left of the detail, big; its sheet on the right.
            float sheetW = Math.min(440f, Math.max(330f, available * 0.42f));
            float picW = available - sheetW - 24f;
            float picTop = y;
            float cell = GridView.fitCell(m, picW, bottom - picTop);
            cell = (float) Math.floor(Math.min(cell, 44f));
            framesView = GridView.at(sel, dx, picTop, picW, cell);
            if (framesView != null) framesView.addPicture(this);

            float sx = dx + picW + 24f;
            float sy = y;
            if (isTyping(NAME)) {
                box(sx, sy, sheetW - 190f, 28f, ROW, GOLD);
                text(typedText() + "_", sx + 8f, sy + 5f, sheetW - 200f);
                button("rename_save", "Save", sx + sheetW - 180f, sy, 84f, 28f, true);
                button("rename_cancel", "Cancel", sx + sheetW - 90f, sy, 84f, 28f, true);
            } else {
                heading(sel.name, sx, sy + 3f, sheetW - 100f);
                button("rename", "Rename", sx + sheetW - 90f, sy, 84f, 28f, true);
            }
            sy += 34f;
            if (sel.origin != null) {
                String paid = sel.paid > 0 ? " for " + Misc.getDGSCredits(sel.paid) : "";
                text(sel.origin + paid + ".", Misc.getGrayColor(), sx, sy, sheetW);
                sy += 22f;
            }

            final Frame frame = sel;
            final GamePlayer player = GamePlayer.INSTANCE;
            final int crews = State.get().getCrews();
            final boolean busy = Frames.busy(sel);
            sy = FrameCard.sheet(this, sx, sy, sheetW, m, sel.traits(), sel.steps(), sel, (prop, bx, by, bw) -> {
                int g = frame.grade(prop);
                Catalog.Property p = Catalog.get().properties.get(prop);
                if (g >= Catalog.MAX_GRADE) {
                    button("improve:" + prop, "Top", bx, by, bw, 22f, false);
                    return;
                }
                if (busy) {
                    button("improve:" + prop, "Improve", bx, by, bw, 22f, false);
                    tip(bx, by, bw, 22f, "The frame-wrights already have work queued on this frame.");
                    return;
                }
                Requirements cost = Yards.improveCost(frame, prop);
                boolean ok = crews > 0 && cost.met(player);
                button("improve:" + prop, "Improve", bx, by, bw, 22f, ok);
                String days = "Takes " + Yards.improveDays(frame) + " days once a crew starts.";
                String head = "Raise " + p.name.toLowerCase() + " to " + Catalog.grade(g + 1) + ".";
                String crewLine = crews > 0 ? "Frame-wright crews: " + crews + "."
                        : "You have no frame-wright crews (Yard page: where to hire them).";
                String[] cost2 = FrameCard.tipLines(cost, player, days, crewLine);
                String[] lines = new String[cost2.length + 1];
                lines[0] = head;
                System.arraycopy(cost2, 0, lines, 1, cost2.length);
                tip(bx, by, bw, 22f, lines);
            });

            sy += 10f;
            MarketAPI dock = Leader.dock();
            boolean merchantHere = dock != null && Merchants.shopAt(dock) != null;
            String sellCap = "sell".equals(armed) ? "Click again to sell"
                    : "Sell: " + Misc.getDGSCredits(Frames.sellValue(sel));
            String busyLine = "Work is queued on this frame: wait for it or cancel it.";
            String modulesLine = sel.modules().isEmpty() ? "" : " Its modules go to Your modules.";
            float bw = (sheetW - 10f) / 2f;
            button("sell", sellCap, sx, sy, bw, 30f, merchantHere && !busy);
            if (busy) tip(sx, sy, bw, 30f, busyLine);
            else if (!merchantHere) tip(sx, sy, bw, 30f, "Dock at a market with a frame merchant to sell.");
            else if (!modulesLine.isEmpty()) tip(sx, sy, bw, 30f, modulesLine.trim());
            String scrapCap = "scrap".equals(armed) ? "Click again to scrap"
                    : "Scrap: " + Misc.getDGSCredits(Frames.scrapValue(sel));
            button("scrap", scrapCap, sx + bw + 10f, sy, bw, 30f, !busy);
            tip(sx + bw + 10f, sy, bw, 30f, busy ? busyLine : "Break it up for parts, anywhere." + modulesLine);
        }

        private void improve(String property) {
            Frame f = selected();
            if (f == null) return;
            Job j = Yards.improve(f, property);
            if (j == null) {
                say("The frame-wrights cannot take this on.", Misc.getNegativeHighlightColor());
                return;
            }
            Catalog.Property p = Catalog.get().properties.get(property);
            say("Queued: " + p.name.toLowerCase() + " of " + f.name + " (" + j.days + " days of work).",
                    Misc.getPositiveHighlightColor());
        }

        private void sellOrScrap(String what) {
            Frame f = selected();
            if (f == null || Frames.busy(f)) return;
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
                float v = Frames.scrapValue(f);
                Frames.remove(f, v);
                say("Scrapped " + f.name + " for " + Misc.getDGSCredits(v) + ".", Misc.getPositiveHighlightColor());
            }
            lastFrame = null;
            // Its modules went to the stock: the fleet's space follows at once.
            Workshop.refreshFleet();
        }

        // ---- Yard ----

        private Catalog.Model selectedModel() {
            Catalog.Model m = selectedModel == null ? null : Catalog.get().model(selectedModel);
            if (m == null) m = Catalog.get().allModels().get(0);
            selectedModel = m.id;
            return m;
        }

        private MarketAPI yard(List<MarketAPI> yards) {
            if (yards.isEmpty()) return null;
            yardIndex = Math.max(0, Math.min(yardIndex, yards.size() - 1));
            return yards.get(yardIndex);
        }

        private void buildYard() {
            float y = TOP;
            float bottom = height - 60f;
            int crews = State.get().getCrews();
            String crewLine = crews == 0 ? "No frame-wright crews."
                    : "Frame-wright crews: " + crews + " of " + Merchants.maxCrews() + ", " + Yards.busyCrews()
                            + " at work.";
            text(crewLine, M, y, LIST_W + 300f);
            y += 26f;

            List<MarketAPI> yards = Yards.yards();
            MarketAPI yard = yard(yards);
            if (yard == null) {
                text("No colony of yours can build frames.", Misc.getGrayColor(), M, y + 6f, LIST_W + 300f);
            } else {
                text("Build at:", M, y + 6f, 70f);
                for (int i = 0; i < yards.size() && i < 4; i++) {
                    MarketAPI m = yards.get(i);
                    toggle("yard:" + i, m.getName() + " (up to tier " + Yards.maxTier(m) + ")", M + 80f + i * 250f, y,
                            240f, 28f, i == yardIndex);
                }
            }
            y += 40f;

            // The models.
            List<Catalog.Model> models = Catalog.get().allModels();
            Catalog.Model sel = selectedModel();
            int top = yard == null ? 0 : Yards.maxTier(yard);
            float rowH = 34f;
            int fit = Math.max(1, (int) ((bottom - y - 30f) / (rowH + GAP)));
            modelsFirst = Math.max(0, Math.min(modelsFirst, models.size() - fit));
            for (int i = modelsFirst; i < models.size() && i < modelsFirst + fit; i++) {
                Catalog.Model m = models.get(i);
                float ry = y + (i - modelsFirst) * (rowH + GAP);
                toggle("model:" + m.id, "", M, ry, LIST_W, rowH, m == sel);
                Color col = m.tier <= top ? Misc.getTextColor() : Misc.getGrayColor();
                text("Tier " + m.tier + "   " + m.name, col, M + 10f, ry + 8f, LIST_W - 20f);
            }
            if (models.size() > fit) {
                float by = y + fit * (rowH + GAP);
                button("models_up", "Up", M, by, LIST_W / 2f - 2f, 26f, modelsFirst > 0);
                button("models_down", "Down", M + LIST_W / 2f + 2f, by, LIST_W / 2f - 2f, 26f,
                        modelsFirst + fit < models.size());
            }

            // The chosen model: its picture, sheet and order.
            float dx = M + LIST_W + 24f;
            float dw = Math.min(460f, (width - dx - M) * 0.5f);
            Requirements cost = Yards.orderCost(sel);
            float picW = 150f;
            float picH = Math.min(230f, Math.max(120f, bottom - y - FrameCard.sheetHeight(0, false) - 120f));
            framesView = GridView.preview(this, sel, dx, y, picW, picH);
            float cy = FrameCard.sheet(this, dx + picW + 16f, y, dw - picW - 16f, sel, null, null, null, null);
            cy = Math.max(cy, y + picH) + 10f;
            heading("Order", dx, cy + 3f, 90f);
            boolean tierOk = yard != null && Yards.maxTier(yard) >= sel.tier;
            boolean ok = tierOk && crews > 0 && cost.met(GamePlayer.INSTANCE);
            String where = yard == null ? "" : " at " + yard.getName();
            button("order", "Order " + sel.name + where, dx + 100f, cy, Math.min(300f, dw - 100f), 28f, ok);
            String why = yard == null ? "No colony of yours has Heavy Industry."
                    : !tierOk ? yard.getName() + " builds up to tier " + Yards.maxTier(yard)
                            + ". Orbital Works or a nanoforge builds every tier."
                    : crews == 0 ? "You have no frame-wright crews." : !cost.met(GamePlayer.INSTANCE)
                            ? "You are missing something on the list." : null;
            if (why != null) tip(dx + 100f, cy, Math.min(300f, dw - 100f), 28f, why);
            cy += 34f;
            text("Takes " + Catalog.get().tier(sel.tier).days + " days once a crew starts.", Misc.getGrayColor(), dx,
                    cy, dw);
            cy += 22f;
            FrameCard.costIcons(this, cost, GamePlayer.INSTANCE, dx, cy, dw);

            // The queue, then where the frame-wrights are.
            float qx = dx + dw + 24f;
            float qw = width - qx - M;
            if (qw < 260f) return;
            heading("Work queue", qx, TOP + 26f, qw);
            float qy = TOP + 54f;
            List<Job> jobs = State.get().jobs();
            if (jobs.isEmpty()) {
                text("Nothing queued.", Misc.getGrayColor(), qx, qy, qw);
                qy += 22f;
            }
            for (int i = 0; i < jobs.size() && i < 4; i++) {
                Job j = jobs.get(i);
                box(qx, qy, qw, 46f, ROW, CARD_EDGE);
                text((i + 1) + ". " + Yards.describe(j), qx + 8f, qy + 4f, qw - 110f);
                String status = Yards.working(j) ? "Day " + j.done + " of " + j.days
                        : "Waiting for a crew (" + j.days + " days of work)";
                text(status, Misc.getGrayColor(), qx + 8f, qy + 24f, qw - 110f);
                if (j.done == 0) {
                    button("cancel:" + j.id, "Cancel", qx + qw - 96f, qy + 9f, 88f, 28f, true);
                    tip(qx + qw - 96f, qy + 9f, 88f, 28f, "Not started yet: you get back everything you paid.");
                }
                qy += 50f;
            }
            if (jobs.size() > 4) {
                text((jobs.size() - 4) + " more.", Misc.getGrayColor(), qx, qy, qw);
                qy += 22f;
            }
            qy += 10f;
            frameWrights(qx, qy, qw, bottom);
        }

        /**
         * 0.4.0 (FZ-15, the author: "the game should tell you where to find the frame rights"): every market with a
         * frame-wright foreman, nearest first.
         */
        private void frameWrights(float x, float y, float w, float bottom) {
            heading("Frame-wrights", x, y, w);
            y += 28f;
            List<MarketAPI> markets = new ArrayList<>();
            for (Map.Entry<String, com.fs.starfarer.api.characters.PersonAPI> e : State.get().foremen().entrySet()) {
                MarketAPI m = Global.getSector().getEconomy().getMarket(e.getKey());
                if (m != null && m.getPrimaryEntity() != null) markets.add(m);
            }
            markets.sort((a, b) -> Float.compare(Misc.getDistanceToPlayerLY(a.getPrimaryEntity()),
                    Misc.getDistanceToPlayerLY(b.getPrimaryEntity())));
            if (markets.isEmpty()) {
                text("None in the sector right now.", Misc.getGrayColor(), x, y, w);
                return;
            }
            String price = Misc.getDGSCredits(Merchants.nextCrewPrice());
            boolean full = State.get().getCrews() >= Merchants.maxCrews();
            for (MarketAPI m : markets) {
                if (y + 20f > bottom) break;
                String ly = FrameCard.one(Misc.getDistanceToPlayerLY(m.getPrimaryEntity())) + " ly";
                String system = m.getStarSystem() == null ? "" : ", " + m.getStarSystem().getBaseName();
                highlighted(m.getName() + system + ", " + ly, Misc.getGrayColor(), m.getFaction().getBaseUIColor(), x, y,
                        w, m.getName());
                tip(x, y, w, 18f, m.getName() + " (" + m.getFaction().getDisplayName() + ")" + system + ".",
                        full ? "You have every crew you can hire." : "The foreman in its comm directory hires out a crew"
                                + " for " + price + ".");
                y += 20f;
            }
        }

        private void order() {
            List<MarketAPI> yards = Yards.yards();
            MarketAPI yard = yard(yards);
            Catalog.Model m = selectedModel();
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
