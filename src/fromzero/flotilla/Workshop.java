package fromzero.flotilla;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.util.Misc;

import fromzero.State;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Frames;
import fromzero.req.GamePlayer;
import fromzero.req.Requirement;

/**
 * Building modules (FZ-18), putting them on frames and taking them off, and moving crew between them (FZ-20). 0.5.0
 * (FZ-50): module fabricators build, each with its own crew, one crew-day of work per unit per day; a finished module
 * goes to Your modules ({@link State#stock}). Placing and moving work anywhere.
 */
public final class Workshop {

    private Workshop() {
    }

    /**
     * Why a module cannot be started now, or null when it can. 0.5.0 (FZ-50): it needs its blueprint and a module
     * fabricator on a frame that builds its size; the fabricator is the build spot, so no dock.
     */
    public static String cannotBuild(Modules.Type t) {
        if (!State.get().blueprints().contains(t.id)) return "You don't have the blueprint for this module.";
        if (!canBeBuilt(t)) return "None of your Module Fabs can build this size.";
        if (!t.cost().met(GamePlayer.INSTANCE)) return "You don't have everything on the list.";
        return null;
    }

    /** Fabricators placed on frames. */
    public static List<Module> fabricators() {
        List<Module> out = new ArrayList<>();
        for (Frame f : Frames.owned()) {
            for (Module m : f.modules()) if (m.type() != null && m.type().isFabricator()) out.add(m);
        }
        return out;
    }

    private static boolean builds(Module fab, Modules.Type t) {
        return Modules.fabricatorBuilds(fab.type(), t);
    }

    public static boolean canBeBuilt(Modules.Type t) {
        for (Module fab : fabricators()) if (builds(fab, t)) return true;
        return false;
    }

    /** The fabricator working on a build, or null while it waits. */
    public static Module fabricatorOf(Build b) {
        if (b.fab == null) return null;
        for (Module fab : fabricators()) if (b.fab.equals(fab.id)) return fab;
        return null;
    }

    /** Days a build still needs at its fabricator's crew; infinite while it waits. */
    public static float daysLeft(Build b) {
        Module fab = fabricatorOf(b);
        return Flotilla.daysLeft(b, fab == null ? 0f : Flotilla.workRate(frameOf(fab), fab) * share(b));
    }

    /** 0.27.0 (FZ-111): days {@code t} takes at the fastest Module Fab at work that builds it, or -1 with none. */
    public static float buildDays(Modules.Type t) {
        float best = 0f;
        for (Module fab : fabricators()) {
            if (!builds(fab, t)) continue;
            fromzero.yard.Foremen.Def d = fromzero.yard.Foremen.runner(fab);
            best = Math.max(best, Flotilla.workRate(frameOf(fab), fab) * (d == null ? 1f : d.fab.speed(t)));
        }
        return best <= 0f ? -1f : fromzero.RuleHooks.oneDay() ? 1f : t.work() / best;
    }

    /** 0.27.0 (FZ-111): why {@code n} of a module can't be started at once, or null when they can. */
    public static String cannotBuild(Modules.Type t, int n) {
        String why = cannotBuild(t);
        if (why != null) return why;
        return t.cost().scaled(n).met(GamePlayer.INSTANCE) ? null : "You can't afford " + n + ".";
    }

    /** 0.27.0 (FZ-111): a build goes to the front of the queue, or one place up. */
    public static void moveUp(Build b, boolean top) {
        moveUp(State.get().builds(), b, top);
        takeWaiting();
    }

    /** Moves {@code e} to the front of the list, or one place up. */
    public static <T> void moveUp(List<T> list, T e, boolean top) {
        int i = list.indexOf(e);
        if (i <= 0) return;
        list.remove(i);
        list.add(top ? 0 : i - 1, e);
    }

