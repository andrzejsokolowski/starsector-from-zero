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

    public boolean isStudy() {
        return STUDY.equals(kind);
    }
}
