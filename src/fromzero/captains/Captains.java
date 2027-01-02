package fromzero.captains;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.apache.log4j.Logger;
import org.json.JSONObject;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CommDirectoryAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.PersonImportance;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.characters.FullName;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Voices;
import com.fs.starfarer.api.util.Misc;

import fromzero.State;
import fromzero.flotilla.Flotilla;
import fromzero.flotilla.Grid;
import fromzero.flotilla.Module;
import fromzero.flotilla.Modules;
import fromzero.flotilla.Workshop;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Frames;

/**
 * 1.14.0 (FZ-150, the author: "I want to get rid of captains. I want to convert foremen into captains"): people with
 * a name and a portrait, each on their own market, paid once. Each has a Piloted Frame effect, which works on the frame they
 * command, and a Fleet-wide effect, which works on every frame while they command any of them. An effect is found by the
 * captain's id; its numbers are in captains.json. 1.15.0 (FZ-157): a rule of Rule Book - Renewed makes all of them weaker or
 * stronger, see {@link #power()}.
 */
public final class Captains {

    public static final String FLAG = "$fz_captainId";
    public static final String IS_CAPTAIN = "$fz_isCaptain";
    public static final String PITCH = "$fz_captainPitch";
    public static final String POST = "fz_frame_captain";
    /** settings.json graphics category with each captain's painted portrait, by their id. */
    public static final String PORTRAITS = "fz_captain_portraits";
    /** 2.0.0 (FZ-158): the icons of both effects, by captain id with "_pilot" or "_fleet". */
    public static final String SKILLS = "fz_captain_skills";
    /** saves/common: the captains who carry into later games with New Game Plus - Renewed. */
    public static final String CARRY_FILE = "from_zero/captains_carry.json";
    public static final String NGP_ID = "ngp_renewed";

    public static final String KEEL = "fw_chicomoztoc";
    public static final String VASH = "fw_sindria";
    public static final String MORAVEC = "fw_culann";
    public static final String RUSK = "fw_kazeron";
    public static final String IYER = "fw_asharu";
    public static final String ANSELM = "fw_gilead";
    public static final String SOLVANG = "fw_eventide";
    public static final String NYX = "fw_kantas_den";
    public static final String KESSLER = "fw_procurement";
    public static final String BRANDT = "fw_furnishings";
    public static final String VARRO = "fw_arena";
    public static final String FEN = "fw_fikenhild";
    public static final String IONE = "fw_ancyra";
    // 1.16.0 (FZ-156): captains from other mods, only while their mod is on.
    public static final String HANA = "uaf_hana";
    public static final String NOA = "uaf_noa";
    public static final String IMRE = "dpl_imre";
    public static final String VESNA = "dpl_vesna";
    public static final String ISAURA = "sc_isaura";
    public static final String CASPIAN = "sc_caspian";

    private static final Logger LOG = Logger.getLogger(Captains.class);

    private Captains() {
    }

    /** For the runtime check, which has no sector: the captains it pretends are in the game. */
    public static List<Captain> testHired;

    // ---- Who commands what ----

    /** Every captain in this game, hired or not. */
    private static List<Captain> all() {
        if (testHired != null) return testHired;
        return Global.getSector() == null ? new ArrayList<>() : State.get().captains();
    }

    public static Captain get(String id) {
        for (Captain c : all()) if (c.id.equals(id)) return c;
        return null;
    }

    public static boolean isHired(String id) {
        Captain c = get(id);
        return c != null && c.hired;
    }

    /** The ones who work for the player, in captains.json order. */
    public static List<Captain> hired() {
        List<Captain> out = new ArrayList<>();
        for (CaptainDefs.Def d : CaptainDefs.get().all()) {
            Captain c = get(d.id);
            if (c != null && c.hired) out.add(c);
        }
        return out;
    }

    /** The ones not hired whose market is in this game. */
    public static List<CaptainDefs.Def> waiting() {
        List<CaptainDefs.Def> out = new ArrayList<>();
        for (CaptainDefs.Def d : CaptainDefs.get().all()) if (!isHired(d.id) && homeMarket(d) != null) out.add(d);
        return out;
    }

    /** The captain of a frame, or null. */
    public static Captain of(Frame f) {
        if (f == null || f.id == null) return null;
        for (Captain c : all()) if (c.hired && f.id.equals(c.frameId) && c.def() != null) return c;
        return null;
    }

    /** Whether this captain commands this frame: their Piloted Frame effect works on it. */
    public static boolean commands(Frame f, String id) {
        Captain c = of(f);
        return c != null && c.id.equals(id) && power() > 0f;
    }