    public static Build build(Modules.Type t) {
        fromzero.req.Requirements cost = t.cost();
        if (cannotBuild(t) != null) return null;
        fromzero.req.Taken taken = GamePlayer.INSTANCE.pay(() -> cost.pay(GamePlayer.INSTANCE));
        if (taken == null) return null;
        Build b = new Build();
        if (!taken.isEmpty()) b.taken = taken;
        b.id = State.get().newId("build");
        b.type = t.id;
        for (Requirement r : cost.list()) {
            if (r instanceof Requirement.Credits) b.paidCredits += ((Requirement.Credits) r).amount;
            if (r instanceof Requirement.Commodity) {
                Requirement.Commodity c = (Requirement.Commodity) r;
                Float old = b.paidGoods().get(c.id);
                b.paidGoods().put(c.id, (old == null ? 0f : old) + c.amount);
            }
            if (r instanceof Requirement.Item) {
                Requirement.Item i = (Requirement.Item) r;
                Integer old = b.paidItems().get(i.id);
                b.paidItems().put(i.id, (old == null ? 0 : old) + i.count);
            }
        }
        State.get().builds().add(b);
        takeWaiting();
        return b;
    }

    /** Every fabricator that works and has room takes the first waiting build of a size it builds. */
    private static void takeWaiting() {
        List<Module> able = new ArrayList<>();
        for (Module fab : fabricators()) if (Flotilla.workRate(frameOf(fab), fab) > 0f) able.add(fab);
        // 0.25.0 (FZ-101, Twin assembly): a Module Fab works two builds at once.
        handOut(State.get().builds(), able, fromzero.research.Perks.on("twinAssembly") ? 2 : 1);
        // 0.27.0 (FZ-111): what is being worked on stays first, the waiting ones keep their order.
        State.get().builds().sort(java.util.Comparator.comparing(b -> b.fab == null));
    }

    /**
     * 0.25.1 (FZ-103): which Module Fab builds what. {@code able} are the Module Fabs that work now: a build at any other
     * one (no crew, or off its frame) waits again and keeps its progress. Each takes one build first; second places
     * (Twin assembly) are only filled after that, and a Module Fab left with nothing takes the second build of another.
     * Before, the first Module Fab took two builds at 60% while the next one stood idle.
     */
    public static void handOut(List<Build> builds, List<Module> able, int room) {
        for (Build b : builds) {
            boolean there = false;
            for (Module fab : able) if (fab.id.equals(b.fab)) there = true;
            if (!there) b.fab = null;
        }
        for (int places = 1; places <= room; places++) {
            for (Module fab : able) {
                if (at(builds, fab.id) >= places) continue;
                Build next = null;
                for (Build b : builds) {
                    if (b.fab == null && b.type() != null && builds(fab, b.type())) {
                        next = b;
                        break;
                    }
                }
                for (int i = builds.size() - 1; i >= 0 && next == null && places == 1; i--) {
                    Build b = builds.get(i);
                    if (b.fab != null && b.type() != null && at(builds, b.fab) > 1 && builds(fab, b.type())) next = b;
                }
                if (next != null) next.fab = fab.id;
            }
        }
    }

    /** How many builds this Module Fab has. */
    private static int at(List<Build> builds, String fab) {
        int n = 0;
        for (Build b : builds) if (fab.equals(b.fab)) n++;
        return n;
    }

    /** Twin assembly: each of two builds on one Module Fab goes at this share of its speed. */
    public static final float TWIN_SPEED = 0.6f;

    /**
     * The share of its Module Fab's work a build gets: all of it, or 60% each while two share it (Twin assembly). 0.27.0
     * (FZ-113): more than all of it when the foreman running the Module Fab builds modules like it faster.
     */
    public static float share(Build b) {
        if (b == null || b.fab == null) return 1f;
        int n = 0;
        for (Build o : State.get().builds()) if (b.fab.equals(o.fab)) n++;
        fromzero.yard.Foremen.Def d = fromzero.yard.Foremen.runner(fabricatorOf(b));
        return (n > 1 ? TWIN_SPEED : 1f) * (d == null ? 1f : d.fab.speed(b.type()));
    }

    /** 0.27.0 (FZ-113): a module needs no crew now, or does again: its crew goes back to spare, and builds follow at once. */
    public static void crewChanged() {
        trimCrew();
        takeWaiting();
        refreshFleet();
    }

