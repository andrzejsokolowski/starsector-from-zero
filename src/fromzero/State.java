package fromzero;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;

import fromzero.frames.Frame;
import fromzero.shop.Shop;
import fromzero.yard.Job;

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

    /** 0.2.0: the frames the player owns, in the order they came. */
    private List<Frame> frames;

    /** 0.2.0: counts kept by {@link Feats}. */
    private Map<String, Long> feats;

    /** 0.2.0: frame-wright crews hired. */
    private int crews;

    /** 0.2.0: frame orders and improvements, first in line first. */
    private List<Job> jobs;

    /** 0.2.0: frame merchants and what they sell, by market id. */
    private Map<String, Shop> shops;

    /** 0.2.0: frame-wright foremen, by market id. */
    private Map<String, PersonAPI> foremen;

    /** 0.3.0: embarked crew units on the flotilla. */
    private int embarked;

    /** 0.3.0: modules being built by the embarked crew, first in line first. */
    private List<fromzero.flotilla.Build> builds;

    /** 0.3.0: true once this game has handed out its starting frame. */
    private boolean flotillaGiven;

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

    public List<Frame> frames() {
        if (frames == null) frames = new ArrayList<>();
        return frames;
    }

    public Map<String, Long> feats() {
        if (feats == null) feats = new HashMap<>();
        return feats;
    }

    public int getCrews() {
        return crews;
    }

    public void setCrews(int crews) {
        this.crews = crews;
    }

    public List<Job> jobs() {
        if (jobs == null) jobs = new ArrayList<>();
        return jobs;
    }

    public Map<String, Shop> shops() {
        if (shops == null) shops = new HashMap<>();
        return shops;
    }

    public Map<String, PersonAPI> foremen() {
        if (foremen == null) foremen = new HashMap<>();
        return foremen;
    }

    public int getEmbarked() {
        return embarked;
    }

    public void setEmbarked(int units) {
        embarked = Math.max(0, units);
    }

    public List<fromzero.flotilla.Build> builds() {
        if (builds == null) builds = new ArrayList<>();
        return builds;
    }

    public boolean isFlotillaGiven() {
        return flotillaGiven;
    }

    public void setFlotillaGiven(boolean given) {
        flotillaGiven = given;
    }

    /** 0.4.0: built modules on no frame (Your modules). */
    private List<fromzero.flotilla.Module> stock;

    public List<fromzero.flotilla.Module> stock() {
        if (stock == null) stock = new ArrayList<>();
        return stock;
    }
}
