package fromzero.flotilla;

/**
 * 0.14.0 (FZ-26): one docking's trade by the frames' stores, for the Stores page's trade log. In the save: keep field
 * names. Plain words only (what was bought and sold), never text from outside the game.
 */
public class TradeEntry {

    /** Clock timestamp of the docking. */
    public long at;
    public String market;
    /** Such as "12 food, 4 domestic goods", or empty. */
    public String bought;
    public float spent;
    public String sold;
    public float earned;
}
