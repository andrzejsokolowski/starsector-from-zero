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
import fromzero.State;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Frames;
import fromzero.req.GamePlayer;
import fromzero.req.Requirements;
import fromzero.shop.Merchants;
import fromzero.yard.Job;
import fromzero.yard.Yards;
import oddiszcommons.manage.ManagePage;

/** The From Zero tab on the Manage (Y) screen: Leader, Frames and Yard pages. */
public final class FromZeroPage implements ManagePage {

    public static final String TAB_NAME = "From Zero";

    enum Mode { LEADER, FRAMES, CREW, YARD }

    /** The page shown last, so the tab opens where the player left it. */
    private static Mode last = Mode.LEADER;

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
        private String selectedFrame;
        private int framesFirst;
        Object armed;
        /** 0.3.0: the Modules column shows the list of modules to build. */
        boolean picking;
        String pickType;
        int modulesFirst;
        private String message = "";
        private Color messageColor = Misc.getTextColor();
        private int yardIndex;
        private String selectedModel;
        private int modelsFirst;

        Panel(float width, float height) {
            super(width, height);
        }

        @Override
        protected void build() {
            toggle(Mode.LEADER, "Leader", M, 12f, 140f, 30f, mode == Mode.LEADER);
            toggle(Mode.FRAMES, "Frames (" + Frames.owned().size() + ")", M + 150f, 12f, 140f, 30f,
                    mode == Mode.FRAMES);
            toggle(Mode.CREW, "Crew (" + fromzero.flotilla.Crew.embarked() + ")", M + 300f, 12f, 140f, 30f,
                    mode == Mode.CREW);
            toggle(Mode.YARD, "Yard", M + 450f, 12f, 140f, 30f, mode == Mode.YARD);
            if (mode == Mode.LEADER) buildLeader();
            else if (mode == Mode.FRAMES) buildFrames();
            else if (mode == Mode.CREW) ModuleViews.crewPage(this, TOP);
            else buildYard();
            // Next to the page buttons: the bottom of the page sits under the game's own button bar.
            if (message != null && !message.isEmpty()) text(message, messageColor, M + 610f, 18f, width - M - 630f);
        }

        void say(String text, Color color) {
            message = text;
            messageColor = color;
        }

        /** The frame shown on the Frames page, or null when there are none. */
        Frame selectedFrameOrNull() {
            return selected();
        }

