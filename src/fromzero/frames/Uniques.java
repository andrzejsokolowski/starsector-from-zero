package fromzero.frames;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CharacterDataAPI;
import com.fs.starfarer.api.campaign.CustomCampaignEntityAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.PersistentUIDataAPI.AbilitySlotAPI;
import com.fs.starfarer.api.campaign.PersistentUIDataAPI.AbilitySlotsAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.enc.AbyssalLocationDespawner;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.procgen.themes.BaseThemeGenerator;
import com.fs.starfarer.api.util.Misc;

import fromzero.State;
import fromzero.flotilla.Module;
import fromzero.flotilla.Modules;
import fromzero.research.Research;
import fromzero.research.ResearchDefs;

/**
 * 0.28.0 (FZ-106, the author: "C also really like", "I do want the unique frames"): six frames that exist once a campaign,
 * each with a strange hold and one rule of its own, adrift under guard. What each is stands in frames.json ({@code unique}).
 * Changes 2 (the author): the hidden factions are only met where the base game puts them, so the Carousel, the Coral and the
 * Boomerang have places of their own ({@link Hideouts}, {@link #arrived}).
 */
public final class Uniques {

    /** The entity's type in data/config/custom_entities.json; also its tag. */
    public static final String ENTITY = "fz_unique_frame";
    /** Set on the entity once its guards are beaten. */
    public static final String BEATEN = "$fz_guardsBeaten";

    // ---- The rules ----

    /** It takes no place in the frame limit. */
    public static final String NO_LIMIT = "noLimit";
    /** Ships take no damage from storms, coronas and pulsar beams. */
    public static final String STORMPROOF = "stormproof";
    /** Every different type of module on it makes all its modules {@link Catalog.Unique#amount} better. */
    public static final String VARIETY = "variety";
    /** Its modules all count as touching. */
    public static final String ALL_TOUCH = "allTouch";
    /** {@link Catalog.Unique#amount} more cells open every month. */
    public static final String GROWS = "grows";
    /** The fleet can go to its home market from anywhere, for {@link Catalog.Unique#amount} of the fuel. */
    public static final String RETURNS = "returns";

    public static final Set<String> RULES = new HashSet<>(Arrays.asList(NO_LIMIT, STORMPROOF, VARIETY, ALL_TOUCH, GROWS,
            RETURNS));
    /** Where one drifts from the start: the nearer half of the Sector, anywhere, a Remnant system. Derelicts' logs lead there. */
    public static final Set<String> ADRIFT = new HashSet<>(Arrays.asList("near", "any", "remnant"));
    /** Its own system, from the start of every campaign ({@link Hideouts#outback}). */
    public static final String OUTBACK = "outback";
    /** Its own system deep in the abyss, once the Onslaught Mk.I is found ({@link Hideouts#reef}). */
    public static final String REEF = "reef";
    /** Systems the Threat is in, by chance, once the Onslaught Mk.I is found. */
    public static final String THREAT = "threat";
    public static final Set<String> PLACES = new HashSet<>(ADRIFT);

    static {
        PLACES.addAll(Arrays.asList(OUTBACK, REEF, THREAT));
    }

    /**
     * The base game's own flag for the end of Abyssal Space Oddity. The author: "the factions that are hidden ... are not
     * supposed to be encountered ... tie the spawning of these unique frames to the completion of Abyssal Space Oddity".
     */
    private static final String FOUND_MK1 = "$foundOneslaught";
    /**
     * Sector memory: the frame's bounty can be offered. data/config/modFiles/magicBounty_data.json (MagicLib) waits for it; its
     * bounties have no market triggers, so the Bounty Board on the Intel screen offers them anywhere.
     */
    private static final String BOUNTY = "$fz_bounty_";
    /** The chance that a Threat system holds the Carousel, and how much every one without it adds. */
    static final float THREAT_CHANCE = 0.25f;
    static final float THREAT_CHANCE_STEP = 0.15f;
    private static final String ROLLED = "$fz_uniqueRolled";
    private static final String MISSES = "$fz_uniqueMisses";

