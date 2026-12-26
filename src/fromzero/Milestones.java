package fromzero;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.log4j.Logger;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;

import fromzero.captains.Captain;
import fromzero.captains.CaptainDefs;
import fromzero.flotilla.Crew;
import fromzero.flotilla.Module;
import fromzero.flotilla.RareFinds;
import fromzero.flotilla.Stores;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Frames;
import fromzero.research.Research;
import fromzero.research.ResearchDefs;

/**
 * 1.10.0 (FZ-140): From Zero's achievements. This mod only sets sector memory keys {@code $fz_ach_<key>}, which the rows of
 * data/config/achievements_renewed/achievements.csv read, so it runs the same without Achievements - Renewed. Flags are
 * true; counts only ever go up.
 */
public final class Milestones {

    public static final String PREFIX = "$fz_ach_";
    /** Every key the CSV may name (checked by RuntimeCheck). */
    public static final String[] KEYS = {"frames", "tier", "bought", "built", "nodes", "allNodes", "points", "remnant", "omega",
            "coresBurned", "crew", "made", "gathered", "traded", "shipsBuilt", "capitalBuilt", "unique", "mutiny", "stability",
            "captains", "captainS", "leader", "furniture"};

    private static final Logger LOG = Logger.getLogger(Milestones.class);

    private Milestones() {
    }

    private static MemoryAPI memory() {
        return Global.getSector() == null ? null : Global.getSector().getMemoryWithoutUpdate();
    }

    public static void mark(String key) {
        MemoryAPI m = memory();
        if (m != null) m.set(PREFIX + key, true);
    }

    private static double now(MemoryAPI m, String key) {
        Object o = m.get(PREFIX + key);
        return o instanceof Number ? ((Number) o).doubleValue() : 0.0;
    }

    /** Raises a count to at least {@code n}. */
    public static void atLeast(String key, double n) {
        MemoryAPI m = memory();
        if (m != null && n > now(m, key)) m.set(PREFIX + key, (float) n);
    }

    /** Adds to a count. */
    public static void add(String key, double n) {
        MemoryAPI m = memory();
        if (m != null && n > 0.0) m.set(PREFIX + key, (float) (now(m, key) + n));
    }

    /** Every day: what the campaign looks like now. */
    public static void scan() {
        try {
            atLeast("leader", fromzero.leader.Upgrade.top());
            if (Settings.shipHalf()) atLeast("furniture", fromzero.cabin.Cabin.placed().size());
            if (!Settings.logisticsHalf()) return;
            List<Frame> frames = Frames.owned();
            atLeast("frames", frames.size());
            for (Frame f : frames) {
                Catalog.Model m = f.model();
                if (m != null) atLeast("tier", m.tier);
            }
            atLeast("nodes", Research.doneCount());
            boolean all = true;
            for (ResearchDefs.Node n : ResearchDefs.get().nodes.values()) if (Research.shown(n.branch) && !Research.isDone(n.id)) all = false;
            if (all) mark("allNodes");
            atLeast("points", Research.pointsPerDay());
            for (ResearchDefs.Ring r : ResearchDefs.get().rings) {
                // One that a rule opens doesn't count.
                if (r.index > RuleHooks.openTiers() && ("remnant".equals(r.id) || "omega".equals(r.id)) && Research.ringOpen(r)) mark(r.id);
            }
            atLeast("crew", Crew.embarked());
            if (Crew.embarked() > 0) atLeast("stability", Stores.stability());
            CaptainDefs defs = CaptainDefs.get();
            int top = defs.grades.size() - 1;
            for (Captain c : State.get().captains()) {
                if (c.piloting >= top || c.operations >= top || c.charisma >= top) mark("captainS");
            }
            Set<String> held = new HashSet<>();
            for (fromzero.flotilla.Modules.Type t : fromzero.flotilla.Modules.get().allTypes()) {
                if (t.rare && RareFinds.held(t.id)) held.add(t.id);
            }
            atLeast("unique", held.size());
        } catch (RuntimeException e) {
            LOG.error("From Zero: the achievements could not be counted", e);
        }
    }
}