    /** Whether this captain commands a frame: their Fleet-wide effect works. */
    public static boolean fleetWide(String id) {
        Captain c = get(id);
        return c != null && c.hired && c.frameId != null && c.def() != null && power() > 0f
                && (testHired != null || Frames.find(c.frameId) != null);
    }

    // ---- 1.15.0 (FZ-157): how strong the effects are ----

    /** What the effects are multiplied by: 1 without a rule, 0 when they do nothing, 2 when they are twice as strong. */
    public static float power() {
        return fromzero.RuleHooks.captains();
    }

    /**
     * A number of an effect as strong as it is now. Whole numbers (Nyx's sizes and fittings, Kessler's levels) are rounded
     * and stay at least 1. What an effect can't go past stops it: nothing takes less than no time, space or pay.
     */
    private static float n(String id, String key) {
        float v = CaptainDefs.get().def(id).n(key);
        float s = power();
        if (s == 1f) return v;
        switch (id + "." + key) {
            case KEEL + ".most":
            case RUSK + ".most":
                return Math.min(0.9f, v * s);
            case VASH + ".below":
            case IYER + ".space":
            case BRANDT + ".pay":
            case HANA + ".crew":
            case CASPIAN + ".light":
                return Math.min(1f, v * s);
            case MORAVEC + ".range":
            case IONE + ".days":
                return s <= 0f ? v : Math.round(v / s);
            case NYX + ".size":
            case NYX + ".slots":
            case KESSLER + ".levels":
            case NOA + ".burn":
            case ISAURA + ".traits":
                return s <= 0f ? 0f : Math.max(1, Math.round(v * s));
            case KESSLER + ".maxTier":
            case VARRO + ".days":
            case IONE + ".most":
            case HANA + ".from":
                return v;
            default:
                return v * s;
        }
    }

    /**
     * A {word} of an effect's text in captains.json: a number of the captain ("each%" in percent), "power%" (how strong the
     * effects are), "over%" (how much past their normal strength), "half%" (half their strength), "part%" (what is left of
     * something they divide), "missing%" (what they fall short of their normal strength), "sizes:x" ("one size", "two sizes"),
     * "fittings" (how many fit on a frame with Nyx), "traits" and "core" (what Isaura Venn gives).
     */
    static String word(String id, String word) {
        if (word.startsWith("sizes:")) return sizes(Math.round(n(id, word.substring(6))));
        if (word.equals("fittings")) return n(id, "slots") > 1.5f ? "three" : "two";
        if (word.equals("traits")) return n(id, "traits") > 1.5f ? "two more good traits" : "one more good trait";
        if (word.equals("core")) return coreName();
        boolean percent = word.endsWith("%");
        String key = percent ? word.substring(0, word.length() - 1) : word;
        float v;
        switch (key) {
            case "power":
                v = power();
                break;
            case "over":
                v = power() - 1f;
                break;
            case "missing":
                v = 1f - power();
                break;
            case "half":
                v = power() / 2f;
                break;
            case "part":
                v = Math.round(100f / power()) / 100f;
                break;
            default:
                v = n(id, key);
        }
        return percent ? percent(v) : plain(v, v >= 10f ? 0 : 2);
    }

    public static String sizes(int n) {
        return n == 1 ? "one size" : n == 2 ? "two sizes" : n + " sizes";
    }

    /** "20%", "22.5%". */
    private static String percent(float share) {
        return plain(share * 100f, 1) + "%";
    }

    private static String plain(float v, int decimals) {
        java.math.BigDecimal d = new java.math.BigDecimal(Float.toString(v)).setScale(decimals, java.math.RoundingMode.HALF_UP);
        return d.signum() == 0 ? "0" : d.stripTrailingZeros().toPlainString();
    }

    /** The frame gets this captain and nobody else. */
    public static void assign(Captain c, String frameId) {
        if (frameId != null) for (Captain o : all()) if (o != c && frameId.equals(o.frameId)) o.frameId = null;
        c.frameId = frameId;
        changed();
    }

    /**
     * 1.0.1 (FZ-121, the author: "Just like you assign captains to ships in the base game"): the captain takes a frame.
     * Whoever commanded it takes the captain's old frame, or none, as the base game does with ship officers.
     */
    public static void command(List<Captain> all, Captain c, String to) {
        String home = c.frameId;
        if (to != null) for (Captain o : all) if (o != c && to.equals(o.frameId)) o.frameId = home;
        c.frameId = to;
    }

    public static void command(Captain c, String to) {
        // A frame sold today still has its captain until the next day.
        if (Frames.find(c.frameId) == null) c.frameId = null;
        command(all(), c, to);
        changed();
    }

