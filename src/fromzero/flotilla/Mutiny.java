package fromzero.flotilla;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.util.Misc;

import fromzero.State;
import fromzero.frames.Frame;
import fromzero.frames.Frames;

/**
 * 0.12.0 (FZ-27, the author: "at 0, every day passing have an increasing chance of mutiny which can kill some crew or even
 * destroy a frame if left for long enough. Increasing problems with time when unfixed."). Days at 0 stability are counted;
 * each one may bring a mutiny, more likely the longer it lasts. A mutiny kills part of the embarked crew; after
 * frameAfterDays it may also wreck a frame with its modules.
 */
public final class Mutiny {

    private Mutiny() {
    }

    /** What one mutiny did, for the message and the runtime check. */
    public static final class Result {
        public int crewKilled;
        public Frame wrecked;
    }

    /** The chance of a mutiny today after {@code days} days at 0 (0 when stability is above 0). */
    public static float chance(int days) {
        if (days <= 0) return 0f;
        Modules m = Modules.get();
        return Math.min(m.mutinyMaxChance, m.mutinyChancePerDay * days);
    }

    /** Units of embarked crew a mutiny kills: the drawn share of them, at least one while any are aboard. */
    public static int crewLost(int embarked, float share) {
        if (embarked <= 0) return 0;
        return Math.max(1, Math.min(embarked, Math.round(embarked * share)));
    }

    /**
     * One mutiny, the math only: how many units die, and which frame is wrecked (or null). The caller applies it.
     * {@code days} is the days at 0 so far.
     */
    public static Result roll(Random random, int embarked, List<Frame> frames, int days) {
        Modules m = Modules.get();
        Result r = new Result();
        float share = m.mutinyCrewLostMin + random.nextFloat() * (m.mutinyCrewLostMax - m.mutinyCrewLostMin);
        r.crewKilled = crewLost(embarked, share);
        // 0.18.3 (FZ-88): any frame can be wrecked (the Reinforced Bulkheads fitting is gone).
        List<Frame> open = new ArrayList<>(frames);
        if (days >= m.mutinyFrameAfterDays && !open.isEmpty() && random.nextFloat() < m.mutinyFrameChance) {
            r.wrecked = open.get(random.nextInt(open.size()));
        }
        return r;
    }

    // ---- In the game ----

    /**
     * Each day: count the days at 0 and maybe mutiny. Back above 0, the count starts over. 1.10.0 (FZ-140): a rule can make
     * that a higher stability than 0.
     */
    public static void daily() {
        State s = State.get();
        if (Crew.embarked() <= 0 || Stores.stability() > fromzero.RuleHooks.mutinyAt() + 0.0001f) {
            s.setStabilityZeroDays(0);
            return;
        }
        int days = s.stabilityZeroDays() + 1;
        s.setStabilityZeroDays(days);
        // 0.25.0 (FZ-101, Machine discipline): no mutiny while a lab or production module holds an AI core.
        if (fromzero.research.Perks.disciplined(Frames.owned())) return;
        Random random = new Random();
        if (random.nextFloat() >= chance(days)) return;
        apply(roll(random, Crew.embarked(), Frames.owned(), days));
    }

    /** The mutiny's dead leave the frames: spare crew first, then workers from the modules; a wrecked frame is gone. */
    public static void apply(Result r) {
        State s = State.get();
        int dead = Math.min(r.crewKilled, s.getEmbarked());
        int fromWork = Math.max(0, dead - Crew.spare());
        if (fromWork > 0) {
            List<Module> working = new ArrayList<>();
            for (Frame f : Frames.owned()) for (Module m : f.modules()) if (m.assigned > 0) working.add(m);
            for (int i = working.size() - 1; i >= 0 && fromWork > 0; i--) {
                Module m = working.get(i);
                int take = Math.min(m.assigned, fromWork);
                m.assigned -= take;
                fromWork -= take;
            }
        }
        s.setEmbarked(s.getEmbarked() - dead);
        String wreckName = null;
        if (r.wrecked != null && Frames.owned().contains(r.wrecked)) {
            wreckName = r.wrecked.name;
            // Its crew dies with it; its modules (and their AI cores) are lost.
            int aboard = 0;
            for (Module m : r.wrecked.modules()) aboard += m.assigned;
            s.setEmbarked(Math.max(0, s.getEmbarked() - aboard));
            r.wrecked.modules().clear();
            Frames.owned().remove(r.wrecked);
            dead += aboard;
        }
        Workshop.refreshFleet();
        fromzero.Milestones.mark("mutiny");
        if (Global.getSector() == null || Global.getSector().getCampaignUI() == null) return;
        int people = dead * fromzero.Settings.crewUnit();
        String text = "There was a mutiny on your frames. " + Misc.getWithDGS(people) + " crew were killed"
                + (wreckName == null ? "." : ", and the mutineers wrecked the " + wreckName + " with all its modules.");
        Global.getSector().getCampaignUI().addMessage(text, Misc.getNegativeHighlightColor());
    }
}
