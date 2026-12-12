package fromzero.req;

/**
 * What a requirement list reads and takes. {@link GamePlayer} is the real player; the runtime check uses a fake one,
 * so every kind can be checked without a game.
 */
public interface Player {

    float credits();

    void addCredits(float amount);

    /** Units of a commodity in the fleet's cargo. */
    float commodity(String id);

    void addCommodity(String id, float amount);

    String commodityName(String id);

    /** Special or colony items with this id in the fleet's cargo. */
    int items(String id);

    void addItems(String id, int count);

    String itemName(String id);

    int storyPoints();

    /** Spends story points the way the game's story options do, with bonus experience. */
    void spendStoryPoints(int points, String why);

    /** A count kept by {@code fromzero.Feats}. */
    long feat(String key);

    /** A sector memory flag (missions and other mods set these). */
    boolean flag(String key);

    int level();
}
