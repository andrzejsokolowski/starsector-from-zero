package fromzero.req;

/**
 * What a requirement list reads and takes. {@link GamePlayer} is the real player; the runtime check uses a fake one,
 * so every kind can be checked without a game.
 */
public interface Player {

    float credits();

    void addCredits(float amount);

    /** Units of a commodity the player can pay with. */
    float commodity(String id);

    void addCommodity(String id, float amount);

    String commodityName(String id);

    /** Special or colony items with this id the player can pay with. */
    int items(String id);

    void addItems(String id, int count);

    String itemName(String id);

    /** 0.21.4: ships of this base hull in the fleet that could be given up (not the flagship, not the leader ship). */
    int ships(String hullId);

    /** Gives up that many of them (their weapons, wings and AI core go to cargo first). */
    void giveUpShips(String hullId, int count);

    /** Adds bare hulls back (a cancelled payment). */
    void addShips(String hullId, int count);

    String hullName(String hullId);

    /** A count kept by {@code fromzero.Feats}. */
    long feat(String key);

    /** A sector memory flag (missions and other mods set these). */
    boolean flag(String key);

    int level();
}