    /** Effects follow at once, builds and crew too (Rusk's Module Fabs, Nyx's sizes). */
    private static void changed() {
        if (testHired == null && Global.getSector() != null) Workshop.crewChanged();
    }

    // ---- The effects ----

    private static boolean noCore(Frame f) {
        for (Module m : f.modules()) if (m.core != null) return false;
        return true;
    }

    private static boolean effect(Modules.Type t, String effect) {
        Modules.Family fam = t == null ? null : Modules.get().family(t.family);
        return fam != null && effect.equals(fam.effect);
    }

    /** Modules that work on something: Module Fabs, labs and production. */
    public static boolean works(Modules.Type t) {
        return t != null && (t.isFabricator() || Modules.get().isLab(t) || Modules.get().produces(t));
    }

    /** The share better (or worse) the captains make this module, Quarters too. */
    private static float share(Frame f, Module m) {
        Modules.Type t = m.type();
        if (t == null) return 0f;
        float b = 0f;
        Captain c = of(f);
        if (c != null) {
            switch (c.id) {
                case ANSELM:
                    if (noCore(f)) b += n(ANSELM, "better");
                    break;
                case KESSLER:
                    if (f.model() != null && f.model().tier <= n(KESSLER, "maxTier")) b += n(KESSLER, "better");
                    break;
                case BRANDT:
                    if (effect(t, Modules.HOUSING) || effect(t, Modules.CREW)) b += n(BRANDT, "better");
                    break;
                case VARRO:
                    if (works(t) && afterWin()) b += n(VARRO, "frame");
                    break;
                case FEN:
                    if (!effect(t, Modules.HOUSING)) b += c.coin > 0 ? n(FEN, "good") : c.coin < 0 ? -n(FEN, "bad") : 0f;
                    break;
                case HANA:
                    b += happy();
                    break;
                case CASPIAN:
                    if (biggest(f) == m) b += n(CASPIAN, "better");
                    break;
                default:
            }
        }
        if (works(t) && fleetWide(VARRO) && afterWin()) b += n(VARRO, "fleet");
        if (Modules.get().isLab(t) && inHyperspace() && fleetWide(IMRE)) b += n(IMRE, "labs");
        return b;
    }

    /** The share more or less the captains give a module; Quarters are in {@link #housing}. */
    public static float moduleBonus(Frame f, Module m) {
        return effect(m.type(), Modules.HOUSING) ? 0f : share(f, m);
    }

    /**
     * Embarked crew a captain makes room for in the Quarters of a frame: for all of them together, to the nearest whole one.
     * One by one, 20% of a Quarters (S) would be lost.
     */
    public static int housing(Frame f) {
        if (of(f) == null) return 0;
        float sum = 0f;
        for (Module m : f.modules()) if (effect(m.type(), Modules.HOUSING)) sum += m.type().amount * share(f, m);
        return Math.round(sum);
    }

    /** Keel: how much of the heaviest module her frame doesn't feel, 1 for all of it; above 1 the rest is off the second heaviest. */
    public static float heaviestCut(Frame f) {
        return commands(f, KEEL) ? power() : 0f;
    }

    /** Keel: whether modules of one kind weigh less together now. */
    public static boolean countsAlike() {
        return fleetWide(KEEL);
    }

    /** Keel and Vash: what a module's weight is multiplied by; {@code alike}: other modules of its kind on the frame. */
    public static float weightMult(Module m, int alike) {
        float k = 1f;
        if (alike > 0 && fleetWide(KEEL)) k *= 1f - Math.min(n(KEEL, "most"), alike * n(KEEL, "each"));
        if (effect(m.type(), Modules.FUEL) && fleetWide(VASH)) k *= Math.max(0f, 1f - power() * (1f - fuelLevel));
        if (m.type() != null && Modules.sizeRank(m.type().size) >= Modules.sizeRank("large") && fleetWide(CASPIAN)) k *= 1f - n(CASPIAN, "light");
        return k;
    }

    /** The share of the fuel tanks that is full, in whole percent; read twice a second by {@link #watch}. */
    public static float fuelLevel = 1f;

    /** Vash: his frame uses no fuel now. */
    public static boolean freeFuel(Frame f) {
        return fuelLevel < n(VASH, "below") && commands(f, VASH);
    }

    /** Moravec: the sensor profile the most visible ship counts with, or -1 without her. */
    public static float shipProfile(List<Frame> frames) {
        for (Frame f : frames) if (commands(f, MORAVEC)) return Flotilla.profile(f) / power();
        return -1f;
    }

