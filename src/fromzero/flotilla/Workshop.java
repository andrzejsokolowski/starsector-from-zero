package fromzero.flotilla;

import java.awt.Color;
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
import fromzero.req.Requirements;

/**
 * Building modules into frames and taking them out (FZ-18), and moving crew between modules (FZ-20). Spare embarked
 * crew builds: all of it works on the first build in line, one crew-day of work per unit per day.
 */
public final class Workshop {

    private Workshop() {
    }

    /** Why a module cannot be started on this frame now, or null when it can. */
    public static String cannotBuild(Frame f, Modules.Type t) {
        if (Leader.dock() == null) return "Dock at a market with a spaceport or station to start building.";
        int free = Flotilla.capacity(f) - Flotilla.usedWeight(f, State.get().builds());
        if (t.weight > free) return "Not enough room: " + f.name + " has " + Math.max(0, free) + " capacity left.";
        if (!t.cost.met(GamePlayer.INSTANCE)) return "You are missing something on the list.";
        return null;
    }

    public static Build build(Frame f, Modules.Type t) {
        if (cannotBuild(f, t) != null || !t.cost.pay(GamePlayer.INSTANCE)) return null;
        Build b = new Build();
        b.id = State.get().newId("build");
        b.frameId = f.id;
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

    public static boolean hasBuilds(Frame f) {
        for (Build b : State.get().builds()) if (f.id.equals(b.frameId)) return true;
        return false;
    }

    /** What taking a module out gives back: a share of its credits. */
    public static float refund(Modules.Type t) {
        return Frames.round(t.cost.credits() * Modules.get().removeRefund);
    }

    /** Takes a module out (only while docked). Its crew becomes spare. */
    public static boolean remove(Frame f, Module m) {
        if (Leader.dock() == null || !f.modules().remove(m)) return false;
        Modules.Type t = m.type();
        if (t != null) GamePlayer.INSTANCE.addCredits(refund(t));
        refreshFleet();
        return true;
    }

    /** Moves crew into (+) or out of (-) a module, within its size and the spare crew. */
    public static void assign(Module m, int delta) {
        Modules.Type t = m.type();
        if (t == null || t.crew <= 0) return;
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
        Frame f = Frames.find(b.frameId);
        Modules.Type t = b.type();
        if (f == null || t == null) {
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
        f.modules().add(m);
        // The builders step straight into the new module.
        m.assigned = Math.min(t.crew, Crew.spare());
        refreshFleet();
        Color hl = Misc.getHighlightColor();
        Global.getSector().getCampaignUI().addMessage("Your crew finished the " + t.name + " on " + f.name + ".",
                Misc.getTextColor(), t.name, f.name, hl, hl);
    }

    /** The fleet's cargo, fuel and crew space follow the modules at once. */
    public static void refreshFleet() {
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
        for (String id : mods.startModules) {
            Modules.Type t = mods.type(id);
            Module m = new Module();
            m.id = s.newId("module");
            m.type = t.id;
            f.modules().add(m);
        }
        s.setEmbarked(mods.startEmbarked);
        Flotilla.fill(mods.startEmbarked, Frames.owned());
        s.setFlotillaGiven(true);
        refreshFleet();
    }

    /** The cost list of a module, for screens. */
    public static Requirements cost(Modules.Type t) {
        return t.cost;
    }
}