        @Override
        protected void onAction(Object action) {
            boolean armable = "sell".equals(action) || "scrap".equals(action)
                    || String.valueOf(action).startsWith("mod_remove:");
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
            if (ModuleViews.act(this, a)) return;
            if ("bring_back".equals(a)) {
                Leader.bringBack();
            } else if (a.startsWith("frame:")) {
                selectedFrame = a.substring(6);
                message = "";
                picking = false;
                modulesFirst = 0;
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

        @Override
        protected boolean onScroll(int dir, float x, float y) {
            if (mode == Mode.FRAMES && x > modulesX && modulesX > 0 && y >= TOP) {
                modulesFirst = Math.max(0, modulesFirst - dir);
                rebuild();
                return true;
            }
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
            Frame f = Frames.find(selectedFrame);
            if (f == null && !Frames.owned().isEmpty()) f = Frames.owned().get(0);
            if (f != null) selectedFrame = f.id;
            return f;
        }

        private void buildFrames() {
            float y = TOP;
            modulesX = 0f;
            text("Frames hold modules. Weight, fuel efficiency, stealth and comfort do nothing yet.",
                    Misc.getGrayColor(), M, y, width - 2 * M);
            y += 28f;
            float top = y;
            List<Frame> frames = Frames.owned();
            if (frames.isEmpty()) {
                text("You have no frames.", M, y, width - 2 * M);
                text("Frame merchants sell them at markets with a spaceport.", Misc.getGrayColor(), M, y + 22f,
                        width - 2 * M);
                text("Your colonies with Heavy Industry build them (Yard page).", Misc.getGrayColor(), M, y + 42f,
                        width - 2 * M);
                return;
            }
            Frame sel = selected();

            float rowH = 50f;
            int fit = Math.max(1, (int) ((height - y - 80f) / (rowH + GAP)));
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
            // The frame in the middle, its modules on the right.
            float available = width - dx - M;
            float dw = Math.max(420f, Math.min(560f, available - 24f - 360f));
            modulesX = dx + dw + 24f;
            ModuleViews.column(this, sel, modulesX, top, Math.min(600f, width - modulesX - M), height - 60f);
            if (isTyping(NAME)) {
                box(dx, y, 300f, 28f, ROW, GOLD);
                text(typedText() + "_", dx + 8f, y + 5f, 290f);
                button("rename_save", "Save", dx + 310f, y, 80f, 28f, true);
                button("rename_cancel", "Cancel", dx + 396f, y, 80f, 28f, true);
            } else {
                heading(sel.name, dx, y + 3f, 300f);
                button("rename", "Rename", dx + 310f, y, 90f, 28f, true);
            }
            y += 34f;
            if (sel.origin != null) {
                String paid = sel.paid > 0 ? " for " + Misc.getDGSCredits(sel.paid) : "";
                text(sel.origin + paid + ".", Misc.getGrayColor(), dx, y, dw);
                y += 22f;
            }
            float below = FrameCard.sheetHeight(sel.traits().size()) + 10f + 30f + 60f;
            float picH = Math.max(80f, Math.min(260f, height - y - 10f - below));
            FrameCard.picture(this, m, dx, y, dw, picH);
            y += picH + 10f;

            final Frame frame = sel;
            final GamePlayer player = GamePlayer.INSTANCE;
            final int crews = State.get().getCrews();
            final boolean busy = Frames.busy(sel) || fromzero.flotilla.Workshop.hasBuilds(sel);
            y = FrameCard.sheet(this, dx, y, dw, m, sel.traits(), sel.steps(), (prop, bx, by) -> {
                int g = frame.grade(prop);
                Catalog.Property p = Catalog.get().properties.get(prop);
                if (g >= Catalog.MAX_GRADE) {
                    button("improve:" + prop, "Top grade", bx, by, 110f, 22f, false);
                    return;
                }
                if (busy) {
                    button("improve:" + prop, "Improve", bx, by, 110f, 22f, false);
                    tip(bx, by, 110f, 22f, "The frame-wrights already have work queued on this frame.");
                    return;
                }
                Requirements cost = Yards.improveCost(frame, prop);
                boolean ok = crews > 0 && cost.met(player);
                button("improve:" + prop, "Improve", bx, by, 110f, 22f, ok);
                String days = "Takes " + Yards.improveDays(frame) + " days once a crew starts.";
                String head = "Raise " + p.name.toLowerCase() + " to " + Catalog.grade(g + 1) + ".";
                String crewLine = crews > 0 ? "Frame-wright crews: " + crews + "."
                        : "You have no frame-wright crews. Hire one from a foreman at a market with Heavy Industry.";
                String[] cost2 = FrameCard.tipLines(cost, player, days, crewLine);
                String[] lines = new String[cost2.length + 1];
                lines[0] = head;
                System.arraycopy(cost2, 0, lines, 1, cost2.length);
                tip(bx, by, 110f, 22f, lines);
            });

            y += 10f;
            MarketAPI dock = Leader.dock();
            boolean merchantHere = dock != null && Merchants.shopAt(dock) != null;
            String sellCap = "sell".equals(armed) ? "Click again to sell"
                    : "Sell: " + Misc.getDGSCredits(Frames.sellValue(sel));
            String busyLine = "Work is queued on this frame: wait for it or cancel it.";
            String modulesLine = sel.modules().isEmpty() ? "" : " Its modules go with it.";
            button("sell", sellCap, dx, y, 220f, 30f, merchantHere && !busy);
            if (busy) tip(dx, y, 220f, 30f, busyLine);
            else if (!merchantHere) tip(dx, y, 220f, 30f, "Dock at a market with a frame merchant to sell.");
            else if (!modulesLine.isEmpty()) tip(dx, y, 220f, 30f, modulesLine.trim());
            String scrapCap = "scrap".equals(armed) ? "Click again to scrap"
                    : "Scrap: " + Misc.getDGSCredits(Frames.scrapValue(sel));
            button("scrap", scrapCap, dx + 230f, y, 220f, 30f, !busy);
            tip(dx + 230f, y, 220f, 30f, busy ? busyLine : "Break it up for parts, anywhere." + modulesLine);
        }

        /** Where the Modules column starts, for the mouse wheel; 0 when it is not shown. */
        private float modulesX;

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
            if (f == null || Frames.busy(f) || fromzero.flotilla.Workshop.hasBuilds(f)) return;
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
            selectedFrame = null;
            // Its modules are gone: the fleet's space follows at once.
            fromzero.flotilla.Workshop.refreshFleet();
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
            int crews = State.get().getCrews();
            String crewLine = crews == 0 ? "You have no frame-wright crews."
                    : "Frame-wright crews: " + crews + " of " + Merchants.maxCrews() + ", " + Yards.busyCrews()
                            + " at work.";
            text(crewLine, M, y, width - 2 * M);
            text("Hire crews from frame-wright foremen at markets with Heavy Industry. Each works on one job at a time.",
                    Misc.getGrayColor(), M, y + 20f, width - 2 * M);
            y += 48f;

            List<MarketAPI> yards = Yards.yards();
            MarketAPI yard = yard(yards);
            if (yard == null) {
                text("To order frames, build Heavy Industry on one of your colonies.", Misc.getGrayColor(), M, y,
                        width - 2 * M);
            } else {
                text("Build at:", M, y + 6f, 70f);
                for (int i = 0; i < yards.size() && i < 6; i++) {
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
            int fit = Math.max(1, (int) ((height - y - 80f) / (rowH + GAP)));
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

            // The chosen model.
            float dx = M + LIST_W + 24f;
            float dw = Math.min(560f, width - dx - M);
            Requirements cost = Yards.orderCost(sel);
            // The picture gives way to a long cost list; the Order button sits next to its heading, above the list,
            // so the game's button bar never covers it.
            float below = FrameCard.sheetHeight(0) + 8f + 34f + 22f + cost.lines(GamePlayer.INSTANCE).size() * 19f
                    + 50f;
            float picH = Math.max(60f, Math.min(220f, height - y - 10f - below));
            FrameCard.picture(this, sel, dx, y, dw, picH);
            float cy = FrameCard.sheet(this, dx, y + picH + 10f, dw, sel, null, null, null);
            cy += 8f;
            heading("Order", dx, cy + 3f, 90f);
            boolean tierOk = yard != null && Yards.maxTier(yard) >= sel.tier;
            boolean ok = tierOk && crews > 0 && cost.met(GamePlayer.INSTANCE);
            String where = yard == null ? "" : " at " + yard.getName();
            button("order", "Order " + sel.name + where, dx + 100f, cy, 300f, 28f, ok);
            String why = yard == null ? "You need a colony with Heavy Industry."
                    : !tierOk ? yard.getName() + " builds up to tier " + Yards.maxTier(yard)
                            + ". Orbital Works or a nanoforge builds every tier."
                    : crews == 0 ? "You have no frame-wright crews." : !cost.met(GamePlayer.INSTANCE)
                            ? "You are missing something on the list." : null;
            if (why != null) tip(dx + 100f, cy, 300f, 28f, why);
            cy += 34f;
            text("Takes " + Catalog.get().tier(sel.tier).days + " days once a crew starts. Built frames have no traits.",
                    Misc.getGrayColor(), dx, cy, dw);
            cy += 22f;
            FrameCard.requirements(this, cost, GamePlayer.INSTANCE, dx, cy, dw);

            // The queue.
            float qx = dx + dw + 24f;
            float qw = width - qx - M;
            if (qw < 260f) return;
            heading("Work queue", qx, y, qw);
            float qy = y + 28f;
            List<Job> jobs = State.get().jobs();
            if (jobs.isEmpty()) text("Nothing queued.", Misc.getGrayColor(), qx, qy, qw);
            for (int i = 0; i < jobs.size(); i++) {
                Job j = jobs.get(i);
                if (qy > height - 90f) {
                    text((jobs.size() - i) + " more.", Misc.getGrayColor(), qx, qy, qw);
                    break;
                }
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