    /** Moravec: research points a day from this much sensor range. */
    public static float radarResearch(float range) {
        return fleetWide(MORAVEC) ? range / n(MORAVEC, "range") : 0f;
    }

    /** Rusk: this Module Fab needs no crew. */
    public static boolean runs(Frame f, Module m) {
        return m.type() != null && m.type().isFabricator() && power() >= 1f && commands(f, RUSK);
    }

    /** Rusk with a weaker effect: the crew this module needs on its frame, from what it needs elsewhere; at least 1. */
    public static int crew(Frame f, Module m, int own) {
        if (own <= 1 || m.type() == null || !m.type().isFabricator() || power() >= 1f || !commands(f, RUSK)) return own;
        return Math.max(1, Math.round(own * (1f - power())));
    }

    /** Rusk: how many times faster this Module Fab builds the type, after the ones of the same type it just built. */
    public static float rowSpeed(Module fab, Modules.Type t) {
        if (fab == null || t == null || fab.row <= 0 || !t.id.equals(fab.rowType) || !fleetWide(RUSK)) return 1f;
        return 1f / (1f - Math.min(n(RUSK, "most"), fab.row * n(RUSK, "each")));
    }

    /** Iyer: what the goods a production module uses are multiplied by. */
    public static float uses(Frame f) {
        return commands(f, IYER) ? 1f - n(IYER, "uses") : 1f;
    }

    /** What counts as metals and ore for Iyer. */
    private static final String[] ORES = {Commodities.METALS, Commodities.ORE, Commodities.RARE_METALS, Commodities.RARE_ORE};

    private static float metalRoom;

    /**
     * Iyer: cargo space for metals and ore. The game has no way to change what a good takes in one fleet, so the ship with
     * the frames' cargo gets as much more space as they would save.
     */
    public static float metalRoom() {
        return metalRoom;
    }

    private static float metalRoom(CargoAPI cargo) {
        if (!fleetWide(IYER)) return 0f;
        float space = 0f;
        for (String id : ORES) space += cargo.getCommodityQuantity(id) * Global.getSettings().getCommoditySpec(id).getCargoSpace();
        return (float) Math.floor(space * n(IYER, "space"));
    }

    /** Anselm: the share of its supplies his frame still needs now: none, or some with a weaker effect. */
    public static float supplies(Frame f) {
        return commands(f, ANSELM) && noCore(f) ? Math.max(0f, 1f - power()) : 1f;
    }

    /** Anselm: stability from frames without an AI core; empty ones don't count. */
    public static float stability(List<Frame> frames) {
        if (!fleetWide(ANSELM)) return 0f;
        int plain = 0;
        for (Frame f : frames) if (!f.modules().isEmpty() && noCore(f)) plain++;
        return Math.min(n(ANSELM, "most"), plain * n(ANSELM, "stability"));
    }

    /** Solvang: cargo space on a frame. */
    public static float cargo(Frame f) {
        float s = 0f;
        if (commands(f, SOLVANG)) {
            int free = Grid.cells(f);
            for (Module m : f.modules()) if (m.type() != null) free -= m.type().size();
            s += Math.max(0, free) * n(SOLVANG, "cell");
        }
        if (f.model() != null && fleetWide(SOLVANG)) s += f.model().tier * n(SOLVANG, "tier");
        return s;
    }

    /** Nyx: sizes bigger the Module Fabs of her frame build. */
    public static int biggerBuilds(Frame f) {
        return commands(f, NYX) ? Math.round(n(NYX, "size")) : 0;
    }

    /** Nyx: more fittings on every frame. */
    public static int fittingSlots() {
        return fleetWide(NYX) ? Math.round(n(NYX, "slots")) : 0;
    }

    /** Kessler: levels on every specialization. */
    public static int specLevels() {
        return fleetWide(KESSLER) ? Math.round(n(KESSLER, "levels")) : 0;
    }

    /** Brandt: what the embarked crew's pay is multiplied by. */
    public static float pay() {
        return fleetWide(BRANDT) ? 1f - n(BRANDT, "pay") : 1f;
    }

    /** For the runtime check: a battle was won just now. */
    public static boolean testWon;

    /** Varro: days left since the last won battle, 0 when it is over. */
    public static float winDays() {
        if (testHired != null) return testWon ? n(VARRO, "days") : 0f;
        if (Global.getSector() == null) return 0f;
        long at = State.get().wonAt();
        return at == 0L ? 0f : Math.max(0f, n(VARRO, "days") - Global.getSector().getClock().getElapsedDaysSince(at));
    }

    private static boolean afterWin() {
        return winDays() > 0f;
    }

    /** Fen: this module comes out twice; {@code luck} is 0 to 1. */
    public static boolean twice(float luck) {
        return fleetWide(FEN) && luck < n(FEN, "twice");
    }

