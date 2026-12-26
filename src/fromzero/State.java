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

    /**
     * 0.22.0 (the author: "Allow to pick your current ship design from any of the previously unlocked ones"): the highest
     * step of the leader line reached; every step up to it can be picked again.
     */
    private int leaderTop;

    /** 0.2.0: the frames the player owns, in the order they came. */
    private List<Frame> frames;

    /** 0.2.0: counts kept by {@link Feats}. */
    private Map<String, Long> feats;

    /** 0.2.0 to 0.4.0: frame-wright crews hired. Unused since 0.5.0; kept so older saves load. */
    @SuppressWarnings("unused")
    private int crews;

    /** 0.2.0: frame orders, first in line first (0.5.0: each colony works its first one). */
    private List<Job> jobs;

    /** 0.2.0: frame merchants and what they sell, by market id. */
    private Map<String, Shop> shops;

    /** 0.2.0 to 0.4.0: frame-wright foremen, by market id. Unused since 0.5.0; kept so older saves load. */
    @SuppressWarnings("unused")
    private Map<String, PersonAPI> foremen;

    /** 0.3.0: embarked crew units on the flotilla. */
    private int embarked;

    /** 0.3.0: modules being built by the embarked crew, first in line first. */
    private List<fromzero.flotilla.Build> builds;

    /** 0.3.0: true once this game has handed out its starting frame. */
    private boolean flotillaGiven;

    /** 1.10.0 (FZ-140): true once a rule of Rule Book - Renewed has given its frame. */
    private boolean ruleFrameGiven;

    /** 0.26.0 (FZ-105): true once this game has its derelict frames. */
    private boolean derelictsPlaced;

    public boolean derelictsPlaced() {
        return derelictsPlaced;
    }

    public void setDerelictsPlaced(boolean placed) {
        derelictsPlaced = placed;
    }

    /** 0.28.0 (FZ-106): true once this game has its unique frames. */
    private boolean uniquesPlaced;

    public boolean uniquesPlaced() {
        return uniquesPlaced;
    }

    public void setUniquesPlaced(boolean placed) {
        uniquesPlaced = placed;
    }

    /** 0.28.0 (FZ-106): the ids of the unique frames the player has taken; there is no second one, whatever became of it. */
    private List<String> uniquesTaken;

    public List<String> uniquesTaken() {
        if (uniquesTaken == null) uniquesTaken = new ArrayList<>();
        return uniquesTaken;
    }

    /** 0.28.0 (FZ-106): the id of the market the Boomerang takes the fleet home to. */
    private String home;

    public String home() {
        return home;
    }

    public void setHome(String market) {
        home = market;
    }

    /** 0.27.3 (FZ-104): the unique modules that turned up in this game, by type id: found, or aboard a derelict frame. */
    private List<String> uniques;

    public List<String> uniques() {
        if (uniques == null) uniques = new ArrayList<>();
        return uniques;
    }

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

    public int getLeaderTop() {
        return leaderTop;
    }

    public void setLeaderTop(int top) {
        leaderTop = Math.max(leaderTop, top);
    }

    public List<Frame> frames() {
        if (frames == null) frames = new ArrayList<>();
        return frames;
    }

    public Map<String, Long> feats() {
        if (feats == null) feats = new HashMap<>();
        return feats;
    }

    public List<Job> jobs() {
        if (jobs == null) jobs = new ArrayList<>();
        return jobs;
    }

    public Map<String, Shop> shops() {
        if (shops == null) shops = new HashMap<>();
        return shops;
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

    public boolean isRuleFrameGiven() {
        return ruleFrameGiven;
    }

    public void setRuleFrameGiven(boolean given) {
        ruleFrameGiven = given;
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

    /** 0.5.0: module types the player can build. */
    private List<String> blueprints;

    public List<String> blueprints() {
        if (blueprints == null) blueprints = new ArrayList<>();
        return blueprints;
    }

    /** 0.6.0 (FZ-54): frame-wright foremen, placed and hired, by foreman id. */
    private Map<String, fromzero.yard.Foremen.Foreman> foremanStates;

    public Map<String, fromzero.yard.Foremen.Foreman> foremanStates() {
        if (foremanStates == null) foremanStates = new HashMap<>();
        return foremanStates;
    }

    /** 0.9.0 (FZ-47): the captain's cabin, one piece of furniture per slot, "" for an empty slot. */
    private List<String> cabin;
    /** 0.9.0: when From Zero last stocked furniture in each market's open market, by market id. */
    private Map<String, Long> furnitureStocked;
    /** 0.9.0: the last relationship gain from docking, by "c:" person id or "f:" faction id. */
    private Map<String, Long> dockGains;
    /** 0.9.0: when the fleet last left a market, 0 for never. */
    private long lastUndock;

    public List<String> cabin() {
        if (cabin == null) cabin = new ArrayList<>();
        return cabin;
    }

    public Map<String, Long> furnitureStocked() {
        if (furnitureStocked == null) furnitureStocked = new HashMap<>();
        return furnitureStocked;
    }

    public Map<String, Long> dockGains() {
        if (dockGains == null) dockGains = new HashMap<>();
        return dockGains;
    }

    /** 0.17.0 (FZ-32, FZ-75): when mining or suction last took from a place, by planet or terrain id (or hyperspace). */
    private Map<String, Long> extracted;

    public Map<String, Long> extracted() {
        if (extracted == null) extracted = new HashMap<>();
        return extracted;
    }

    /** 0.9.1: the furniture tier (research raises it); 0 in older saves reads as tier 1. */
    private int cabinTier;
    /** 0.9.1: tariffs given back this month, by piece id. */
    private Map<String, Float> tariffBack;
    /** 0.9.1: when a piece last gave cargo with a recovered ship, by piece id. */
    private Map<String, Long> recoveryCargo;

    /** 0.9.2: cabin slots research adds on top of the leader ship tier's (none until research exists). */
    private int cabinExtraSlots;

    public int cabinExtraSlots() {
        return Math.max(0, cabinExtraSlots);
    }

    public void setCabinExtraSlots(int slots) {
        cabinExtraSlots = Math.max(0, slots);
    }

    public int cabinTier() {
        return Math.max(1, cabinTier);
    }

    public void setCabinTier(int tier) {
        cabinTier = Math.max(1, tier);
    }

    public Map<String, Float> tariffBack() {
        if (tariffBack == null) tariffBack = new HashMap<>();
        return tariffBack;
    }

    public Map<String, Long> recoveryCargo() {
        if (recoveryCargo == null) recoveryCargo = new HashMap<>();
        return recoveryCargo;
    }

    public long lastUndock() {
        return lastUndock;
    }

    public void setLastUndock(long timestamp) {
        lastUndock = timestamp;
    }

    /** 0.11.0 (FZ-25): the frames' own goods, by commodity id; each good's minimum and maximum (absent: none). */
    private Map<String, Float> stores;
    private Map<String, Float> stockMin;
    private Map<String, Float> stockMax;
    /** 0.11.0: goods people use that ran short on the last tick, by commodity id (the share missing). */
    private Map<String, Float> shortages;
    /** 0.11.0: units the Trading Posts sold this month (they sell up to their capacity a month). */
    private float soldThisMonth;

    public Map<String, Float> stores() {
        if (stores == null) stores = new HashMap<>();
        return stores;
    }

    public Map<String, Float> stockMin() {
        if (stockMin == null) stockMin = new HashMap<>();
        return stockMin;
    }

    public Map<String, Float> stockMax() {
        if (stockMax == null) stockMax = new HashMap<>();
        return stockMax;
    }

    public Map<String, Float> shortages() {
        if (shortages == null) shortages = new HashMap<>();
        return shortages;
    }

    public float soldThisMonth() {
        return soldThisMonth;
    }

    public void setSoldThisMonth(float units) {
        soldThisMonth = Math.max(0f, units);
    }

    /** 0.27.0 (FZ-111): the kinds of production module (type ids) the player was told have stopped. */
    private List<String> productionStopped;

    public List<String> productionStopped() {
        if (productionStopped == null) productionStopped = new ArrayList<>();
        return productionStopped;
    }

    /** 0.12.0 (FZ-27): days in a row the fleet's stability has been at 0 (0 when it is above). */
    private int stabilityZeroDays;

    public int stabilityZeroDays() {
        return stabilityZeroDays;
    }

    public void setStabilityZeroDays(int days) {
        stabilityZeroDays = Math.max(0, days);
    }

    /** 0.14.0 (FZ-26): the stores' last trades, newest first. */
    private List<fromzero.flotilla.TradeEntry> tradeLog;

    public List<fromzero.flotilla.TradeEntry> tradeLog() {
        if (tradeLog == null) tradeLog = new ArrayList<>();
        return tradeLog;
    }

    /**
     * Not used since 1.8.0 (FZ-135, the author: "Remove the drive bubble thing, only make the research the one thing keeping
     * you from buying/building tier 2 frames"). Saves have it, and a save doesn't load without it: never take it out.
     */
    @SuppressWarnings("unused")
    private int bubbleClass;

    /** 0.11.0 (FZ-28): hired frame captains, the list for hire, and when it was rolled (0 for never). */
    private List<fromzero.captains.Captain> captains;
    private List<fromzero.captains.Captain> captainsForHire;
    private long captainsRolledAt;

    public List<fromzero.captains.Captain> captains() {
        if (captains == null) captains = new ArrayList<>();
        return captains;
    }

    public List<fromzero.captains.Captain> captainsForHire() {
        if (captainsForHire == null) captainsForHire = new ArrayList<>();
        return captainsForHire;
    }

    /** 0.11.0 (FZ-65): Landlordsector headhunters searching for a captain: headhunter id to when they started. */
    private Map<String, Long> captainSearches;

    public Map<String, Long> captainSearches() {
        if (captainSearches == null) captainSearches = new HashMap<>();
        return captainSearches;
    }

    public long captainsRolledAt() {
        return captainsRolledAt;
    }

    public void setCaptainsRolledAt(long t) {
        captainsRolledAt = t;
    }

    /** 0.10.0 (FZ-36): research nodes done, in the order they were done. */
    private List<String> researched;
    /** 0.10.0: the research queue; the first entry gets the day's points. */
    private List<fromzero.research.ResearchJob> researchQueue;
    /** 0.10.0 (FZ-38): rings whose study is done. */
    private List<String> studied;

    /** 1.1.0 (FZ-124): the goods put into rings so far, by ring id. */
    private Map<String, Integer> ringStock;

    public Map<String, Integer> ringStock() {
        if (ringStock == null) ringStock = new HashMap<>();
        return ringStock;
    }

    public List<String> researched() {
        if (researched == null) researched = new ArrayList<>();
        return researched;
    }

    public List<fromzero.research.ResearchJob> researchQueue() {
        if (researchQueue == null) researchQueue = new ArrayList<>();
        return researchQueue;
    }

    public List<String> studied() {
        if (studied == null) studied = new ArrayList<>();
        return studied;
    }

    /** 0.18.0 (FZ-82): the Production queue, worked by Nanoforge modules in order. */
    private List<fromzero.production.ProdJob> production;

    public List<fromzero.production.ProdJob> production() {
        if (production == null) production = new ArrayList<>();
        return production;
    }

    /** 0.5.0: frame models the player can order at a colony. Filled from frames.json on first use. */
    private List<String> frameBlueprints;

    public List<String> frameBlueprints() {
        if (frameBlueprints == null) {
            frameBlueprints = new ArrayList<>(fromzero.frames.Catalog.get().startBlueprints);
        }
        return frameBlueprints;
    }
}