    /**
     * 0.25.0 (FZ-101, Scrap converters): a module in Your modules taken apart: its metals and heavy machinery go to the
     * stores (what does not fit, to the cargo). Returns what went into the stores, or null when it can't be scrapped.
     * 0.25.1 (FZ-103): its AI core goes back to the cargo first.
     */
    public static Map<String, Float> scrap(Module m) {
        if (m == null || !fromzero.research.Perks.on("scrapConvert") || !State.get().stock().contains(m)) return null;
        // 0.26.0 (FZ-104): a rare module can't be built again, so it can't be scrapped by a misclick either.
        if (m.type() != null && m.type().rare) return null;
        m.coreFrom = null;
        m.itemFrom = null;
        if (m.core != null) Cores.set(m, null);
        if (m.item != null) ColonyItems.set(m, null);
        Map<String, Float> back = scrapValue(m);
        State.get().stock().remove(m);
        Map<String, Float> took = back.isEmpty() ? back : Stores.receive(back);
        for (Map.Entry<String, Float> e : overflow(back, took).entrySet()) {
            GamePlayer.INSTANCE.addCommodity(e.getKey(), e.getValue());
        }
        refreshFleet();
        return took;
    }

    /** 0.25.1 (FZ-103): the whole units of {@code goods} the stores did not take. */
    public static Map<String, Float> overflow(Map<String, Float> goods, Map<String, Float> took) {
        Map<String, Float> out = new java.util.LinkedHashMap<>();
        for (Map.Entry<String, Float> e : goods.entrySet()) {
            float rest = e.getValue() - (took.containsKey(e.getKey()) ? took.get(e.getKey()) : 0f);
            if (rest >= 1f) out.put(e.getKey(), (float) Math.floor(rest));
        }
        return out;
    }

    /** "20 metals in your stores and 10 metals in your cargo", or "" for nothing. */
    public static String whereTo(Map<String, Float> stores, Map<String, Float> cargo) {
        return (stores.isEmpty() ? "" : Extraction.list(stores) + " in your stores")
                + (stores.isEmpty() || cargo.isEmpty() ? "" : " and ")
                + (cargo.isEmpty() ? "" : Extraction.list(cargo) + " in your cargo");
    }

    /**
     * Scrap converters: the metals and heavy machinery a module gives back: its build cost's, less what already came back
     * when it was finished (0.28.0, FZ-116: with Recursive fabs and a foreman, building and scrapping gave back up to 150%).
     */
    public static Map<String, Float> scrapValue(Module m) {
        Map<String, Float> out = new java.util.LinkedHashMap<>();
        Modules.Type t = m.type();
        if (t == null || t.cost == null) return out;
        for (Requirement r : t.cost.list()) {
            if (!(r instanceof Requirement.Commodity)) continue;
            Requirement.Commodity c = (Requirement.Commodity) r;
            boolean metals = com.fs.starfarer.api.impl.campaign.ids.Commodities.METALS.equals(c.id);
            if (!metals && !com.fs.starfarer.api.impl.campaign.ids.Commodities.HEAVY_MACHINERY.equals(c.id)) continue;
            float left = (float) Math.floor(c.amount * fromzero.RuleHooks.worth() * (1f - (metals ? m.metalsBack : m.machineryBack)) + 0.001f);
            if (left >= 1f) out.merge(c.id, left, Float::sum);
        }
        return out;
    }

    /** 0.26.0 (FZ-104): a module of this type goes to Your modules. */
    public static Module give(String typeId) {
        if (Modules.get().type(typeId) == null) return null;
        Module m = new Module();
        m.id = State.get().newId("module");
        m.type = typeId;
        State.get().stock().add(m);
        return m;
    }

    /** 1.12.0 (FZ-144): the market whose storage got goods back from the last {@link #cancel}, or null. */
    public static com.fs.starfarer.api.campaign.econ.MarketAPI backAt;