    /** Ione: what good traits (first) and bad ones count: 2 and 0 at normal strength. Null without her: all count once. */
    public static float[] traits() {
        return fleetWide(IONE) ? new float[] {1f + power(), Math.max(0f, 1f - power())} : null;
    }

    /** Ione: how many times she has raised a grade of this frame: once a year, other times with a stronger or weaker effect. */
    public static int years(Frame f) {
        Captain c = of(f);
        return c == null || !IONE.equals(c.id) || !f.id.equals(c.daysOn) || power() <= 0f ? 0 : (int) (c.days / n(IONE, "days"));
    }

    /** Whole years this captain has commanded their frame. */
    public static int served(Captain c) {
        return c.days / 365;
    }

    /**
     * Ione: {@code grades} (every grade of the frame, in order) after this many years: the worst one goes up by 1 each year,
     * up to A. Of two as bad, the first.
     */
    public static int[] aged(int[] grades, int years) {
        int[] g = grades.clone();
        int most = Math.round(n(IONE, "most"));
        for (int y = 0; y < years; y++) {
            int low = 0;
            for (int i = 1; i < g.length; i++) if (g[i] < g[low]) low = i;
            if (g[low] >= most) break;
            g[low]++;
        }
        return g;
    }

    // ---- 1.16.0 (FZ-156): captains from other mods ----

    /**
     * Hana: whole points of stability, as {@link #readStability} last saw them. Modules can't ask for the stability itself:
     * an Entertainment Deck on her frame makes stability, so the two would ask each other forever.
     */
    public static int stabilityLevel;

    /** Hana: the share better her frame's modules work now. */
    public static float happy() {
        return fleetWide(HANA) ? Math.max(0f, stabilityLevel - n(HANA, "from")) * n(HANA, "better") : 0f;
    }

    /** Reads the stability for {@link #happy}; true when it changed. Better Entertainment Decks raise it again, so a few times. */
    public static boolean readStability() {
        if (!fleetWide(HANA)) return false;
        boolean moved = false;
        for (int i = 0; i < 10; i++) {
            int now = (int) Math.floor(fromzero.flotilla.Stores.stability() + 0.001f);
            if (now == stabilityLevel) break;
            stabilityLevel = now;
            moved = true;
        }
        return moved;
    }

    /** Hana: what the stability embarked crew cost is multiplied by. */
    public static float crewStability() {
        return fleetWide(HANA) ? 1f - n(HANA, "crew") : 1f;
    }

    /** Noa: what her frame's thrust is multiplied by. */
    public static float thrust(Frame f) {
        return commands(f, NOA) ? 1f + n(NOA, "thrust") : 1f;
    }

    /** Noa: extra burn for the whole fleet. */
    public static int extraBurn() {
        return fleetWide(NOA) ? Math.round(n(NOA, "burn")) : 0;
    }

    /** For the runtime check, which has no fleet. */
    public static boolean testHyperspace;

    private static boolean inHyperspace() {
        if (testHired != null) return testHyperspace;
        return Global.getSector() != null && fromzero.research.Perks.hyperspace(Global.getSector().getPlayerFleet());
    }

    /** Imre: what the weight of the modules on a frame is multiplied by now. */
    public static float phased(Frame f) {
        return inHyperspace() && commands(f, IMRE) ? Math.max(0f, 1f - power()) : 1f;
    }

    /** Vesna: modules on this frame share their synergies wherever they are on it. */
    public static boolean anywhere(Frame f) {
        return commands(f, VESNA);
    }

    /**
     * Vesna: how strong a good synergy on her frame is; {@code touching}: the modules would have it without her. Weaker
     * effects only weaken the ones that are hers.
     */
    public static float synergy(Frame f, boolean touching) {
        if (!anywhere(f)) return 1f;
        float s = power();
        return s >= 1f ? s : touching ? 1f : s;
    }

    /** Vesna: what the fuel for a Transverse Jump is multiplied by. */
    private static float jumpFuel() {
        return fleetWide(VESNA) ? Math.max(0f, 1f - power()) : 1f;
    }

    /** The base game's own number, or another mod's. */
    private static float jumpNormal = -1f;
    private static float jumpSet = -1f;