    private Uniques() {
    }

    public static boolean is(Catalog.Model m, String rule) {
        return m != null && m.unique != null && rule.equals(m.unique.rule);
    }

    public static boolean is(Frame f, String rule) {
        return f != null && is(f.model(), rule);
    }

    /** One of your frames has this rule. */
    public static boolean on(String rule) {
        for (Frame f : Frames.owned()) if (is(f, rule)) return true;
        return false;
    }

    /** What the frame's rule says, with where this one stands. */
    public static String text(Catalog.Model m, Frame owned) {
        if (is(m, VARIETY) && owned != null) return m.desc + " Now: +" + Math.round(variety(owned) * 100f) + "%.";
        if (is(m, GROWS) && owned != null) {
            int open = fromzero.flotilla.Grid.cells(owned);
            int all = m.grid.cells();
            if (open >= all) return "This frame is fully grown.";
            return m.desc + " Now: " + open + " of " + all + " cells.";
        }
        return m.desc;
    }

    /** What its rule does to the modules aboard right now, short, for the Modules page; null when nothing. */
    public static String modulesLine(Frame f) {
        if (is(f, VARIETY)) return "Module variety: +" + Math.round(variety(f) * 100f) + "%";
        if (is(f, ALL_TOUCH)) return "All modules touch each other";
        if (!is(f, GROWS)) return null;
        int open = fromzero.flotilla.Grid.cells(f);
        int all = f.model().grid.cells();
        return open >= all ? null : "Grown to " + open + " of " + all + " cells";
    }

    /** Variety: the share every module on the frame gains. Sizes of one module type count once, each unique module by itself. */
    public static float variety(Frame f) {
        if (!is(f, VARIETY)) return 0f;
        Set<String> kinds = new HashSet<>();
        for (Module m : f.modules()) {
            Modules.Type t = m.type();
            if (t != null) kinds.add(t.rare ? t.id : t.family);
        }
        return kinds.size() * f.model().unique.amount;
    }

    /** The cells that are open on this frame: all of its model's but for one that grows. */
    public static Layout layout(Frame f) {
        Catalog.Model m = f == null ? null : f.model();
        if (m == null) return null;
        return is(m, GROWS) ? m.grid.opened(m.unique.start + f.grown) : m.grid;
    }

    /** Once a month: growing frames open more cells. */
    public static void monthly() {
        for (Frame f : Frames.owned()) {
            if (!is(f, GROWS)) continue;
            Catalog.Unique u = f.model().unique;
            f.grown = Math.min(f.model().grid.cells() - u.start, f.grown + Math.round(u.amount));
        }
    }

    // ---- Going home (RETURNS) ----

    /** The ability in data/campaign/abilities.csv, on the ability bar while the fleet has the frame. */
    public static final String GO_HOME = "fz_go_home";

    /** The market the fleet goes home to, or null. */
    public static MarketAPI home() {
        String id = State.get().home();
        MarketAPI m = id == null ? null : Global.getSector().getEconomy().getMarket(id);
        return m == null || m.getPrimaryEntity() == null || !m.getPrimaryEntity().isAlive() ? null : m;
    }

    /** Why the market here can't be made the home, or null when it can. */
    public static String cannotSetHome() {
        MarketAPI m = fromzero.Leader.dock();
        if (m == null) return "Dock at a market to make it your home.";
        return m.getId().equals(State.get().home()) ? "This market is already your home." : null;
    }

    public static boolean setHome() {
        if (cannotSetHome() != null) return false;
        State.get().setHome(fromzero.Leader.dock().getId());
        return true;
    }

    /** The share of the usual fuel a trip home takes. */
    public static float fuelShare() {
        for (Frame f : Frames.owned()) if (is(f, RETURNS)) return f.model().unique.amount;
        return 1f;
    }

