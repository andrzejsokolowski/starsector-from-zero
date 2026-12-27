package fromzero.flotilla;

/**
 * A built module: on a frame (in its {@code modules}) or in Your modules ({@code State.stock}). In the save: keep field
 * names.
 */
public class Module {

    public String id;
    /** Module type id in modules.json. */
    public String type;
    /** Embarked crew units working in it. Always 0 in the stock. */
    public int assigned;
    /** 0.4.0: where it sits on its frame: the bay, the top left cell of its turned shape, and turns of 90 degrees. */
    public int bay;
    public int x;
    public int y;
    public int rot;
    /** 0.12.0 (FZ-67): the AI core in it (commodity id), or null. Labs and production modules only. */
    public String core;
    /** 1.4.0 (FZ-126): days of research its AI core has worked in a lab; at 0 it is as good as new. */
    public int coreDays;
    /** 0.27.0 (FZ-110): the colony item in it (special item id), or null. Production and gathering modules only. */
    public String item;
    /** 0.27.0 (FZ-113): the foreman who built it (their id), or null, and the share more or less it weighs and does. */
    public String builtBy;
    public float weightShare;
    public float amountShare;
    /** 0.28.0 (FZ-116): the shares of its metals and heavy machinery that came back when it was finished. */
    public float metalsBack;
    public float machineryBack;
    /** 0.24.0 (FZ-100, Grown modules): whole months on its current frame (0 in the stock; moving it starts over). */
    public int months;
    /** 1.9.0 (FZ-138): switched over to its type's second goods: a refinery that makes transplutonics. */
    public boolean alt;
    /**
     * 1.12.0 (FZ-144): set while its AI core or colony item came out of a market's storage, so that trying one after the other
     * there does not leave them all in the cargo. Not in the save.
     */
    public transient fromzero.req.Taken coreFrom;
    public transient fromzero.req.Taken itemFrom;

    public Modules.Type type() {
        return Modules.get().type(type);
    }

    /** 1.9.0 (FZ-138): what it uses and makes as it is switched now. */
    public java.util.Map<String, Float> uses() {
        return type().uses(alt);
    }

    public java.util.Map<String, Float> makes() {
        return type().makes(alt);
    }

    /** What it weighs: its type's weight, less or more when a foreman built it (0.27.0). */
    public float weight() {
        Modules.Type t = type();
        return t == null ? 0f : weightShare == 0f ? t.weight : Math.round(t.weight * (1f + weightShare));
    }

    /** Its place, crew and months, for {@link #back}. */
    int[] where() {
        return new int[] {bay, x, y, rot, assigned, months};
    }

    /** Puts back what {@link #where} read. */
    void back(int[] w) {
        bay = w[0];
        x = w[1];
        y = w[2];
        rot = w[3];
        assigned = w[4];
        months = w[5];
    }

    /** The cells it covers in its bay. */
    public int[][] cells() {
        Modules.Type t = type();
        if (t == null) return new int[0][];
        int[][] c = t.cells(rot);
        for (int[] p : c) {
            p[0] += x;
            p[1] += y;
        }
        return c;
    }
}