    /** Only a build no one has worked on can be cancelled; it gives back everything. */
    public static boolean cancel(Build b) {
        if (b.done > 0f || !State.get().builds().remove(b)) return false;
        GamePlayer p = GamePlayer.INSTANCE;
        p.addCredits(b.paidCredits);
        backAt = p.giveBack(b.taken, () -> {
            for (Map.Entry<String, Float> e : b.paidGoods().entrySet()) p.addCommodity(e.getKey(), e.getValue());
            for (Map.Entry<String, Integer> e : b.paidItems().entrySet()) p.addItems(e.getKey(), e.getValue());
        });
        return true;
    }

    /** The frame a module sits on, or null when it is in the stock. */
    public static Frame frameOf(Module m) {
        for (Frame f : Frames.owned()) if (f.modules().contains(m)) return f;
        return null;
    }

    public static Module find(String id) {
        if (id == null) return null;
        for (Frame f : Frames.owned()) for (Module m : f.modules()) if (id.equals(m.id)) return m;
        for (Module m : State.get().stock()) if (id.equals(m.id)) return m;
        return null;
    }

    /** Why the last {@link #placeOver} or {@link #toStock} moved nothing, or null: crew live in the Quarters. */
    public static String refused;

    /** "You'd have too little room...", or null when {@code housing} is room enough for everyone embarked. */
    public static String crewLeft(int embarked, int before, int after) {
        if (after >= embarked || after >= before) return null;
        return "You'd have too little room for your crew. Disembark " + (embarked - after) + " of them first.";
    }

    /**
     * 0.27.0 (FZ-110): a move that would leave embarked crew without a place to live is undone (Quarters could be taken
     * off once the crew was in, for modules that work, and the crew stayed). Crew over the room for another reason
     * (a frame destroyed) does not stop moves that take no room.
     */
    private static boolean housed(java.util.function.BooleanSupplier move) {
        refused = null;
        int embarked = State.get().getEmbarked();
        List<Frame> frames = Frames.owned();
        int before = Flotilla.totals(frames).housing;
        List<List<Module>> were = new ArrayList<>();
        java.util.Map<Module, int[]> at = new java.util.IdentityHashMap<>();
        List<Module> stock = new ArrayList<>(State.get().stock());
        for (Frame f : frames) {
            were.add(new ArrayList<>(f.modules()));
            for (Module m : f.modules()) at.put(m, m.where());
        }
        for (Module m : stock) at.put(m, m.where());
        if (!move.getAsBoolean()) return false;
        refused = crewLeft(embarked, before, Flotilla.totals(frames).housing);
        if (refused == null) return true;
        for (int i = 0; i < frames.size(); i++) {
            frames.get(i).modules().clear();
            frames.get(i).modules().addAll(were.get(i));
        }
        State.get().stock().clear();
        State.get().stock().addAll(stock);
        for (java.util.Map.Entry<Module, int[]> e : at.entrySet()) e.getKey().back(e.getValue());
        refreshFleet();
        return false;
    }

    /**
     * Puts a module from the stock or from any frame at a place on a frame. Its crew stays with it when it moves between
     * frames. False, and nothing moves, when it does not fit there.
     */
    public static boolean place(Module m, Frame to, int bay, int x, int y, int rot) {
        return housed(() -> put(m, to, bay, x, y, rot));
    }

    private static boolean put(Module m, Frame to, int bay, int x, int y, int rot) {
        Modules.Type t = m.type();
        if (t == null || to == null || !Grid.fits(to, t, bay, x, y, rot, m)) return false;
        Frame from = frameOf(m);
        // 0.25.1 (FZ-103): a module scrapped while it was held is gone.
        if (from == null && !State.get().stock().contains(m)) return false;
        if (from != null) from.modules().remove(m);
        else State.get().stock().remove(m);
        java.util.Set<String> old = from == to && m.bay == bay ? cellKeys(m) : null;
        m.bay = bay;
        m.x = x;
        m.y = y;
        m.rot = ((rot % 4) + 4) % 4;
        // 0.24.0 (FZ-100, Grown modules): a module that moves starts growing again. 0.27.0 (FZ-112): not one put back
        // where it was.
        if (old == null || !old.equals(cellKeys(m))) m.months = 0;
        to.modules().add(m);
        refreshFleet();
        return true;
    }

