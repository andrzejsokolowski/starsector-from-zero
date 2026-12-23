package fromzero.frames;

import java.util.ArrayList;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.util.Misc;

import fromzero.Leader;
import fromzero.State;
import fromzero.req.GamePlayer;
import fromzero.req.Requirements;

/**
 * 0.14.0 (FZ-31, the design: "the drive bubble caps the highest frame tier the flotilla can hold ... upgrading it costs
 * steeply scaling materials and a list of requirements where you complete a few"): the bubble's classes, from
 * frames.json {@code bubble}. Class 1 holds frames up to {@code startTier}; each class after it has its own top tier
 * and cost. The cap stops buying and ordering bigger frames; frames you have are never taken away.
 */
public final class Bubble {

    /** One class past the first: the top tier it holds and what it costs to reach. */
    public static final class Cls {
        public int maxTier;
        public Requirements cost;
    }

    public int startTier = 2;
    /** Classes 2, 3 and so on. */
    public final List<Cls> classes = new ArrayList<>();

    private static Bubble current;

    public static Bubble get() {
        if (current == null) throw new IllegalStateException("From Zero: the drive bubble classes are not loaded");
        return current;
    }

    public static void set(Bubble b) {
        current = b;
    }

    public static Bubble parse(JSONObject frames) throws JSONException {
        Bubble b = new Bubble();
        JSONObject o = frames.getJSONObject("bubble");
        b.startTier = o.getInt("startTier");
        JSONArray a = o.getJSONArray("classes");
        int last = b.startTier;
        for (int i = 0; i < a.length(); i++) {
            JSONObject c = a.getJSONObject(i);
            Cls k = new Cls();
            k.maxTier = c.getInt("maxTier");
            String where = "frames.json bubble class " + (i + 2);
            if (k.maxTier <= last) throw new JSONException(where + ": maxTier must grow");
            k.cost = Requirements.parse(c.getJSONArray("cost"), where);
            last = k.maxTier;
            b.classes.add(k);
        }
        return b;
    }

    /** The highest class there is. */
    public int topClass() {
        return 1 + classes.size();
    }

    /** The top frame tier a class holds. */
    public int maxTier(int cls) {
        if (cls <= 1 || classes.isEmpty()) return startTier;
        return classes.get(Math.min(cls, topClass()) - 2).maxTier;
    }

    /** What reaching class {@code cls} costs, or null past the top. */
    public Requirements cost(int cls) {
        if (cls < 2 || cls > topClass()) return null;
        return classes.get(cls - 2).cost;
    }

    // ---- In the game ----

    public static int now() {
        return State.get().bubbleClass();
    }

    public static int maxTierNow() {
        return get().maxTier(now());
    }

    /** Why the fleet can't take a frame of this model, or null when it can. */
    public static String cannotHold(Catalog.Model m) {
        if (m == null || m.tier <= maxTierNow()) return null;
        return "Your drive bubble can only hold frames up to tier " + Catalog.roman(maxTierNow())
                + ". You can upgrade it on the Fleet page.";
    }

    /** Why the bubble can't be upgraded now, or null when it can. */
    public static String cannotUpgrade() {
        Requirements r = get().cost(now() + 1);
        if (r == null) return "Your drive bubble can't be upgraded any further.";
        if (Leader.dock() == null) return "Requires dock.";
        if (!r.met(GamePlayer.INSTANCE)) return "You don't have everything on the list.";
        return null;
    }

    public static boolean upgrade() {
        if (cannotUpgrade() != null) return false;
        if (!get().cost(now() + 1).pay(GamePlayer.INSTANCE)) return false;
        State.get().setBubbleClass(now() + 1);
        if (Global.getSector().getCampaignUI() != null) {
            // 0.18.4 (FZ-81): a tier may add base burn (frames.json bubbleBurn; 0 since 0.18.5).
            String burn = Catalog.get().bubbleBurn > 0f
                    ? " It gives a base burn of " + (int) fromzero.flotilla.Flotilla.bubbleBase(now()) + "." : "";
            Global.getSector().getCampaignUI().addMessage("Your drive bubble is now tier " + Catalog.roman(maxTierNow())
                    + ", so your fleet can hold frames up to tier " + Catalog.roman(maxTierNow()) + "." + burn,
                    Misc.getPositiveHighlightColor());
        }
        return true;
    }
}
