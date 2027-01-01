package fromzero;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.util.Misc;

import fromzero.flotilla.Workshop;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Frames;

/**
 * 1.10.0 (FZ-140): what the rules of Rule Book - Renewed do at one moment, twice a second from CabinWatch: the fleet follows
 * a changed rule at once, and the frame a rule gives arrives once a campaign.
 */
public final class RuleWatch {

    private static String last;

    private RuleWatch() {
    }

    public static void clear() {
        last = null;
    }

    public static void watch() {
        if (!Settings.logisticsHalf()) return;
        String now = RuleHooks.stabilityAdd() + ";" + RuleHooks.furniture() + ";" + RuleHooks.crew(100) + ";" + RuleHooks.stabilityMax()
                + ";" + RuleHooks.stabilityMin() + ";" + RuleHooks.captains();
        if (last != null && !last.equals(now)) Workshop.crewChanged();
        last = now;
        gift();
    }

    /** A frame of the rule's tier, once. It works at once: only buying and building need the tier's research. */
    private static void gift() {
        State s = State.get();
        int tier = RuleHooks.giftTier();
        if (tier <= 0 || s.isRuleFrameGiven() || !s.isFlotillaGiven()) return;
        List<Catalog.Model> models = models(tier);
        if (models.isEmpty()) return;
        s.setRuleFrameGiven(true);
        Catalog.Model model = models.get(new Random().nextInt(models.size()));
        Frame f = Frames.add(model, null, 0f, "A gift from your family");
        Global.getSector().getCampaignUI().addMessage("You got a tier " + Catalog.tierName(model) + " frame: the " + model.name + " " + f.name + ".",
                Misc.getPositiveHighlightColor());
    }

    /** The frames a rule can give: the tier's own ones, no plus and no unique frames. */
    public static List<Catalog.Model> models(int tier) {
        List<Catalog.Model> out = new ArrayList<>();
        for (Catalog.Model m : Catalog.get().modelsOfTier(tier)) if (!m.plus && m.unique == null) out.add(m);
        return out;
    }
}