    private static java.util.Set<String> cellKeys(Module m) {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (int[] c : m.cells()) out.add(c[0] + "," + c[1]);
        return out;
    }

    /**
     * 0.5.0 (the author: "I want to be able to overwrite the position of another block"): puts a module where it fits in
     * the bay's cells, sending any module under it to the stock. False, and nothing moves, when it is outside the bay.
     */
    public static boolean placeOver(Module m, Frame to, int bay, int x, int y, int rot) {
        return housed(() -> putOver(m, to, bay, x, y, rot));
    }

    private static boolean putOver(Module m, Frame to, int bay, int x, int y, int rot) {
        Modules.Type t = m.type();
        if (t == null || to == null || !Grid.inBay(to, t, bay, x, y, rot)) return false;
        if (frameOf(m) == null && !State.get().stock().contains(m)) return false;
        for (Module under : Grid.under(to, t, bay, x, y, rot, m)) {
            to.modules().remove(under);
            under.assigned = 0;
            under.months = 0;
            State.get().stock().add(under);
        }
        return put(m, to, bay, x, y, rot);
    }

    /** Takes a module off its frame into the stock. Its crew becomes spare. */
    public static boolean toStock(Module m) {
        return housed(() -> takeOff(m));
    }

    private static boolean takeOff(Module m) {
        Frame from = frameOf(m);
        if (from == null) return false;
        from.modules().remove(m);
        m.assigned = 0;
        m.months = 0;
        State.get().stock().add(m);
        refreshFleet();
        return true;
    }

    /** Every module of a frame that leaves the fleet goes to the stock (a sold or destroyed frame). */
    public static void emptyFrame(Frame f) {
        for (Module m : new ArrayList<>(f.modules())) {
            m.assigned = 0;
            m.months = 0;
            State.get().stock().add(m);
        }
        f.modules().clear();
    }

    /** 0.27.0 (FZ-110): why a frame can't be sold or destroyed now (crew live in its Quarters), or null. */
    public static String cannotLeave(Frame f) {
        List<Frame> rest = new ArrayList<>(Frames.owned());
        rest.remove(f);
        return crewLeft(State.get().getEmbarked(), Flotilla.totals(Frames.owned()).housing, Flotilla.totals(rest).housing);
    }

    /** Moves crew into (+) or out of (-) a module, within its size and the spare crew. */
    public static void assign(Module m, int delta) {
        Modules.Type t = m.type();
        if (t == null || t.crew <= 0 || frameOf(m) == null) return;
        if (delta > 0) delta = Math.min(delta, Crew.spare());
        // 0.25.0 (FZ-101, Drone-assisted crews): no more crew than it needs.
        m.assigned = Math.max(0, Math.min(Math.max(m.assigned, fromzero.research.Perks.crewNeeded(t)), m.assigned + delta));
        refreshFleet();
    }

    public static int fillAll() {
        boolean freed = trimCrew();
        int placed = Flotilla.fill(Crew.spare(), Frames.owned());
        if (placed > 0 || freed) refreshFleet();
        return placed;
    }

    /**
     * 0.25.0 (FZ-101): crew a module no longer needs (Autonomous decks, Drone-assisted crews) go back to spare.
     * True when any did.
     */
    public static boolean trimCrew() {
        boolean freed = false;
        for (Frame f : Frames.owned()) {
            for (Module m : f.modules()) {
                Modules.Type t = m.type();
                if (t == null) continue;
                int keep = fromzero.research.Perks.unmanned(f, m) ? 0 : Math.max(0, fromzero.research.Perks.crewNeeded(t));
                if (m.assigned > keep) {
                    m.assigned = keep;
                    freed = true;
                }
            }
        }
        return freed;
    }

