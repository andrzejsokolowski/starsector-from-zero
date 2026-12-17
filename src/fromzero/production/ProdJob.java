package fromzero.production;

/**
 * 0.18.0 (FZ-82): one line of the Production queue: so many of one ship hull, weapon or fighter wing. In the save: keep
 * field names.
 */
public class ProdJob {

    public static final String SHIP = "ship";
    public static final String WEAPON = "weapon";
    public static final String WING = "wing";

    public String id;
    /** {@link #SHIP}, {@link #WEAPON} or {@link #WING}. */
    public String kind;
    /** The hull, weapon or wing id. */
    public String spec;
    /** Units still to make, the one being worked on included. */
    public int count;
    /** Credits' worth of work done on the unit being made. */
    public float done;
    /** Credits paid for the unit being made; 0 until a Nanoforge starts it. */
    public float paid;
    /** The Nanoforge module working on it, or null while it waits. */
    public String forge;
}