    /** The base game charges a Transverse Jump this many light-years of fuel: one public number for everybody. */
    private static void jump(float mult) {
        float now = com.fs.starfarer.api.impl.campaign.abilities.FractureJumpAbility.FUEL_USE_MULT;
        if (jumpSet < 0f || now != jumpSet) jumpNormal = now;
        if (mult == 1f) {
            if (jumpSet >= 0f) com.fs.starfarer.api.impl.campaign.abilities.FractureJumpAbility.FUEL_USE_MULT = jumpNormal;
            jumpSet = -1f;
            return;
        }
        jumpSet = jumpNormal * mult;
        com.fs.starfarer.api.impl.campaign.abilities.FractureJumpAbility.FUEL_USE_MULT = jumpSet;
    }

    /** Isaura: the AI core the labs and production modules of her frame work as if they had; null without her. */
    public static String core(Frame f, Module m) {
        Modules.Type t = m == null ? null : m.type();
        return t != null && (Modules.get().isLab(t) || Modules.get().produces(t)) && commands(f, ISAURA) ? coreId() : null;
    }

    /** 1.16.1 (FZ-156, the author: "Production modules and labs with an alpha on one frame"): worse only while effects are weaker. */
    private static String coreId() {
        return power() >= 1f ? Commodities.ALPHA_CORE : power() >= 0.75f ? Commodities.BETA_CORE : Commodities.GAMMA_CORE;
    }

    private static String coreName() {
        return power() >= 1f ? "an Alpha Core" : power() >= 0.75f ? "a Beta Core" : "a Gamma Core";
    }

    /** Isaura: more good traits for a frame ordered at a colony now. */
    public static int orderTraits() {
        return fleetWide(ISAURA) ? Math.round(n(ISAURA, "traits")) : 0;
    }

    /** Caspian: the biggest module of his frame; of several as big, the first that works. Null without him. */
    public static Module biggest(Frame f) {
        if (!commands(f, CASPIAN)) return null;
        Module best = null;
        boolean works = false;
        for (Module m : f.modules()) {
            Modules.Type t = m.type();
            if (t == null || fromzero.flotilla.Rares.isRule(t)) continue;
            int bigger = best == null ? 1 : Integer.compare(t.size(), best.type().size());
            if (bigger < 0 || bigger == 0 && works) continue;
            boolean on = Flotilla.strength(f, m) > 0f;
            if (bigger > 0 || on) {
                best = m;
                works = on;
            }
        }
        return best;
    }

    public static float biggestBonus() {
        return n(CASPIAN, "better");
    }

    // ---- The days ----

    private static boolean lowFuel;
    private static boolean won;
    private static boolean hyper;

    /** Twice a second: the fuel level and the room for metals. True when the fleet's numbers have to follow. */
    public static boolean watch(CampaignFleetAPI fleet) {
        CargoAPI cargo = fleet.getCargo();
        float max = cargo.getMaxFuel();
        float level = max <= 0f ? 1f : Math.max(0f, Math.min(1f, Math.round(cargo.getFuel() / max * 100f) / 100f));
        boolean low = level < n(VASH, "below");
        boolean follow = fleetWide(VASH) && (Math.abs(level - fuelLevel) > 0.005f || low != lowFuel);
        fuelLevel = level;
        lowFuel = low;
        float room = metalRoom(cargo);
        if (Math.abs(room - metalRoom) > 0.5f) {
            metalRoom = room;
            follow = true;
        }
        jump(jumpFuel());
        boolean in = inHyperspace() && fleetWide(IMRE);
        if (in != hyper) {
            hyper = in;
            follow = true;
        }
        if (readStability()) follow = true;
        boolean win = fleetWide(VARRO) && afterWin();
        if (win != won) {
            won = win;
            follow = true;
        }
        return follow;
    }

    /** On every load: nothing of another save's fleet is left. */
    public static void clear() {
        fuelLevel = 1f;
        lowFuel = false;
        won = false;
        hyper = false;
        metalRoom = 0f;
        stabilityLevel = 0;
        jump(1f);
    }

    public static void daily() {
        boolean follow = false;
        for (Captain c : all()) {
            if (!c.hired) continue;
            Frame f = Frames.find(c.frameId);
            // A captain whose frame is gone has none.
            if (f == null) c.frameId = null;
            if (f == null || !f.id.equals(c.daysOn)) {
                c.daysOn = c.frameId;
                c.days = 0;
            }
            if (f == null) continue;
            int before = years(f);
            int[] was = IONE.equals(c.id) ? f.allGrades() : null;
            c.days++;
            if (was != null && years(f) > before) {
                follow = true;
                improved(c, f, was);
            }
            if (FEN.equals(c.id) && c.coin == 0) {
                flip(c, new Random());
                follow = true;
            }
        }
        if (follow) changed();
    }