    /**
     * One day of building (0.5.0, FZ-50): every fabricator on a frame works its build, or takes the first waiting one
     * of a size it builds; each of its crew does one crew-day of work. A finished module goes to the stock.
     */
    public static void daily() {
        List<Build> builds = State.get().builds();
        builds.removeIf(b -> b.type() == null);
        if (trimCrew()) refreshFleet();
        takeWaiting();
        for (Module fab : fabricators()) {
            List<Build> works = new ArrayList<>();
            for (Build b : builds) if (fab.id.equals(b.fab)) works.add(b);
            float rate = Flotilla.workRate(frameOf(fab), fab);
            if (works.isEmpty() || rate <= 0f) continue;
            // 0.25.0 (FZ-101, Twin assembly): two builds at once, each at 60%.
            float[] each = new float[works.size()];
            for (int i = 0; i < each.length; i++) each[i] = rate * share(works.get(i));
            fromzero.yard.Foremen.Def foreman = fromzero.yard.Foremen.runner(fab);
            for (int i = 0; i < each.length; i++) {
                Build work = works.get(i);
                work.done += each[i];
                if (work.done < work.type().work()) continue;
                builds.remove(work);
                Modules.Type t = work.type();
                Module m = give(t.id);
                fromzero.Milestones.add("built", 1);
                m.metalsBack = metalsBack(foreman == null ? null : foreman.fab);
                m.machineryBack = machineryBack();
                String free = "";
                if (foreman != null) {
                    m.builtBy = foreman.id;
                    foreman.fab.shape(m, Misc.random.nextFloat());
                    if (fromzero.yard.Foremen.built(foreman) && give(foreman.fab.module) != null) {
                        free = " You also got a free " + Modules.get().type(foreman.fab.module).name + ".";
                    }
                }
                Color hl = Misc.getHighlightColor();
                Global.getSoundPlayer().playUISound("ui_cargo_special_industrial_drop", 1f, 1f);
                // 0.24.0 (FZ-100, Recursive fabs): part of the metals and heavy machinery comes back into the stores.
                // 0.25.1 (FZ-103): what does not fit goes to the cargo.
                Map<String, Float> back = refund(work, foreman == null ? null : foreman.fab);
                float credits = foreman == null ? 0f : Math.round(work.paidCredits * foreman.fab.credits);
                if (credits > 0f) GamePlayer.INSTANCE.addCredits(credits);
                Map<String, Float> took = back.isEmpty() ? back : Stores.receive(back);
                Map<String, Float> rest = overflow(back, took);
                for (Map.Entry<String, Float> e : rest.entrySet()) GamePlayer.INSTANCE.addCommodity(e.getKey(), e.getValue());
                String where = whereTo(took, rest);
                if (credits > 0f) where = Misc.getDGSCredits(credits) + (where.isEmpty() ? "" : " and " + where);
                // 0.27.0 (FZ-111): the last one says so.
                String plus = free + (where.isEmpty() ? "" : " You got back " + where + ".")
                        + (builds.isEmpty() ? " The build queue is empty." : "");
                Global.getSector().getCampaignUI().addMessage((foreman == null ? "Your crew" : foreman.name()) + " built a "
                        + t.name + "." + plus, Misc.getTextColor(), t.name, t.name, hl, hl);
            }
        }
        takeWaiting();
    }

    /** 0.24.0 (FZ-100, Recursive fabs): the metals and heavy machinery a finished build gives back (empty without it). */
    public static Map<String, Float> refund(Build b) {
        return refund(b, null);
    }

    /** 0.27.0 (FZ-113): the same with what the foreman running the Module Fab gives back (null for none). */
    public static Map<String, Float> refund(Build b, fromzero.yard.Foremen.Fab by) {
        Map<String, Float> out = new java.util.LinkedHashMap<>();
        back(b, com.fs.starfarer.api.impl.campaign.ids.Commodities.METALS, metalsBack(by), out);
        back(b, com.fs.starfarer.api.impl.campaign.ids.Commodities.HEAVY_MACHINERY, machineryBack(), out);
        back(b, com.fs.starfarer.api.impl.campaign.ids.Commodities.RARE_METALS, by != null && by.rareMetals ? 1f : 0f, out);
        return out;
    }

