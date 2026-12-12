package fromzero.yard;

import java.util.HashMap;
import java.util.Map;

/**
 * Frame-wright work: a frame ordered at one of your colonies, or one improvement to a frame. In the save: keep field
 * names.
 */
public class Job {

    public static final String ORDER = "order";
    public static final String IMPROVE = "improve";

    public String id;
    public String kind;
    /** The model ordered (orders). */
    public String model;
    /** The frame improved (improvements). */
    public String frameId;
    /** The property raised (improvements). */
    public String property;
    /** The colony that builds it (orders). */
    public String marketId;
    public int days;
    /** Days of work done. 0 means it has not started and can be cancelled for everything back. */
    public int done;
    /** What was paid, given back if it is cancelled before it starts. */
    public float paidCredits;
    public Map<String, Float> paidGoods;
    public Map<String, Integer> paidItems;

    public Map<String, Float> paidGoods() {
        if (paidGoods == null) paidGoods = new HashMap<>();
        return paidGoods;
    }

    public Map<String, Integer> paidItems() {
        if (paidItems == null) paidItems = new HashMap<>();
        return paidItems;
    }

    public boolean isOrder() {
        return ORDER.equals(kind);
    }
}