    /** The fuel it takes to go home from here. */
    public static float homeFuel(CampaignFleetAPI fleet) {
        MarketAPI home = home();
        if (home == null) return 0f;
        float ly = Misc.getDistanceLY(fleet.getLocationInHyperspace(), home.getLocationInHyperspace());
        return ly * fleet.getLogistics().getFuelCostPerLightYear() * fuelShare();
    }

    /** Twice a second: the fleet has the ability while it has the frame. */
    public static void watch() {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        CharacterDataAPI player = Global.getSector().getCharacterData();
        if (fleet == null || player == null) return;
        boolean has = fromzero.Settings.logisticsHalf() && on(RETURNS);
        if (has == player.getAbilities().contains(GO_HOME)) return;
        AbilitySlotsAPI slots = Global.getSector().getUIData().getAbilitySlotsAPI();
        int shown = slots.getCurrBarIndex();
        if (has) {
            player.addAbility(GO_HOME);
            if (!fleet.hasAbility(GO_HOME)) fleet.addAbility(GO_HOME);
            boolean done = false;
            for (int bar = 0; bar < BARS && !done; bar++) {
                slots.setCurrBarIndex(bar);
                for (AbilitySlotAPI slot : slots.getCurrSlotsCopy()) {
                    if (slot.getAbilityId() != null) continue;
                    slot.setAbilityId(GO_HOME);
                    done = true;
                    break;
                }
            }
            Global.getSector().getCampaignUI().addMessage("Gained ability: Go home", Misc.getHighlightColor());
        } else {
            for (int bar = 0; bar < BARS; bar++) {
                slots.setCurrBarIndex(bar);
                for (AbilitySlotAPI slot : slots.getCurrSlotsCopy()) {
                    if (GO_HOME.equals(slot.getAbilityId())) slot.setAbilityId(null);
                    if (GO_HOME.equals(slot.getInHyperAbilityId())) slot.setInHyperAbilityId(null);
                }
            }
            if (fleet.hasAbility(GO_HOME)) fleet.removeAbility(GO_HOME);
            player.removeAbility(GO_HOME);
        }
        slots.setCurrBarIndex(shown);
    }

    private static final int BARS = 5;

    // ---- Where they drift ----

    /** Once a campaign: those that are out there from the start. */
    public static void place(Random random) {
        State state = State.get();
        if (state.uniquesPlaced()) return;
        state.setUniquesPlaced(true);
        List<StarSystemAPI> open = new ArrayList<>();
        for (StarSystemAPI s : Global.getSector().getStarSystems()) {
            if (Derelicts.empty(s)) open.add(s);
        }
        open.sort(Comparator.comparingDouble(s -> s.getLocation().length()));
        int placed = 0;
        for (Catalog.Model m : Catalog.get().uniqueModels()) {
            if (OUTBACK.equals(m.unique.place)) {
                hide(Hideouts.outback(), m, random);
                placed++;
            }
            if (!ADRIFT.contains(m.unique.place)) continue;
            StarSystemAPI s = pick(open, m.unique.place, random);
            if (s == null || add(s, m, random) == null) continue;
            open.remove(s);
            placed++;
        }
        Global.getLogger(Uniques.class).info("From Zero: " + placed + " unique frames placed");
    }

    /** A system of that kind, or any one when the Sector has none left. */
    private static StarSystemAPI pick(List<StarSystemAPI> open, String place, Random random) {
        List<StarSystemAPI> pool = new ArrayList<>();
        for (int i = 0; i < open.size(); i++) {
            StarSystemAPI s = open.get(i);
            boolean fits = "near".equals(place) ? i < (open.size() + 1) / 2
                    : !"remnant".equals(place) || s.hasTag(Tags.THEME_REMNANT);
            if (fits) pool.add(s);
        }
        if (pool.isEmpty()) pool = open;
        return pool.isEmpty() ? null : pool.get(random.nextInt(pool.size()));
    }