    /** The share of a finished module's metals that comes back: Recursive fabs and the foreman who built it (or null). */
    static float metalsBack(fromzero.yard.Foremen.Fab by) {
        return Math.min(1f, machineryBack() + (by == null ? 0f : by.metals));
    }

    static float machineryBack() {
        return Math.max(0f, Math.min(1f, fromzero.research.Research.bonus("buildRefund")));
    }

    private static void back(Build b, String id, float share, Map<String, Float> out) {
        Float paid = b.paidGoods().get(id);
        float n = paid == null ? 0f : (float) Math.floor(paid * Math.min(1f, share) + 0.001f);
        if (n >= 1f) out.put(id, n);
    }

    /** The fleet's cargo, fuel and crew space follow the modules at once. */
    public static void refreshFleet() {
        if (Global.getSector() == null) return;
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet == null) return;
        fleet.getFleetData().setSyncNeeded();
        fleet.getFleetData().syncIfNeeded();
    }

    /** The first game load of a campaign adds the starting frame with its modules and crew (FZ-23). */
    public static void giveStart() {
        State s = State.get();
        if (s.isFlotillaGiven()) return;
        Modules mods = Modules.get();
        Catalog.Model model = Catalog.get().model(mods.startFrame);
        if (model == null) return;
        Frame f = Frames.add(model, null, 0f, null);
        for (Modules.Placed p : mods.startModules) {
            Module m = new Module();
            m.id = s.newId("module");
            m.type = p.type;
            m.bay = p.bay;
            m.x = p.x;
            m.y = p.y;
            m.rot = p.rot;
            if (Grid.fits(f, m.type(), m.bay, m.x, m.y, m.rot, null)) f.modules().add(m);
            else s.stock().add(m);
        }
        // 0.11.0 (the author: "build a second starting frame as well ... a trading post on it"): more frames.
        for (Object[] more : mods.startMoreFrames) {
            Catalog.Model mm = Catalog.get().model((String) more[0]);
            if (mm == null) continue;
            Frame g = Frames.add(mm, null, 0f, null);
            @SuppressWarnings("unchecked")
            List<Modules.Placed> list = (List<Modules.Placed>) more[1];
            for (Modules.Placed p : list) {
                Module m = new Module();
                m.id = s.newId("module");
                m.type = p.type;
                m.bay = p.bay;
                m.x = p.x;
                m.y = p.y;
                m.rot = p.rot;
                if (Grid.fits(g, m.type(), m.bay, m.x, m.y, m.rot, null)) g.modules().add(m);
                else s.stock().add(m);
            }
        }
        // 0.21.8: built modules that start in Your modules (the Trading Post, off the Raft since the author's start loadout).
        for (String id : mods.startSpare) {
            Module m = new Module();
            m.id = s.newId("module");
            m.type = id;
            s.stock().add(m);
        }
        // 0.11.0 (FZ-25): some food and goods in the stores, and their minimums.
        s.stores().putAll(mods.startStock);
        s.stockMin().putAll(mods.startMin);
        s.setEmbarked(mods.startEmbarked);
        Flotilla.fill(mods.startEmbarked, Frames.owned());
        for (String id : mods.startBlueprints) if (!s.blueprints().contains(id)) s.blueprints().add(id);
        fromzero.research.Research.giveStart(s);
        s.setFlotillaGiven(true);
        refreshFleet();
    }

    /**
     * On every load: a module that no longer fits its frame (a changed grid) goes to the stock, so a frame never holds
     * overlapping modules.
     */
    public static void tidy() {
        for (Frame f : Frames.owned()) {
            for (Module m : new ArrayList<>(f.modules())) {
                if (m.type() == null) {
                    f.modules().remove(m);
                } else if (!Grid.fits(f, m.type(), m.bay, m.x, m.y, m.rot, m)) {
                    f.modules().remove(m);
                    m.assigned = 0;
                    State.get().stock().add(m);
                }
            }
        }
        State.get().stock().removeIf(m -> m.type() == null);
        for (Module m : State.get().stock()) m.assigned = 0;
    }
}
