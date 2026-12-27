package fromzero.req;

import java.util.HashMap;
import java.util.Map;

/**
 * 1.12.0 (FZ-144): what a payment took out of the storage of the market the fleet was docked at. The job it paid for keeps
 * it, so that cancelling the job puts those goods back there and not into the cargo, wherever the fleet is by then. In the
 * save: keep field names.
 */
public final class Taken {

    /** Goods, items and weapons in {@link #from}, told apart by what their id starts with. */
    static final String GOOD = "good:";
    static final String ITEM = "item:";
    static final String WEAPON = "weapon:";

    /** The market, and its entity for the abandoned stations, which are not in the economy's list. */
    public String marketId;
    public String entityId;
    public Map<String, Float> from;

    private Map<String, Float> from() {
        if (from == null) from = new HashMap<>();
        return from;
    }

    void add(String key, float amount) {
        if (amount > 0f) from().merge(key, amount, Float::sum);
    }

    /** How much of {@code amount} goes back to the storage: never more than came from there. */
    float back(String key, float amount) {
        float left = from().getOrDefault(key, 0f);
        float n = Math.min(left, amount);
        if (n <= 0f) return 0f;
        if (left - n > 0f) from().put(key, left - n);
        else from().remove(key);
        return n;
    }

    public boolean isEmpty() {
        return from().isEmpty();
    }

    Taken copy() {
        Taken t = new Taken();
        t.marketId = marketId;
        t.entityId = entityId;
        t.from().putAll(from());
        return t;
    }
}
