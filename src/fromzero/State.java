package fromzero;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.ShipVariantAPI;

import java.util.Map;

/**
 * Everything From Zero remembers, kept in the sector's persistent data so it is saved with the game.
 * This class is in the save: keep field names, and give new fields a value that works when an older
 * save loads them as 0, false or null.
 */
public final class State {

    public static final String KEY = "from_zero_state";

    /** Next number handed out by {@link #newId(String)}. */
    private long nextId = 1;

    /** Fleet member id of the leader ship, or null before the game has one. */
    private String leaderMemberId;

    /** True once this game has handed out its leader ship. */
    private boolean leaderGiven;

    /** The leader ship as it was the last time it was in the fleet: what Bring it back rebuilds. */
    private ShipVariantAPI leaderSnapshot;

    /** The leader ship's name at that time. */
    private String leaderName;

    /** The state of the current game, made on first use. */
    public static State get() {
        Map<String, Object> data = Global.getSector().getPersistentData();
        Object saved = data.get(KEY);
        if (saved instanceof State) return (State) saved;
        State fresh = new State();
        data.put(KEY, fresh);
        return fresh;
    }

    /** An id no other object of this game has, such as "frame_12". */
    public String newId(String prefix) {
        return prefix + "_" + (nextId++);
    }

    public String getLeaderMemberId() {
        return leaderMemberId;
    }

    public void setLeaderMemberId(String id) {
        leaderMemberId = id;
    }

    public boolean isLeaderGiven() {
        return leaderGiven;
    }

    public void setLeaderGiven(boolean given) {
        leaderGiven = given;
    }

    public ShipVariantAPI getLeaderSnapshot() {
        return leaderSnapshot;
    }

    public String getLeaderName() {
        return leaderName;
    }

    public void setLeaderSnapshot(ShipVariantAPI variant, String name) {
        leaderSnapshot = variant;
        leaderName = name;
    }
}
