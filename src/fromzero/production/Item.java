package fromzero.production;

/** 0.18.0 (FZ-82): something the Production page can build: a ship hull, a weapon or a fighter wing the player knows. */
public final class Item {

    /** {@link ProdJob#SHIP}, {@link ProdJob#WEAPON} or {@link ProdJob#WING}. */
    public String kind;
    public String id;
    public String name;
    /** What size of Nanoforge it needs: 0 (S) weapons, wings and frigates, 1 (M) destroyers and cruisers, 2 (L) capitals. */
    public int cls;
    /** "Frigate", "Small", "Wing" and so on. */
    public String size = "";
    /** For sorting by size: frigate 0 to capital 3, small 0 to large 2, wings 0. */
    public int sizeOrder;
    /** "Warship", "Carrier", "Ballistic", "Bomber" and so on. */
    public String type = "";
    /** The design type (manufacturer). */
    public String design = "";
    /** Base value in credits: the work it takes, and what it costs at a Nanoforge with no discount. */
    public float value;
    /** A picture to show, or null. */
    public String sprite;

    public String key() {
        return kind + ":" + id;
    }
}
