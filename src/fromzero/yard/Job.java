package fromzero.yard;

import java.util.HashMap;
import java.util.Map;

/**
 * A frame ordered at one of your colonies (improvements were removed in 0.5.0; their fields stay for older saves). In
 * the save: keep field names.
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
    /** 0.27.0 (FZ-111): the frame (id) the new one takes the place of when it is ready, or null. */
    public String replaces;
    public int days;
    /** Days of work done. 0 means it has not started and can be cancelled for everything back. */
    public int done;
    /** What was paid, given back if it is cancelled before it starts. */
    public float paidCredits;
    public Map<String, Float> paidGoods;
    public Map<String, Integer> paidItems;
    /** 1.12.0 (FZ-144): what was paid out of a market's storage, or null (always null in older saves). */
    public fromzero.req.Taken taken;
    /** 1.16.0 (FZ-156): good traits from the captain in command when it was ordered (Isaura Venn). */
    public int goodTraits;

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

    /** The frame it replaces while that one is still in the fleet, or null. */
    public fromzero.frames.Frame replaced() {
        return fromzero.frames.Frames.find(replaces);
    }
}