    /** Puts a unique frame in a system; null when it has no room. */
    public static SectorEntityToken add(StarSystemAPI s, Catalog.Model m, Random random) {
        BaseThemeGenerator.EntityLocation loc = BaseThemeGenerator.pickAnyLocation(random, s, 100f, null);
        if (loc == null) return null;
        SectorEntityToken e = make(s, m);
        BaseThemeGenerator.setEntityLocation(e, loc, ENTITY);
        return e;
    }

    /** Puts one around the planet of its own system, with its guards posted there for the bounty to find. */
    static SectorEntityToken hide(StarSystemAPI s, Catalog.Model m, Random random) {
        PlanetAPI planet = Hideouts.planet(s);
        SectorEntityToken e = make(s, m);
        e.setCircularOrbit(planet, random.nextFloat() * 360f, planet.getRadius() + 450f, 120f);
        Guards.post(e, planet, m.unique.guard, "$fz_guards_" + m.id, random);
        return e;
    }

    private static SectorEntityToken make(StarSystemAPI s, Catalog.Model m) {
        Frame f = new Frame();
        f.id = Derelicts.ADRIFT;
        f.model = m.id;
        f.name = "";
        f.origin = "Found adrift";
        CustomCampaignEntityAPI e = s.addCustomEntity(null, "The " + m.name, ENTITY, Factions.NEUTRAL, f);
        e.setRadius(DerelictEntity.length(f) / 2f);
        e.setSensorProfile(1f);
        // Seen from much further away than the damaged derelicts (800 and 150 more a tier).
        e.getDetectedRangeMod().modifyFlat("gen", 3000f);
        e.setDiscoverable(true);
        e.setDiscoveryXP(1000f * m.tier);
        return e;
    }

    // ---- Those that come later ----

    private static boolean foundMk1() {
        return Global.getSector().getMemoryWithoutUpdate().getBoolean(FOUND_MK1);
    }

    /** Once a day: the Coral's system after the Onslaught Mk.I is found, and the two bounties when their time has come. */
    public static void daily() {
        MemoryAPI sector = Global.getSector().getMemoryWithoutUpdate();
        List<ResearchDefs.Ring> tiers = ResearchDefs.get().rings;
        for (Catalog.Model m : Catalog.get().uniqueModels()) {
            boolean ready = false;
            if (REEF.equals(m.unique.place) && foundMk1()) {
                if (Hideouts.find(Hideouts.REEF) == null && !State.get().uniquesTaken().contains(m.id)) {
                    Random random = new Random();
                    hide(Hideouts.reef(random), m, random);
                }
                ready = true;
            } else if (OUTBACK.equals(m.unique.place)) {
                ready = Research.ringOpen(tiers.get(tiers.size() - 1));
            }
            if (ready && !sector.getBoolean(BOUNTY + m.id)) sector.set(BOUNTY + m.id, true);
        }
    }

    /** The player's fleet came into a system: one the Threat is in may hold the Carousel, until it is taken. */
    public static void arrived(LocationAPI where, Random random) {
        if (!(where instanceof StarSystemAPI) || !((StarSystemAPI) where).hasTag(Tags.SYSTEM_CAN_SPAWN_THREAT) || !foundMk1()) return;
        StarSystemAPI s = (StarSystemAPI) where;
        MemoryAPI memory = s.getMemoryWithoutUpdate();
        if (memory.getBoolean(ROLLED)) return;
        memory.set(ROLLED, true);
        MemoryAPI sector = Global.getSector().getMemoryWithoutUpdate();
        for (Catalog.Model m : Catalog.get().uniqueModels()) {
            if (!THREAT.equals(m.unique.place) || State.get().uniquesTaken().contains(m.id) || adrift(m.id) != null) continue;
            int misses = sector.getInt(MISSES);
            if (random.nextFloat() >= THREAT_CHANCE + THREAT_CHANCE_STEP * misses) {
                sector.set(MISSES, misses + 1);
                continue;
            }
            sector.set(MISSES, 0);
            near(s, m, random);
        }
    }

