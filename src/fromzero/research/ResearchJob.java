package fromzero.research;

/**
 * 0.10.0: one entry of the research queue, a node or a study. In the save: keep field names.
 */
public class ResearchJob {

    public static final String NODE = "node";
    public static final String STUDY = "study";

    /** {@link #NODE} or {@link #STUDY}. */
    public String kind;
    /** The node id, or for a study the ring id. */
    public String id;
    /** For a study: the item id or weapon id that was taken (given back if cancelled before progress). */
    public String took;
    /** For a study: true when {@link #took} is a weapon. */
    public boolean weapon;
    /** 0.17.0 (FZ-79): how many items the study took (0 in older saves reads as 1). */
    public int tookCount;
    /** 0.17.0 (FZ-79): true when {@link #took} is a commodity (Alpha cores for Remnant). */
    public boolean commodity;
    public float progress;
    /** 1.10.0 (FZ-140): the share more or less of its goods a rule made it take: 0 in older saves is the usual cost. */
    public float goodsChange;
    /** 1.12.0 (FZ-144): what was paid out of a market's storage, or null (always null in older saves). */
    public fromzero.req.Taken taken;

    public boolean isStudy() {
        return STUDY.equals(kind);
    }
}
