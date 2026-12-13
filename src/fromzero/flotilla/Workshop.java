package fromzero.flotilla;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.util.Misc;

import fromzero.Leader;
import fromzero.State;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Frames;
import fromzero.req.GamePlayer;
import fromzero.req.Requirement;

/**
 * Building modules (FZ-18), putting them on frames and taking them off, and moving crew between them (FZ-20). Spare
 * embarked crew builds: all of it works on the first build in line, one crew-day of work per unit per day. 0.4.0: a
 * finished module goes to Your modules ({@link State#stock}); placing and moving work anywhere, only starting a build
 * needs a dock.
 */
public final class Workshop {

    private Workshop() {
    }

    /** Why a module cannot be started now, or null when it can. */
    public static String cannotBuild(Modules.Type t) {
        if (Leader.dock() == null) return "Dock at a market with a spaceport or station to start building.";
        if (!t.cost.met(GamePlayer.INSTANCE)) return "You are missing something on the list.";
        return null;
    }

    public static Build build(Modules.Type t) {
        if (cannotBuild(t) != null || !t.cost.pay(GamePlayer.INSTANCE)) return null;
        Build b = new Build();
        b.id = State.get().newId("build");
        b.type = t.id;
        for (Requirement r : t.cost.list()) {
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
        return b;
    }

    /** Only a build no one has worked on can be cancelled; it gives back everything. */
    public static boolean cancel(Build b) {
        if (b.done > 0f || !State.get().builds().remove(b)) return false;
        GamePlayer p = GamePlayer.INSTANCE;
        p.addCredits(b.paidCredits);
        for (Map.Entry<String, Float> e : b.paidGoods().entrySet()) p.addCommodity(e.getKey(), e.getValue());
        for (Map.Entry<String, Integer> e : b.paidItems().entrySet()) p.addItems(e.getKey(), e.getValue());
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

    /**
     * Puts a module from the stock or from any frame at a place on a frame. Its crew stays with it when it moves between
     * frames. False, and nothing moves, when it does not fit there.
     */
    public static boolean place(Module m, Frame to, int bay, int x, int y, int rot) {
        Modules.Type t = m.type();
        if (t == null || to == null || !Grid.fits(to, t, bay, x, y, rot, m)) return false;
        Frame from = frameOf(m);
        if (from != null) from.modules().remove(m);
        else State.get().stock().remove(m);
        m.bay = bay;
        m.x = x;
        m.y = y;
        m.rot = ((rot % 4) + 4) % 4;
        to.modules().add(m);
        refreshFleet();
        return true;
    }

    /** Takes a module off its frame into the stock. Its crew becomes spare. */
    public static boolean toStock(Module m) {
        Frame from = frameOf(m);
        if (from == null) return false;
        from.modules().remove(m);
        m.assigned = 0;
        State.get().stock().add(m);
        refreshFleet();
        return true;
    }

    /** Every module of a frame that leaves the flotilla goes to the stock (a sold or scrapped frame). */
    public static void emptyFrame(Frame f) {
        for (Module m : new ArrayList<>(f.modules())) {
            m.assigned = 0;
            State.get().stock().add(m);
        }
        f.modules().clear();
    }

    /** Moves crew into (+) or out of (-) a module, within its size and the spare crew. */
    public static void assign(Module m, int delta) {
        Modules.Type t = m.type();
        if (t == null || t.crew <= 0 || frameOf(m) == null) return;
        if (delta > 0) delta = Math.min(delta, Crew.spare());
        m.assigned = Math.max(0, Math.min(t.crew, m.assigned + delta));
        refreshFleet();
    }

    public static int fillAll() {
        int placed = Flotilla.fill(Crew.spare(), Frames.owned());
        if (placed > 0) refreshFleet();
        return placed;
    }

    /** One day of building, by every spare unit, on the first build in line. */
    public static void daily() {
        List<Build> builds = State.get().builds();
        if (builds.isEmpty()) return;
        Build b = builds.get(0);
        Modules.Type t = b.type();
        if (t == null) {
            builds.remove(b);
            return;
        }
        int spare = Crew.spare();
        if (spare <= 0) return;
        b.done += spare;
        if (b.done < t.work) return;
        builds.remove(b);
        Module m = new Module();
        m.id = State.get().newId("module");
        m.type = t.id;
        State.get().stock().add(m);
        Color hl = Misc.getHighlightColor();
        Global.getSoundPlayer().playUISound("ui_cargo_special_industrial_drop", 1f, 1f);
        Global.getSector().getCampaignUI().addMessage("Your crew built a " + t.name + ".", Misc.getTextColor(), t.name,
                t.name, hl, hl);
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
        Frame f = Frames.add(model, null, 0f, "Your first frame");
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
        s.setEmbarked(mods.startEmbarked);
        Flotilla.fill(mods.startEmbarked, Frames.owned());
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