    private static void improved(Captain c, Frame f, int[] was) {
        int[] now = f.allGrades();
        int i = 0;
        for (Catalog.Property p : Catalog.get().properties.values()) {
            if (now[i] > was[i]) {
                say(c.name() + " improved the " + f.name + ": " + p.name + " is now " + Catalog.grade(now[i]) + ".", c.name());
            }
            i++;
        }
    }

    /** Each month: Lucky Fen's coin. */
    public static void monthly() {
        Captain c = get(FEN);
        if (c == null || !c.hired || c.def() == null) return;
        flip(c, new Random());
        Frame f = Frames.find(c.frameId);
        if (f == null || power() <= 0f) return;
        String pct = percent(c.coin > 0 ? n(FEN, "good") : n(FEN, "bad"));
        say(c.name() + " flipped a coin. Modules on the " + f.name + " work " + pct + " " + (c.coin > 0 ? "better" : "worse")
                + " this month.", c.name());
        changed();
    }

    private static void flip(Captain c, Random random) {
        c.coin = random.nextBoolean() ? 1 : -1;
    }

    private static void say(String text, String name) {
        if (Global.getSector().getCampaignUI() == null) return;
        // The game runs the text through String.format: a bare % breaks it.
        Global.getSector().getCampaignUI().addMessage(text.replace("%", "%%"), Misc.getTextColor(), name, "", Misc.getHighlightColor(),
                Misc.getHighlightColor());
    }

    // ---- Placing them ----

    /**
     * On load and every day: every captain not hired waits in the comm directory of their own market; one whose market is
     * not in this game does not appear.
     */
    public static void place(Random random) {
        List<Captain> list = State.get().captains();
        for (CaptainDefs.Def d : CaptainDefs.get().all()) {
            Captain c = get(d.id);
            if (c != null && c.person != null) portrait(d, c.person);
            if (c != null && c.hired) continue;
            MarketAPI m = homeMarket(d);
            if (c != null && m != null && m.getId().equals(c.marketId) && c.person != null) continue;
            if (c != null) {
                leave(c);
                list.remove(c);
            }
            if (m == null) continue;
            Captain n = arrive(d, m, random);
            if (n != null) list.add(n);
        }
    }

    /** 0.21.0 (FZ-96): captains not hired leave the comm directories while frames and logistics are off, as merchants do. */
    public static void setHidden(boolean hidden) {
        for (Captain c : State.get().captains()) {
            if (c.hired || c.marketId == null) continue;
            fromzero.shop.Merchants.hide(c.person, Global.getSector().getEconomy().getMarket(c.marketId), hidden);
        }
    }

