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
import fromzero.yard.Foremen;
import fromzero.yard.Job;
import fromzero.yard.Yards;
import oddiszcommons.manage.ManagePage;

/**
 * The From Zero tab on the Manage (Y) screen. 0.5.0 (FZ-49): Fleet, Frames (your frames and orders), Modules, Crew and
 * Leader pages.
 */
public final class FromZeroPage implements ManagePage {

    public static final String TAB_NAME = "From Zero";

    /**
     * The pages in the order of their tabs. 0.18.0 (FZ-82): PRODUCTION's tab shows once research opens it. 1.10.1
     * (FZ-141, the author's order): Research first.
     */
    enum Mode { RESEARCH, FLEET, FRAMES, MODULES, CREW, STORES, CAPTAINS, PRODUCTION, FOREMEN, LEADER, QUARTERS }

    /**
     * 0.21.0 (FZ-96): the pages of the halves turned on in LunaLib: Leader and Cabin for the leader ship, the rest for
     * frames and logistics (Production once research opens it). Both on: every page, as before.
     */
    static List<Mode> shown(boolean ship, boolean logistics, boolean production) {
        List<Mode> out = new java.util.ArrayList<>();
        for (Mode md : Mode.values()) {
            boolean shipPage = md == Mode.LEADER || md == Mode.QUARTERS;
            if (shipPage ? !ship : !logistics) continue;
            if (md == Mode.PRODUCTION && !production) continue;
            out.add(md);
        }
        return out;
    }

    /** 0.21.0 (FZ-96): {@link #shown} by name, for the runtime check. */
    public static List<String> shownNames(boolean ship, boolean logistics, boolean production) {
        List<String> out = new java.util.ArrayList<>();
        for (Mode md : shown(ship, logistics, production)) out.add(md.name());
        return out;
    }

    /** The page shown last, so the tab opens where the player left it. */
    private static Mode last = Mode.FLEET;
    /** The frame chosen last, shared by the Frames and Modules pages. */
    private static String lastFrame;

    /** 0.15.0 (FZ-69): the frame last shown on the Frames or Modules page, for the console's FZChangeGrade; or null. */
    public static String selectedFrameId() {
        return lastFrame;
    }
    /** 0.5.0: Order frames instead of Your frames on the Frames page. */
    private static boolean ordering;
    /** 0.5.0: Show hull (false) is the Frames page's default. */
    private static boolean framesPlacement;
    /** 0.6.0: who builds the next order: a hired foreman's id, or null for the colony's own yard. */
    private static String orderForeman;
    /** 0.27.0 (FZ-111): the frame (id) the next order replaces, or null. */
    private static String orderReplaces;
    private static int foremenSkip;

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
        /** 0.11.0: ten page buttons, a little narrower so they leave room for the message. */
        private static final float TAB_STEP = 102f;
        private static final String NAME = "name";

        private Mode mode = last;
        private int framesFirst;
        Object armed;
        private String message = "";
        private Color messageColor = Misc.getTextColor();
        private int yardIndex;
        private String selectedModel;
        private int modelsFirst;
        /** 0.25.1 (FZ-103): the first colony and the first order shown, and where the two lists are (the wheel). */
        private int yardsFirst, jobsFirst;
        private float yardsBottom = -1f, jobsX, jobsTop = -1f;
        private static final int YARDS_SHOWN = 4;
        private final ModuleBoard board = new ModuleBoard(this);
        /** 0.9.0 (FZ-47): the Quarters page. */
        private final CabinBoard cabin = new CabinBoard(this);
        /** 0.10.0 (FZ-37): the Research page. */
        private final ResearchBoard research = new ResearchBoard(this);
        /** 0.11.0 (FZ-28): the Captains page. */
        private final CaptainBoard captains = new CaptainBoard(this);
        /** 0.11.0 (FZ-25): the Stores page. */
        private final StoresBoard stores = new StoresBoard(this);
        /** 0.18.0 (FZ-82): the Production page. */
        private final ProductionBoard production = new ProductionBoard(this);
        /** 0.13.0 (FZ-46, FZ-64): fittings and decisions on the Frames page. */
        private final UpgradeBoard upgrades = new UpgradeBoard(this);
        /** The frame picture on the Frames page, for hover tooltips and its cells. */
        private GridView framesView;
        private Module framesHover;

        Panel(float width, float height) {
            super(width, height);
        }

        @Override
        protected void build() {
            // 0.18.0 (FZ-82): the Production tab only once research opens it, after Captains.
            // 0.21.0 (FZ-96): only the pages of the halves that are on.
            boolean logistics = Settings.logisticsHalf();
            List<Mode> modeList = shown(Settings.shipHalf(), logistics,
                    logistics && fromzero.production.Production.unlocked());
            if (modeList.isEmpty()) {
                text("From Zero is turned off in LunaLib.", Misc.getGrayColor(), M, TOP, width - 2 * M);
                return;
            }
            if (!modeList.contains(mode)) mode = modeList.get(0);
            List<String> nameList = new java.util.ArrayList<>();
            for (Mode md : modeList) nameList.add(tabName(md));
            Mode[] modes = modeList.toArray(new Mode[0]);
            float step = modes.length > 10 ? 96f : TAB_STEP;
            for (int i = 0; i < modes.length; i++) {
                toggle(modes[i], nameList.get(i), M + i * step, 12f, step - 6f, 30f, mode == modes[i]);
            }
            framesView = null;
            ModuleViews.strip = null;
            if (mode == Mode.FLEET) FleetView.build(this, TOP);
            else if (mode == Mode.FRAMES) buildFrames();
            else if (mode == Mode.MODULES) board.build(TOP);
            else if (mode == Mode.CREW) ModuleViews.crewPage(this, TOP);
            else if (mode == Mode.FOREMEN) buildForemen();
            else if (mode == Mode.QUARTERS) cabin.build(TOP);
            else if (mode == Mode.RESEARCH) research.build(TOP);
            else if (mode == Mode.PRODUCTION) production.build(TOP);
            else if (mode == Mode.CAPTAINS) captains.build(TOP);
            else if (mode == Mode.STORES) stores.build(TOP);
            else buildLeader();
            // Next to the page buttons: the bottom of the page sits under the game's own button bar.
            float mx = M + modes.length * step + 10f;
            if (message != null && !message.isEmpty()) text(message, messageColor, mx, 18f, width - mx - M);
        }

