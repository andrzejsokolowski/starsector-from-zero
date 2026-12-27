package fromzero.flotilla;

import java.util.HashMap;
import java.util.Map;

/** A module being built into a frame by the embarked crew. In the save: keep field names. */
public class Build {

    public String id;
    public String frameId;
    public String type;
    /** Crew-days of work done. 0 means it has not started and can be cancelled for everything back. */
    public float done;
    public float paidCredits;
    public Map<String, Float> paidGoods;
    public Map<String, Integer> paidItems;
    /** 1.12.0 (FZ-144): what was paid out of a market's storage, or null (always null in older saves). */
    public fromzero.req.Taken taken;
    /** 0.5.0: the fabricator module working on it, or null while it waits. */
    public String fab;

    public Map<String, Float> paidGoods() {
        if (paidGoods == null) paidGoods = new HashMap<>();
        return paidGoods;
    }

    public Map<String, Integer> paidItems() {
        if (paidItems == null) paidItems = new HashMap<>();
        return paidItems;
    }

    public Modules.Type type() {
        return Modules.get().type(type);
    }
}