    /** Puts a unique frame around the biggest thing in the system. */
    static SectorEntityToken near(StarSystemAPI s, Catalog.Model m, Random random) {
        SectorEntityToken around = s.getCenter();
        for (PlanetAPI p : s.getPlanets()) if (p.getRadius() > around.getRadius()) around = p;
        SectorEntityToken e = make(s, m);
        e.setCircularOrbit(around, random.nextFloat() * 360f, around.getRadius() + 1000f + 800f * random.nextFloat(), 200f);
        return e;
    }

    /** The unique frame's place in space, or null when it is not there any more. */
    public static SectorEntityToken adrift(String modelId) {
        for (SectorEntityToken e : Global.getSector().getCustomEntitiesWithTag(ENTITY)) {
            if (e.isAlive() && !e.isExpired() && modelId.equals(modelAt(e))) return e;
        }
        return null;
    }

    static String modelAt(SectorEntityToken e) {
        if (!(e instanceof CustomCampaignEntityAPI)) return null;
        Object p = ((CustomCampaignEntityAPI) e).getCustomPlugin();
        Frame f = p instanceof DerelictEntity ? ((DerelictEntity) p).frame() : null;
        return f == null ? null : f.model;
    }

    /** It is yours now (or gone): out of space, and its Intel entry ends. */
    public static void taken(String modelId) {
        if (!State.get().uniquesTaken().contains(modelId)) State.get().uniquesTaken().add(modelId);
        SectorEntityToken e = adrift(modelId);
        if (e != null) Misc.fadeAndExpire(e, 1f);
        for (IntelInfoPlugin i : Global.getSector().getIntelManager().getIntel(UniqueFrameIntel.class)) {
            UniqueFrameIntel intel = (UniqueFrameIntel) i;
            if (modelId.equals(intel.model()) && !intel.isEnding()) intel.endAfterDelay();
        }
    }

    /** On the Intel screen already. */
    private static boolean known(String modelId) {
        for (IntelInfoPlugin i : Global.getSector().getIntelManager().getIntel(UniqueFrameIntel.class)) {
            if (modelId.equals(((UniqueFrameIntel) i).model())) return true;
        }
        return false;
    }

    /**
     * Its guards are beaten: its place stays on the Intel screen until the player takes it. The base game deletes the systems
     * the Threat is in some days after a visit; this one stays, so the player can fetch what the frame needs.
     */
    public static void beaten(Catalog.Model m, SectorEntityToken e, TextPanelAPI text) {
        StarSystemAPI s = e.getStarSystem();
        if (s != null && s.hasTag(Tags.TEMPORARY_LOCATION)) {
            s.removeScriptsOfClass(AbyssalLocationDespawner.class);
            s.removeTag(Tags.TEMPORARY_LOCATION);
        }
        if (!known(m.id)) Global.getSector().getIntelManager().addIntel(new UniqueFrameIntel(m.id, e), false, text);
    }

    /**
     * The log of a derelict frame: it gives the place of the lowest tier unique frame that is still adrift and not yet on the
     * Intel screen. Null when there is none. The Threat, Shrouded and Omega ones have their own ways to be found.
     */
    public static Catalog.Model reveal(TextPanelAPI text) {
        for (Catalog.Model m : Catalog.get().uniqueModels()) {
            SectorEntityToken e = !ADRIFT.contains(m.unique.place) || known(m.id) ? null : adrift(m.id);
            if (e == null) continue;
            if (text != null) {
                String where = e.getStarSystem() == null ? "deep space" : "the " + e.getStarSystem().getNameWithLowercaseType();
                text.addPara("The logs on board mention a unique frame called the %s, drifting in " + where + ".", Misc.getHighlightColor(),
                        m.name);
            }
            Global.getSector().getIntelManager().addIntel(new UniqueFrameIntel(m.id, e), false, text);
            return m;
        }
        return null;
    }
}
