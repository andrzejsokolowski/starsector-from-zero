package fromzero.captains;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.util.Misc;

import fromzero.State;

/**
 * 0.11.0 (FZ-65): Landlordsector's headhunters search for frame captains too. A hired headhunter (in Landlordsector)
 * searches for their own fee and days; the captain they find joins the list for hire, rolled with their quality: their
 * bad-trait factor cuts the chance of bad traits, and the best ones find captains with no bad traits and better grades.
 */
public final class Headhunters {

    public static final String LANDLORDSECTOR = "landlordsector";

    private Headhunters() {
    }

    /** One hired headhunter, as Landlordsector has them. */
    public static final class Hunter {
        public String id;
        public String name;
        public float fee;
        public float days;
        /** Landlordsector's bad-trait factor: 1 is plain, lower finds less bad traits. */
        public float bad;
        public boolean best;
        public String portrait;
    }

    /** Your hired headhunters, or none without Landlordsector. */
    public static List<Hunter> hired() {
        List<Hunter> out = new ArrayList<>();
        if (!Global.getSettings().getModManager().isModEnabled(LANDLORDSECTOR)) return out;
        try {
            for (Object[] o : fromzero.compat.LandlordsectorHunters.hired()) {
                Hunter h = new Hunter();
                h.id = (String) o[0];
                h.name = (String) o[1];
                h.fee = ((Number) o[2]).floatValue();
                h.days = ((Number) o[3]).floatValue();
                h.bad = ((Number) o[4]).floatValue();
                h.best = ((Number) o[5]).intValue() != 0;
                h.portrait = (String) o[6];
                out.add(h);
            }
        } catch (Throwable t) {
            // A Landlordsector without these fields: no headhunting, nothing breaks.
            Global.getLogger(Headhunters.class).warn("From Zero: could not read Landlordsector's headhunters", t);
        }
        return out;
    }

    /** The share more chance of good traits a headhunter's bad-trait factor gives (bad 1: none). */
    public static float goodBonus(Hunter h) {
        float good = CaptainDefs.get().goodChance;
        return (1f - good) * (1f - h.bad);
    }

    /** Days left on a headhunter's captain search, or -1 when they are not searching. */
    public static float daysLeft(Hunter h) {
        Long at = State.get().captainSearches().get(h.id);
        if (at == null) return -1f;
        return Math.max(0f, h.days - Global.getSector().getClock().getElapsedDaysSince(at));
    }

    /** Why a search cannot start, or null. */
    public static String cannotSearch(Hunter h) {
        if (daysLeft(h) >= 0f) return "They're already searching.";
        if (Global.getSector().getPlayerFleet().getCargo().getCredits().get() < h.fee) {
            return "You need " + Misc.getDGSCredits(h.fee) + ".";
        }
        return null;
    }

    public static boolean search(Hunter h) {
        if (cannotSearch(h) != null) return false;
        Global.getSector().getPlayerFleet().getCargo().getCredits().subtract(h.fee);
        long now = Global.getSector().getClock().getTimestamp();
        State.get().captainSearches().put(h.id, now == 0L ? 1L : now);
        return true;
    }

    /** Every day: a finished search puts its captain first on the list for hire. */
    public static void daily() {
        Map<String, Long> searches = State.get().captainSearches();
        if (searches.isEmpty()) return;
        List<Hunter> hired = hired();
        for (String id : new ArrayList<>(searches.keySet())) {
            Hunter h = null;
            for (Hunter x : hired) if (x.id.equals(id)) h = x;
            // Let go in Landlordsector (or the mod is off): the search ends with nobody.
            if (h == null) {
                searches.remove(id);
                continue;
            }
            if (daysLeft(h) > 0f) continue;
            searches.remove(id);
            Random random = new Random();
            Captain c = Captains.make(random, goodBonus(h), h.best);
            FactionAPI faction = Global.getSector().getFaction(CaptainDefs.get().faction);
            if (faction != null) {
                PersonAPI p = faction.createRandomPerson(random);
                if (p != null) {
                    p.setRankId("spacer");
                    p.setPostId("fz_frame_captain");
                    c.person = p;
                }
            }
            c.id = State.get().newId("captain");
            Captains.forHire().add(0, c);
            Global.getSector().getCampaignUI().addMessage(h.name + " found a frame captain for you: " + c.name()
                    + ". You can hire them on the Captains page.", Misc.getTextColor(), h.name, c.name(),
                    Misc.getHighlightColor(), Misc.getHighlightColor());
        }
    }
}
