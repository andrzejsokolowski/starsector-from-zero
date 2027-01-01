package fromzero.captains;

import com.fs.starfarer.api.characters.PersonAPI;

/**
 * 1.14.0 (FZ-150): one frame captain in this game, hired or waiting on their home market. In the save: keep field names.
 */
public class Captain {

    /** Their id in captains.json. */
    public String id;
    /** The person in the comm directory; null once hired without one (the console command, New Game Plus). */
    public PersonAPI person;
    public String marketId;
    public boolean hired;
    /** The frame they command, or null. */
    public String frameId;
    /** Days in a row they have commanded {@link #daysOn}. */
    public int days;
    public String daysOn;
    /** Lucky Fen: this month's coin, 1 or -1; 0 before the first one. */
    public int coin;

    /** Null for one of a mod that is off now. */
    public CaptainDefs.Def def() {
        return CaptainDefs.get().def(id);
    }

    public String name() {
        CaptainDefs.Def d = def();
        return d == null ? "Captain" : d.name();
    }
}