        private String tabName(Mode md) {
            switch (md) {
                case FRAMES: return "Frames (" + Frames.inLimit() + (fromzero.RuleHooks.noFrameLimit() ? "" : "/" + Frames.limit()) + ")";
                case MODULES: return "Modules (" + State.get().stock().size() + ")";
                case CREW: return "Crew (" + Crew.embarked() + ")";
                case STORES: return "Stores";
                case CAPTAINS: return "Captains (" + fromzero.captains.Captains.hired().size() + ")";
                case RESEARCH: return "Research";
                case PRODUCTION: return "Production";
                case FOREMEN: return "Foremen (" + Foremen.hired().size() + ")";
                case LEADER: return "Leader";
                case QUARTERS: return "Cabin (" + fromzero.cabin.Cabin.placed().size() + "/" + fromzero.cabin.Cabin.slots() + ")";
                default: return "Fleet";
            }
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

        /** 1.0.1 (FZ-121): a click on a frame's captain portrait: that frame with the captains to pick from, or back. */
        private void pickCaptain(String id) {
            boolean close = id.equals(lastFrame) && CaptainBoard.PICKING.equals(upgrades.picking);
            lastFrame = id;
            message = "";
            upgrades.picking = close ? null : CaptainBoard.PICKING;
            captains.startPicker();
        }

        void stopPicking() {
            upgrades.picking = null;
        }

        /** 1.0.2 (FZ-122): a page a button led away from, and whether its Frames page showed Order frames. */
        private static final class Stop {
            final Mode mode;
            final boolean ordering;

            Stop(Mode mode, boolean ordering) {
                this.mode = mode;
                this.ordering = ordering;
            }
        }

        /** Where Escape goes back to, newest last. The page tabs start it over. */
        private final java.util.ArrayDeque<Stop> trail = new java.util.ArrayDeque<>();

        /** Opens a page from a button on another one (a frame's picture, its modules): Escape goes back. */
        private void jump(Mode m, boolean order) {
            trail.addLast(new Stop(mode, ordering));
            ordering = order;
            open(m);
        }

        /**
         * 1.0.2 (FZ-122, the author: "the captain select should go back to the frames, etc. For all screens"): one step
         * back: what the mouse holds, a click that waits for its second one, the open list, then the page before this one.
         * With none of them the Manage screen gets the key and closes, as the base game's screens do.
         */
        @Override
        protected boolean onEscape() {
            if (!back()) return false;
            Global.getSoundPlayer().playUISound("ui_button_pressed", 1f, 1f);
            rebuild();
            return true;
        }

        private boolean back() {
            if (mode == Mode.MODULES && board.onEscape()) return true;
            if (mode == Mode.QUARTERS && cabin.onEscape()) return true;
            if (mode == Mode.CAPTAINS && captains.onEscape()) return true;
            if (mode == Mode.FRAMES && !ordering && !Frames.owned().isEmpty()) {
                if (armed != null) {
                    armed = null;
                    return true;
                }
                if (upgrades.onEscape()) return true;
            }
            if (trail.isEmpty()) return false;
            Stop to = trail.removeLast();
            ordering = to.ordering;
            open(to.mode);
            return true;
        }

        private void open(Mode m) {
            mode = m;
            last = m;
            armed = null;
            // 1.0.2 (FZ-122): a click that waits for its second one doesn't outlive its page.
            upgrades.disarm();
            captains.disarm();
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

        // ---- 0.11.1: a typed number (the Stores page's minimum and maximum) ----

        boolean typingLine(Object key) {
            return isTyping(key);
        }

        void startLine(Object key, String now) {
            startTyping(key, now);
        }

        @Override
        protected void onAction(Object action) {
            boolean armable = "sell".equals(action) || "destroy".equals(action);
            if (!(action instanceof Mode) && !armable) armed = null;
            if (!board.confirms(action)) board.disarm();
            boolean naming = "rename".equals(action) || "rename_save".equals(action)
                    || "rename_cancel".equals(action);
            if (!naming && !"msearch".equals(action) && !"psearch".equals(action)) stopTyping();
            if (action instanceof Mode) {
                trail.clear();
                open((Mode) action);
            } else if (action instanceof String) {
                act((String) action);
            }
            rebuild();
        }

        private void act(String a) {
            if (upgrades.act(a)) return;
            if (LeaderBoard.act(this, a)) return;
            if (board.act(a)) return;
            if (research.act(a)) return;
            if (production.act(a)) return;
            if (a.startsWith(CaptainBoard.PICK)) {
                pickCaptain(a.substring(CaptainBoard.PICK.length()));
                return;
            }
            if (captains.act(a)) return;
            if (stores.act(a)) return;
            if ("bring_back".equals(a)) {
                Leader.bringBack();
            } else if (a.startsWith("frame:")) {
                lastFrame = a.substring(6);
                message = "";
                if (CaptainBoard.PICKING.equals(upgrades.picking)) upgrades.picking = null;
            } else if (a.startsWith("fleetframe:")) {
                lastFrame = a.substring(11);
                if (CaptainBoard.PICKING.equals(upgrades.picking)) upgrades.picking = null;
                jump(Mode.FRAMES, false);
            } else if ("open_modules".equals(a)) {
                jump(Mode.MODULES, ordering);
            } else if ("open_captains".equals(a)) {
                jump(Mode.CAPTAINS, ordering);
            } else if ("ftab_own".equals(a)) {
                ordering = false;
                trail.clear();
            } else if ("ftab_order".equals(a)) {
                ordering = true;
                trail.clear();
            } else if ("fplace".equals(a)) {
                framesPlacement = !framesPlacement;
            } else if ("fsort".equals(a)) {
                frameSort = (frameSort + 1) % SORT_NAMES.length;
                framesFirst = 0;
            } else if ("fsort_dir".equals(a)) {
                sortBest = !sortBest;
                framesFirst = 0;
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
            } else if ("repair".equals(a)) {
                Frame f = selected();
                if (f != null && fromzero.frames.Derelicts.repair(f)) message = "Repaired the " + f.name + ".";
            } else if ("set_home".equals(a)) {
                if (fromzero.frames.Uniques.setHome()) {
                    say(fromzero.frames.Uniques.home().getName() + " is now your home.",
                            Misc.getPositiveHighlightColor());
                }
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
            } else if (a.startsWith("foreman_order:")) {
                orderForeman = a.substring(14);
                jump(Mode.FRAMES, true);
            } else if (a.startsWith("foreman_fab:")) {
                // 0.27.0 (FZ-113): the next Module Fab they run, or none.
                Foremen.Def d = Foremen.def(a.substring(12));
                Module fab = d == null ? null : Foremen.nextFab(d.id);
                if (d != null) {
                    say(fab == null ? d.name() + " isn't running a Module Fab now." : d.name() + " is now running the " + fabName(fab) + ".",
                            Misc.getPositiveHighlightColor());
                }
            } else if ("builder_prev".equals(a) || "builder_next".equals(a)) {
                List<String> builders = builders();
                int i = builders.indexOf(orderForeman) + ("builder_next".equals(a) ? 1 : -1);
                orderForeman = builders.get((i + builders.size()) % builders.size());
            } else if ("replace_prev".equals(a) || "replace_next".equals(a)) {
                List<String> ids = replaceIds();
                int i = ids.indexOf(orderReplaces) + ("replace_next".equals(a) ? 1 : -1);
                orderReplaces = ids.get((i + ids.size()) % ids.size());
            }
        }

        /** 0.27.0 (FZ-111): what an order can replace: nothing (null), then every frame no other order replaces. */
        private List<String> replaceIds() {
            List<String> out = new java.util.ArrayList<>();
            out.add(null);
            for (Frame f : Yards.replaceable()) out.add(f.id);
            return out;
        }

        /** Who can build an order: the colony's own yard (null), then every hired foreman. */
        private List<String> builders() {
            List<String> out = new java.util.ArrayList<>();
            out.add(null);
            for (Foremen.Def d : Foremen.hired()) out.add(d.id);
            return out;
        }

        @Override
        protected void onTyped(Object key, String text) {
            if (ModuleBoard.SEARCH.equals(key)) {
                ModuleBoard.searched(text);
                return;
            }
            if (ProductionBoard.SEARCH.equals(key)) {
                ProductionBoard.searched(text);
                return;
            }
            if (key instanceof String && ((String) key).startsWith(StoresBoard.TYPE)) {
                stores.typed((String) key, text);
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
            if (mode == Mode.QUARTERS) return cabin.onPress(button, x, y);
            if (mode == Mode.RESEARCH) {
                if (!research.onPress(button, x, y)) return false;
                rebuild();
                return true;
            }
            if (mode == Mode.PRODUCTION) {
                if (!production.onPress(button, x, y)) return false;
                rebuild();
                return true;
            }
            if (mode == Mode.FRAMES && !ordering && button == 0 && framesView != null
                    && framesView.moduleAt(x, y) != null) {
                // A click on the frame's modules opens them on the Modules page.
                jump(Mode.MODULES, false);
                rebuild();
                return true;
            }
            return false;
        }

        @Override
        protected void onRelease(int button, float x, float y) {
            if (mode == Mode.MODULES) board.onRelease(button, x, y);
            else if (mode == Mode.QUARTERS) cabin.onRelease(button, x, y);
            else if (mode == Mode.RESEARCH) research.onRelease(button, x, y);
            else if (mode == Mode.PRODUCTION) production.onRelease(button, x, y);
        }

        @Override
        protected void onMouse(float x, float y) {
            if (mode == Mode.MODULES) board.onMouse(x, y);
            else if (mode == Mode.QUARTERS) cabin.onMouse(x, y);
            else if (mode == Mode.RESEARCH) {
                if (research.onMouse(x, y)) rebuild();
            } else if (mode == Mode.PRODUCTION) {
                if (production.onMouse(x, y)) rebuild();
            } else framesHover = framesView == null || ordering ? null : framesView.moduleAt(x, y);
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
            } else if (mode == Mode.QUARTERS) {
                cabin.drawUnder(alpha);
            } else if (framesView != null) {
                if (framesPlacement) framesView.drawCells(this, alpha);
                framesView.drawModules(this, alpha, null);
                if (framesHover != null) framesView.highlight(this, framesHover, alpha);
            }
        }

        @Override
        protected void drawOver(float alpha) {
            if (mode == Mode.MODULES) board.drawOver(alpha);
            else if (mode == Mode.QUARTERS) cabin.drawOver(alpha);
        }

        @Override
        protected Object hoverKey(float x, float y) {
            if (mode == Mode.MODULES) return board.hoverKey(x, y);
            if (mode == Mode.QUARTERS) return cabin.hoverKey(x, y);
            if (mode == Mode.FRAMES && framesHover != null) return "f:" + framesHover.id;
            return null;
        }

        @Override
        protected String[] hoverTip(Object key) {
            if (mode == Mode.MODULES) return board.hoverTip(key);
            if (mode == Mode.QUARTERS) return cabin.hoverTip(key);
            Module m = framesHover;
            Frame f = selected();
            if (m == null || m.type() == null || f == null) return null;
            return new String[] {m.type().name, Canvas.green(ModuleBoard.effectLine(m.type(), m.alt,
                    Flotilla.effect(f, m, Frames.owned()))), "Click to open the Modules page."};
        }

        @Override
        protected boolean onScroll(int dir, float x, float y) {
            if (mode == Mode.MODULES) return board.onScroll(dir, x, y);
            if (mode == Mode.QUARTERS) return cabin.onScroll(dir, x, y);
            if (mode == Mode.RESEARCH) {
                if (!research.onScroll(dir, x, y)) return false;
                rebuild();
                return true;
            }
            if (mode == Mode.PRODUCTION) {
                if (!production.onScroll(dir, x, y)) return false;
                rebuild();
                return true;
            }
            if (mode == Mode.FOREMEN) {
                if (y < TOP) return false;
                foremenSkip = Math.max(0, foremenSkip - dir);
                rebuild();
                return true;
            }
            if (mode == Mode.FRAMES && ordering && jobsTop >= 0f && x >= jobsX && y >= jobsTop) {
                jobsFirst = Math.max(0, jobsFirst - dir);
                rebuild();
                return true;
            }
            if (mode == Mode.FRAMES && !ordering && x > M + LIST_W && CaptainBoard.PICKING.equals(upgrades.picking)) {
                captains.scrollPicker(dir);
                rebuild();
                return true;
            }
            if (x > M + LIST_W || y < TOP) return false;
            if (mode == Mode.FRAMES && ordering && y < yardsBottom) yardsFirst = Math.max(0, yardsFirst - dir);
            else if (mode == Mode.FRAMES && !ordering) framesFirst = Math.max(0, framesFirst - dir);
            else if (mode == Mode.FRAMES) modelsFirst = Math.max(0, modelsFirst - dir);
            else return false;
            rebuild();
            return true;
        }

        // ---- Leader ----

        private void buildLeader() {
            // 0.21.0 (FZ-41): the leader ship, the next step up its line and the whole line.
            LeaderBoard.build(this, TOP, M, width, height);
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
            // 0.8.0 (FZ-57): a dark panel behind the list, so the campaign's messages never show through.
            panelBox(M - 8f, y - 8f, LIST_W + 16f, height - 60f - y + 8f);
            toggle("ftab_own", "Your frames (" + Frames.owned().size() + ")", M, y, half, 30f, !ordering);
            toggle("ftab_order", "Order frames", M + half + 4f, y, half, 30f, ordering);
            y += 40f;
            if (ordering) buildOrders(y);
            else buildOwn(y);
        }

        private void buildOwn(float y) {
            List<Frame> frames = sortedFrames();
            if (frames.isEmpty()) {
                text("You have no frames.", Misc.getGrayColor(), M, y, LIST_W);
                return;
            }
            Frame sel = selected();
            float bottom = height - 60f;
            // 0.8.0 (FZ-13, the author: "sort by efficiency, sort by stealth, sort by maintenance, sort by engine, sort by
            // size, sort by tier"): one button steps through the orders, one flips them.
            button("fsort", "Sort: " + SORT_NAMES[frameSort], M, y, LIST_W - 106f, 26f, true);
            tip(M, y, LIST_W - 106f, 26f, "Click to sort by something else: " + String.join(", ", SORT_NAMES) + ".");
            button("fsort_dir", sortBest ? "Best first" : "Worst first", M + LIST_W - 102f, y, 102f, 26f, true);
            y += 32f;

            float rowH = 50f;
            int fit = Math.max(1, (int) ((bottom - y - 30f) / (rowH + GAP)));
            framesFirst = Math.max(0, Math.min(framesFirst, frames.size() - fit));
            for (int i = framesFirst; i < frames.size() && i < framesFirst + fit; i++) {
                Frame f = frames.get(i);
                float ry = y + (i - framesFirst) * (rowH + GAP);
                // 1.0.1 (FZ-121): the captain's portrait at the end of the row is a button of its own.
                float rowW = LIST_W - rowH - GAP;
                toggle("frame:" + f.id, "", M, ry, rowW, rowH, f == sel);
                CaptainBoard.portrait(this, f, M + rowW + GAP, ry, rowH);
                Catalog.Model m = f.model();
                text(f.name, GOLD, M + 10f, ry + 6f, rowW - 14f);
                String kind = m == null ? f.model : "Tier " + Catalog.tierName(m) + " " + m.name;
                // 0.28.0 (FZ-106): a unique frame is named after its model.
                if (m != null && m.unique != null && m.name.equals(f.name)) kind = "Unique, tier " + Catalog.tierName(m);
                text(kind, Misc.getGrayColor(), M + 10f, ry + 26f, rowW - 14f);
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
            if (CaptainBoard.PICKING.equals(upgrades.picking)) {
                captains.picker(sel, dx, TOP, picW, bottom - TOP);
            } else if (upgrades.picking != null) {
                // 0.13.0: the fittings or decisions to choose from, where the frame's picture is.
                upgrades.chooser(sel, dx, TOP, picW, bottom - TOP);
            } else {
                framesView = GridView.at(sel, dx, picTop, picW, bottom - picTop);
                if (framesView != null) framesView.addPicture(this);
                button("fplace", framesPlacement ? "Show hull" : "Show placement", dx + picW - 140f, TOP, 140f, 30f,
                        true);
            }

            float sx = dx + picW + 24f;
            float sy = TOP;
            // 0.8.0 (FZ-57): a dark panel behind the sheet.
            panelBox(sx - 8f, TOP - 8f, sheetW + 16f, bottom - TOP + 8f);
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
            // 0.7.0 (FZ-55, the author: "inform the player about how this works, like in the frame menu").
            sy = FrameCard.specializationLine(this, sel, sx, sy, sheetW);
            sy += 8f;
            // 0.26.0 (FZ-105): a derelict frame is repaired here.
            boolean returns = fromzero.frames.Uniques.is(sel, fromzero.frames.Uniques.RETURNS);
            float mw = sel.damaged() || returns ? (sheetW - 10f) / 2f : sheetW;
            button("open_modules", "Modules", sx, sy, mw, 32f, true);
            if (returns) {
                // 0.28.0 (FZ-106): the Boomerang.
                String no = fromzero.frames.Uniques.cannotSetHome();
                MarketAPI home = fromzero.frames.Uniques.home();
                button("set_home", "Set home", sx + mw + 10f, sy, mw, 32f, no == null);
                String now = home == null ? "You haven't set a home yet." : "Your home is currently " + home.getName() + ".";
                boolean here = home != null && home == fromzero.Leader.dock();
                tip(sx + mw + 10f, sy, mw, 32f, no == null ? new String[] {now} : here ? new String[] {no} : new String[] {now, no});
            } else if (sel.damaged()) {
                String no = fromzero.frames.Derelicts.cannotRepair(sel);
                button("repair", "Repair", sx + mw + 10f, sy, mw, 32f, no == null);
                fromzero.req.Requirements cost = fromzero.frames.Derelicts.repairCost(sel);
                String[] why = no == null ? new String[] {"Restores all of the frame's grades."}
                        : new String[] {"Restores all of the frame's grades.", no};
                tip(sx + mw + 10f, sy, mw, 32f, FrameCard.tipLines(cost, GamePlayer.INSTANCE, why));
            }
            sy += 42f;
            // 0.13.0 (FZ-46, FZ-64): its fittings and decisions.
            sy = upgrades.sheet(sel, sx, sy, sheetW);

            MarketAPI dock = Leader.dock();
            boolean merchantHere = dock != null && Merchants.shopAt(dock) != null;
            String sellCap = "sell".equals(armed) ? "Click again to sell"
                    : "Sell: " + Misc.getDGSCredits(Frames.sellValue(sel));
            String modulesLine = sel.modules().isEmpty() ? "" : "Its modules will be moved to Your modules.";
            if (m.unique != null) modulesLine = ("This frame is one of a kind, so you won't be able to get another one. " + modulesLine).trim();
            float bw = (sheetW - 10f) / 2f;
            // 0.27.0 (FZ-110): not while embarked crew live in its Quarters.
            String stay = Workshop.cannotLeave(sel);
            button("sell", sellCap, sx, sy, bw, 30f, merchantHere && stay == null);
            if (!merchantHere) tip(sx, sy, bw, 30f, "You can only sell it while docked at a market with a frame merchant.");
            else if (stay != null) tip(sx, sy, bw, 30f, stay);
            else if (!modulesLine.isEmpty()) tip(sx, sy, bw, 30f, modulesLine);
            String destroyCap = "destroy".equals(armed) ? "Click again to destroy" : "Destroy";
            button("destroy", destroyCap, sx + bw + 10f, sy, bw, 30f, stay == null);
            if (stay != null) tip(sx + bw + 10f, sy, bw, 30f, stay);
            else if (!modulesLine.isEmpty()) tip(sx + bw + 10f, sy, bw, 30f, modulesLine);
        }

        // 0.22.0 (the author: "add a way to sort by weight (current, with modules)"): Weight, lightest is best.
        private static final String[] SORT_NAMES = {"Tier", "Size", "Weight", "Efficiency", "Stealth", "Maintenance",
                "Engines"};
        private static final String[] SORT_PROPS = {null, null, null, Catalog.FUEL, Catalog.STEALTH, Catalog.MAINTENANCE,
                Catalog.ENGINES};
        /** Kept while the game runs: the order of Your frames and whether the best come first. */
        private static int frameSort;
        private static boolean sortBest = true;

        /** Your frames in the chosen order, ties by name. */
        private List<Frame> sortedFrames() {
            List<Frame> out = new java.util.ArrayList<>(Frames.owned());
            java.util.Comparator<Frame> by;
            if (frameSort == 0) {
                by = java.util.Comparator.comparingInt(f -> f.model() == null ? 0 : f.model().tier);
            } else if (frameSort == 1) {
                by = java.util.Comparator.comparingInt(fromzero.flotilla.Grid::cells);
            } else if (frameSort == 2) {
                by = java.util.Comparator.comparingDouble(f -> -fromzero.flotilla.Flotilla.weight(f));
            } else {
                String prop = SORT_PROPS[frameSort];
                by = java.util.Comparator.comparingInt(f -> f.grade(prop));
            }
            if (sortBest) by = by.reversed();
            out.sort(by.thenComparing(f -> f.name == null ? "" : f.name));
            return out;
        }

        private void sellOrDestroy(String what) {
            Frame f = selected();
            if (f == null) return;
            if (!what.equals(armed)) {
                armed = what;
                return;
            }
            armed = null;
            if (Workshop.cannotLeave(f) != null) return;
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
            // 0.25.1 (FZ-103): four colonies at a time; the wheel shows the others.
            yardsFirst = Math.max(0, Math.min(yardsFirst, yards.size() - YARDS_SHOWN));
            int lastYard = Math.min(yards.size(), yardsFirst + YARDS_SHOWN);
            yardsBottom = -1f;
            jobsTop = -1f;
            for (int i = yardsFirst; i < lastYard; i++) {
                MarketAPI m = yards.get(i);
                toggle("yard:" + i, m.getName(), M, y, LIST_W, 28f, i == yardIndex);
                Catalog.YardBonus b = Yards.bonus(m);
                String head = m.getName() + " can build frames up to tier " + Catalog.roman(Yards.maxTier(m)) + ".";
                if (b == null) {
                    tip(M, y, LIST_W, 28f, head);
                } else {
                    tip(M, y, LIST_W, 28f, head, "Frames built here: " + Canvas.green("every grade +" + b.grades) + (b.goodTraits > 0 ? ", "
                            + Canvas.green(b.goodTraits + " good trait" + (b.goodTraits > 1 ? "s" : "")) : "") + ".");
                }
                y += 32f;
            }
            if (yards.size() > YARDS_SHOWN) {
                text((yardsFirst + 1) + " to " + lastYard + " of " + yards.size() + " colonies (scroll for more)", Misc.getGrayColor(),
                        M, y, LIST_W);
                y += 20f;
                yardsBottom = y;
            }
            if (yard == null) {
                // 0.7.0 (the author: "this text is clipping tier 1 crate"): it wraps, so the list goes under it.
                com.fs.starfarer.api.ui.LabelAPI none = text("You don't own a colony with Heavy Industry.",
                        Misc.getGrayColor(), M, y, LIST_W);
                y += Math.max(18f, none.autoSizeToWidth(LIST_W).getHeight());
            }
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
                text("Tier " + Catalog.tierName(m) + "   " + m.name, ok ? Misc.getTextColor() : Misc.getGrayColor(), M + 10f, ry + 8f,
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
            panelBox(sx - 8f, TOP - 8f, sheetW + 16f, bottom - TOP + 8f);
            heading(sel.name, sx, sy + 3f, sheetW);
            sy += 40f;
            Catalog.YardBonus b = Yards.bonus(yard);
            // 0.6.0 (FZ-54): who builds it, the colony's yard or a hired foreman; the sheet shows both bonuses.
            if (!builders().contains(orderForeman)) orderForeman = null;
            Foremen.Def fd = Foremen.def(orderForeman);
            java.util.Map<String, Integer> steps = Yards.steps(b, fd);
            sy = FrameCard.sheet(this, sx, sy, sheetW, sel, null, steps.isEmpty() ? null : steps, null);
            if (b != null && b.goodTraits > 0) {
                marked(Canvas.green("+" + b.goodTraits + " good trait" + (b.goodTraits > 1 ? "s" : "")),
                        Misc.getTextColor(), sx, sy, sheetW);
                sy += 22f;
            }
            label("Built by", Misc.getGrayColor(), sx, sy + 4f, 70f, 20f, Alignment.LMID, Fonts.DEFAULT_SMALL);
            boolean choice = builders().size() > 1;
            button("builder_prev", "<", sx + 72f, sy, 30f, 28f, choice);
            label(fd == null ? "Colony yard" : fd.name(), fd == null ? Misc.getTextColor() : GOLD, sx + 106f, sy + 4f,
                    sheetW - 146f, 20f, Alignment.MID, Fonts.DEFAULT_SMALL);
            button("builder_next", ">", sx + sheetW - 30f, sy, 30f, 28f, choice);
            if (fd != null) tip(sx + 106f, sy, sheetW - 146f, 28f, fd.name(), Canvas.green(fd.perk));
            else tip(sx + 106f, sy, sheetW - 146f, 28f, "The colony's own yard builds one frame at a time.");
            sy += 34f;
            if (fd != null) {
                // A long bonus wraps: measure it so the costs sit under it.
                com.fs.starfarer.api.ui.LabelAPI perk = marked(Canvas.green(fd.perk), Misc.getTextColor(), sx, sy,
                        sheetW);
                sy += Math.max(18f, perk.autoSizeToWidth(sheetW).getHeight()) + 4f;
            }
            // 0.27.0 (FZ-111): the frame it takes over from.
            if (!replaceIds().contains(orderReplaces)) orderReplaces = null;
            Frame old = Frames.find(orderReplaces);
            label("Replaces", Misc.getGrayColor(), sx, sy + 4f, 70f, 20f, Alignment.LMID, Fonts.DEFAULT_SMALL);
            boolean any = replaceIds().size() > 1;
            button("replace_prev", "<", sx + 72f, sy, 30f, 28f, any);
            label(old == null ? "Nothing" : (old.model() == null ? "" : old.model().name + " ") + old.name,
                    old == null ? Misc.getTextColor() : GOLD, sx + 106f, sy + 4f, sheetW - 146f, 20f, Alignment.MID,
                    Fonts.DEFAULT_SMALL);
            button("replace_next", ">", sx + sheetW - 30f, sy, 30f, 28f, any);
            if (old == null) {
                tip(sx + 106f, sy, sheetW - 146f, 28f, "Pick one of your frames here and the new one will replace it, so you won't"
                        + " need room for another frame.");
            } else {
                tip(sx + 106f, sy, sheetW - 146f, 28f, "You can keep using it until the new frame is ready.",
                        "After that, its modules, crew, captain and decisions move to the new frame, and the old one is sold with its fittings for "
                                + Misc.getDGSCredits(Yards.replacedValue(old)) + ".");
            }
            sy += 34f;
            Requirements cost = Yards.orderCost(sel, fd);
            sy += FrameCard.costIcons(this, cost, GamePlayer.INSTANCE, sx, sy, sheetW) + 4f;
            String why = Yards.cannotOrder(sel, yard, orderForeman, orderReplaces);
            button("order", "Order (" + Yards.orderDays(sel, fd, yard) + " days)", sx, sy, sheetW, 30f, why == null);
            if (why != null) tip(sx, sy, sheetW, 30f, why);
            sy += 42f;

            List<Job> jobs = new java.util.ArrayList<>(State.get().jobs());
            jobs.removeIf(j -> !j.isOrder());
            if (jobs.isEmpty()) return;
            heading("Orders", sx, sy, sheetW);
            sy += 28f;
            // 0.25.1 (FZ-103): more orders than fit scroll.
            int rows = Math.max(1, (int) ((bottom - sy) / 46f));
            if (jobs.size() > rows) rows = Math.max(1, (int) ((bottom - sy - 18f) / 46f));
            jobsFirst = Math.max(0, Math.min(jobsFirst, jobs.size() - rows));
            int lastJob = Math.min(jobs.size(), jobsFirst + rows);
            if (jobs.size() > rows) {
                jobsX = sx;
                jobsTop = sy;
                text((jobsFirst + 1) + " to " + lastJob + " of " + jobs.size() + " (scroll for more)", Misc.getGrayColor(), sx,
                        sy + rows * 46f, sheetW);
            }
            for (Job j : jobs.subList(jobsFirst, lastJob)) {
                box(sx, sy, sheetW, 42f, ROW, CARD_EDGE);
                text(Yards.describe(j), sx + 8f, sy + 3f, sheetW - 100f);
                // 0.25.1 (FZ-103): an order nobody works on says so and can be cancelled.
                boolean stopped = Yards.stopped(j);
                String status = stopped ? "Stopped on day " + j.done + " of " + j.days
                        : Yards.working(j) ? "Day " + j.done + " of " + j.days
                        : "Waiting. It will be done in " + Yards.daysLeft(j) + " days";
                if (j.replaced() != null) status += ", replaces " + j.replaced().name;
                text(status, stopped ? Misc.getNegativeHighlightColor() : Misc.getGrayColor(), sx + 8f, sy + 21f, sheetW - 100f);
                if (stopped) tip(sx, sy, sheetW - 96f, 42f, "The colony building it is gone or doesn't have Heavy Industry anymore.");
                if (j.done == 0 || stopped) {
                    button("cancel:" + j.id, "Cancel", sx + sheetW - 88f, sy + 7f, 80f, 28f, true);
                    tip(sx + sheetW - 88f, sy + 7f, 80f, 28f, "You'll get back everything you paid.");
                }
                sy += 46f;
            }
        }

        // ---- Foremen (0.6.0, FZ-54: "a separate tab like Landlordsector headhunters") ----

        private static final float FOREMAN_H = 86f;

        /** "Module Fab (S) on the Barge Whirlwind". */
        private static String fabName(Module fab) {
            Frame f = Workshop.frameOf(fab);
            return fab.type().name + (f == null ? "" : " on the " + f.model().name + " " + f.name);
        }

        /** What the Module Fab they run builds: "Hauler (S), 5 days left", or "it has nothing to build". */
        private static String fabWork(Module fab) {
            List<String> out = new java.util.ArrayList<>();
            for (fromzero.flotilla.Build b : State.get().builds()) {
                if (!fab.id.equals(b.fab) || b.type() == null) continue;
                float days = Workshop.daysLeft(b);
                out.add(b.type().name + (Float.isInfinite(days) ? "" : ", " + (int) Math.ceil(days) + " days left"));
            }
            return out.isEmpty() ? "it has nothing to build" : "building " + String.join("; ", out);
        }

        /**
         * Every foreman in this game as a card, the hired ones first: portrait, name and world, their bonus, what they
         * build now, and the hire price. One not hired is gray; they are hired by talking to them on their world.
         */
        private void buildForemen() {
            List<Foremen.Def> list = Foremen.shown();
            if (list.isEmpty()) {
                text("The foremen's home worlds don't exist in this sector.", Misc.getGrayColor(), M, TOP + 4f, width - 2 * M);
                return;
            }
            float w = Math.min(width - 2 * M, 1100f);
            float bottom = height - 60f;
            int fit = Math.max(1, (int) ((bottom - TOP + 6f) / (FOREMAN_H + 6f)));
            foremenSkip = Math.max(0, Math.min(foremenSkip, list.size() - fit));
            int last = Math.min(list.size(), foremenSkip + fit);
            for (int i = foremenSkip; i < last; i++) {
                foremanCard(list.get(i), M, TOP + (i - foremenSkip) * (FOREMAN_H + 6f), w);
            }
            if (list.size() > fit) {
                text((foremenSkip + 1) + " to " + last + " of " + list.size(), Misc.getGrayColor(),
                        M, TOP + fit * (FOREMAN_H + 6f), w);
            }
        }

        private void foremanCard(Foremen.Def d, float x, float y, float w) {
            boolean hired = Foremen.isHired(d.id);
            box(x, y, w, FOREMAN_H, hired ? CARD : ROW, hired ? GOLD : CARD_EDGE);
            String portrait = Foremen.portraitPath(d);
            Foremen.Foreman s = Foremen.get(d.id);
            if (portrait == null && s != null && s.person != null) portrait = s.person.getPortraitSprite();
            if (portrait != null) picture(portrait, x + 6f, y + 6f, 54f, 54f);
            float tx = x + 68f;
            float pw = 200f;
            float bw = 220f;
            float hw = w - 80f - bw - (hired ? 0f : pw);
            MarketAPI home = Foremen.homeMarket(d);
            String world = home != null ? home.getName() : null;
            com.fs.starfarer.api.ui.LabelAPI nl = text(d.name() + (world != null ? ", " + world : ""),
                    hired ? Misc.getTextColor() : Misc.getGrayColor(), tx, y + 4f, hw);
            if (world != null && home.getFaction() != null) {
                nl.setHighlight(world);
                nl.setHighlightColors(home.getFaction().getBaseUIColor());
            }
            marked(hired ? Canvas.green(d.perk) : d.perk, hired ? Misc.getTextColor() : Misc.getGrayColor(), tx, y + 23f,
                    hw);
            // 0.27.0 (FZ-113): their bonus while they run a Module Fab.
            marked(hired ? Canvas.green(d.fab.perk) : d.fab.perk, hired ? Misc.getTextColor() : Misc.getGrayColor(), tx,
                    y + 42f, hw);
            String status;
            Module fab = hired ? Foremen.fabOf(d.id) : null;
            if (hired) {
                Job j = Foremen.workingOn(d.id);
                int queued = Foremen.queued(d.id);
                status = j == null ? fab == null ? "Not working on anything" : "Running the " + fabName(fab) + ": " + fabWork(fab)
                        : "Building: " + Yards.describe(j).replace(", " + d.name(), "") + ", "
                        + (Yards.stopped(j) ? "stopped" : Yards.daysLeft(j) + " days left") + (queued > 1 ? ", " + (queued - 1) + " more waiting" : "");
            } else {
                status = "";
            }
            text(status, Misc.getGrayColor(), tx, y + 62f, hw);
            float px = x + w - 16f - bw - pw;
            String fee = Misc.getDGSCredits(d.hire);
            if (!hired) {
                com.fs.starfarer.api.ui.LabelAPI hl = text("Hire: " + fee, Misc.getTextColor(), px, y + 33f, pw);
                hl.setHighlight(fee);
                hl.setHighlightColors(Misc.getHighlightColor());
            }
            float bx = x + w - 8f - bw;
            if (!hired) {
                button("hireforeman:" + d.id, "Hire on " + (world != null ? world : "their world"), bx, y + 29f, bw, 28f,
                        false);
                tip(bx, y + 29f, bw, 28f, d.name(), "To hire " + d.name() + ", talk to them through the comm directory of "
                        + (world != null ? world : "their world") + ".");
            } else {
                button("foreman_order:" + d.id, "Order a frame", bx, y + 11f, bw, 28f, true);
                tip(bx, y + 11f, bw, 28f, "Opens the Order frames tab with " + d.name() + " picked as the builder.");
                boolean any = !Foremen.fabsFor(d.id).isEmpty();
                button("foreman_fab:" + d.id, fab == null ? "Run a Module Fab" : "Module Fab: " + Workshop.frameOf(fab).name,
                        bx, y + 47f, bw, 28f, any);
                tip(bx, y + 47f, bw, 28f, fab == null ? d.name() + " isn't running a Module Fab."
                                : d.name() + " is running the " + fabName(fab) + ".",
                        "A Module Fab run by " + d.name() + " doesn't need any crew. While " + d.name()
                                + " is building a frame, the crew have to run it again.",
                        any ? "Click to switch to your next free Module Fab, or to none."
                                : "You don't have a free Module Fab on any of your frames.");
            }
        }

        private void order() {
            List<MarketAPI> yards = Yards.yards();
            MarketAPI yard = yard(yards);
            Catalog.Model m = selectedModel(Yards.orderable());
            if (m == null) return;
            Job j = Yards.order(m, yard, orderForeman, orderReplaces);
            if (j == null) {
                say("The order couldn't be placed.", Misc.getNegativeHighlightColor());
                return;
            }
            orderReplaces = null;
            say("Ordered a " + m.name + " at " + yard.getName() + ".", Misc.getPositiveHighlightColor());
        }

        private void cancel(String jobId) {
            for (Job j : State.get().jobs()) {
                if (j.id.equals(jobId)) {
                    if (Yards.cancel(j)) say("Cancelled. You got back everything you paid." + GamePlayer.backAt(Yards.backAt), Misc.getPositiveHighlightColor());
                    return;
                }
            }
        }
    }
}