    /** The painted portrait's path, or null. */
    public static String portraitPath(CaptainDefs.Def d) {
        try {
            String path = Global.getSettings().getSpriteName(PORTRAITS, d.id);
            return path == null || path.isEmpty() ? null : path;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 2.0.0 (FZ-158): the path of an effect's icon, or null. */
    public static String skillPath(CaptainDefs.Def d, boolean pilot) {
        try {
            String path = Global.getSettings().getSpriteName(SKILLS, d.id + (pilot ? "_pilot" : "_fleet"));
            return path == null || path.isEmpty() ? null : path;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void portrait(CaptainDefs.Def d, PersonAPI p) {
        String path = portraitPath(d);
        if (path != null) p.setPortraitSprite(path);
    }

    /** Their market: by id first, then by name. Null when it is not in this game. */
    public static MarketAPI homeMarket(CaptainDefs.Def d) {
        for (String id : d.markets) {
            MarketAPI m = Global.getSector().getEconomy().getMarket(id);
            if (usable(m)) return m;
        }
        for (MarketAPI m : Global.getSector().getEconomy().getMarketsCopy()) {
            if (!usable(m) || m.getName() == null) continue;
            for (String name : d.names) if (name.equalsIgnoreCase(m.getName())) return m;
        }
        return null;
    }

    private static boolean usable(MarketAPI m) {
        return m != null && m.isInEconomy() && !m.isPlanetConditionMarketOnly();
    }

    private static Captain arrive(CaptainDefs.Def d, MarketAPI m, Random random) {
        try {
            FactionAPI faction = m.getFaction();
            if (faction == null) return null;
            FullName.Gender g = "male".equals(d.gender) ? FullName.Gender.MALE
                    : "female".equals(d.gender) ? FullName.Gender.FEMALE : FullName.Gender.ANY;
            PersonAPI p = g == FullName.Gender.ANY ? faction.createRandomPerson(random)
                    : faction.createRandomPerson(g, random);
            if (p == null) return null;
            p.setName(new FullName(d.title.isEmpty() ? d.first : d.title, d.title.isEmpty() ? d.last : "", p.getGender()));
            portrait(d, p);
            p.setRankId(POST);
            p.setPostId(POST);
            p.setVoice(Voices.BUSINESS);
            p.setImportance(PersonImportance.HIGH);
            p.getMemoryWithoutUpdate().set(FLAG, d.id);
            p.getMemoryWithoutUpdate().set(IS_CAPTAIN, true);
            p.getMemoryWithoutUpdate().set(PITCH, d.pitch);
            p.setMarket(m);
            m.addPerson(p);
            CommDirectoryAPI dir = m.getCommDirectory();
            if (dir != null) dir.addPerson(p);
            Captain c = new Captain();
            c.id = d.id;
            c.person = p;
            c.marketId = m.getId();
            return c;
        } catch (Throwable t) {
            LOG.warn("From Zero: captain " + d.id + " could not be placed on " + m.getId(), t);
            return null;
        }
    }

    private static void leave(Captain c) {
        MarketAPI m = c.marketId == null ? null : Global.getSector().getEconomy().getMarket(c.marketId);
        if (m == null || c.person == null) return;
        try {
            CommDirectoryAPI dir = m.getCommDirectory();
            if (dir != null) dir.removePerson(c.person);
            m.removePerson(c.person);
        } catch (Throwable t) {
            LOG.warn("From Zero: captain " + c.id + " could not be removed", t);
        }
    }

    // ---- Hiring ----

    /** 1.16.0 (FZ-156): what the captain's own faction has to think of you first, or null when you can hire them. */
    public static String needs(CaptainDefs.Def d) {
        if (d.minRel <= 0f || d.faction == null) return null;
        FactionAPI faction = Global.getSector().getFaction(d.faction);
        if (faction == null || Math.round(faction.getRelToPlayer().getRel() * 100f) >= Math.round(d.minRel * 100f)) return null;
        return "You need a relationship of " + Math.round(d.minRel * 100f) + " with " + faction.getDisplayNameWithArticle() + ".";
    }

    /** Null when hired, or the reason not. */
    public static String hire(String id) {
        CaptainDefs.Def d = CaptainDefs.get().def(id);
        Captain c = get(id);
        if (d == null || c == null) return "There's nobody to hire here.";
        if (c.hired) return d.name() + " already works for you.";
        String no = needs(d);
        if (no != null) return no;
        float credits = Global.getSector().getPlayerFleet().getCargo().getCredits().get();
        if (credits < d.hire) return "You don't have enough credits.";
        Global.getSector().getPlayerFleet().getCargo().getCredits().subtract(d.hire);
        hired(d, c);
        fromzero.Milestones.add("captains", 1);
        return null;
    }

    /** For the console command and New Game Plus: hired at once, free, wherever they are. */
    public static boolean hireFree(String id) {
        CaptainDefs.Def d = CaptainDefs.get().def(id);
        if (d == null) return false;
        Captain c = get(id);
        if (c == null) {
            c = new Captain();
            c.id = id;
            State.get().captains().add(c);
        }
        if (c.hired) return false;
        hired(d, c);
        return true;
    }

    /** They wait without a frame until the player picks them on the Frames page. */
    private static void hired(CaptainDefs.Def d, Captain c) {
        c.hired = true;
        leave(c);
        if (d.ngpCarry) rememberCarry(d.id);
    }

    // ---- New Game Plus - Renewed (Old Ione) ----

    private static void rememberCarry(String id) {
        try {
            JSONObject o = Global.getSettings().fileExistsInCommon(CARRY_FILE)
                    ? new JSONObject(Global.getSettings().readTextFileFromCommon(CARRY_FILE)) : new JSONObject();
            o.put(id, true);
            Global.getSettings().writeTextFileToCommon(CARRY_FILE, o.toString(2));
        } catch (Exception e) {
            LOG.warn("From Zero: could not write " + CARRY_FILE, e);
        }
    }

    /**
     * On the first load of a new game: with New Game Plus - Renewed on, every captain with ngpCarry hired in an earlier
     * game works for the player from the start.
     */
    public static void carryIn() {
        if (!Global.getSettings().getModManager().isModEnabled(NGP_ID)) return;
        try {
            if (!Global.getSettings().fileExistsInCommon(CARRY_FILE)) return;
            JSONObject o = new JSONObject(Global.getSettings().readTextFileFromCommon(CARRY_FILE));
            for (CaptainDefs.Def d : CaptainDefs.get().all()) {
                if (d.ngpCarry && o.optBoolean(d.id, false) && hireFree(d.id)) {
                    say(d.name() + " works for you again.", d.name());
                }
            }
        } catch (Exception e) {
            LOG.warn("From Zero: could not read " + CARRY_FILE, e);
        }
    }
}
