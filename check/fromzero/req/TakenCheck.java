package fromzero.req;

import java.util.ArrayList;
import java.util.List;

/** 1.12.0 (FZ-144): the runtime check's look at {@link Taken}: only what came from a storage goes back there. */
public final class TakenCheck {

    private TakenCheck() {
    }

    public static Taken of(String marketId, String good, float amount) {
        Taken t = new Taken();
        t.marketId = marketId;
        t.add(Taken.GOOD + good, amount);
        return t;
    }

    public static float back(Taken t, String good, float amount) {
        return t.copy().back(Taken.GOOD + good, amount);
    }

    public static List<String> run() {
        List<String> bad = new ArrayList<>();
        Taken t = new Taken();
        want(bad, "nothing taken", true, t.isEmpty());
        t.add(Taken.GOOD + "metals", 0f);
        want(bad, "nothing written down for 0", true, t.isEmpty());
        t.add(Taken.GOOD + "metals", 300f);
        t.add(Taken.GOOD + "metals", 200f);
        t.add(Taken.ITEM + "metals", 1f);
        Taken copy = t.copy();
        want(bad, "a refund up to what came from there", 400f, copy.back(Taken.GOOD + "metals", 400f));
        want(bad, "the rest of it, not all that was paid", 100f, copy.back(Taken.GOOD + "metals", 400f));
        want(bad, "then nothing", 0f, copy.back(Taken.GOOD + "metals", 400f));
        want(bad, "an item with the same id counts on its own", 1f, copy.back(Taken.ITEM + "metals", 2f));
        want(bad, "a good that never came from there", 0f, copy.back(Taken.GOOD + "food", 5f));
        want(bad, "all of it is back", true, copy.isEmpty());
        want(bad, "a copy leaves the job's own alone", 500f, t.back(Taken.GOOD + "metals", 900f));
        return bad;
    }

    private static void want(List<String> bad, String what, Object want, Object got) {
        if (!want.equals(got)) bad.add("storage: " + what + ": expected " + want + ", got " + got);
    }
}
