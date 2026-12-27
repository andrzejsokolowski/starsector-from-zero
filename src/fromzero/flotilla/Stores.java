package fromzero.flotilla;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.SubmarketAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Submarkets;
import com.fs.starfarer.api.util.Misc;

import fromzero.State;
import fromzero.frames.Frame;
import fromzero.frames.Frames;
import fromzero.req.Requirement;

/**
 * 0.11.0 (FZ-25): the frames' own stores. One pool of goods for the fleet, room from Stores modules, separate from the
 * fleet's cargo. People use food, domestic and luxury goods (12 : 4 : 1); production modules use, make and need goods in
 * stock. Below a good's minimum it is bought at any market you dock at; above its maximum a Trading Post sells it, and without
 * a working one it goes to the fleet's cargo (1.13.0, {@link #spill}). What is above the minimum also pays for builds, orders
 * and research (0.27.0, {@code GamePlayer}).
 * Supplies made go to the fleet's cargo, fuel to its fuel. Stability is one number for the fleet; since 0.12.0 it speeds
 * production and research up or slows them down ({@link #work}), and at 0 brings mutinies ({@link Mutiny}).
 */
public final class Stores {

    private Stores() {
    }

    /** What one tick moved, for the Stores page and the runtime check. */
    public static final class Tick {
        public final Map<String, Float> used = new LinkedHashMap<>();
        public final Map<String, Float> made = new LinkedHashMap<>();
        /** Goods people use, by the share that was missing. */
        public final Map<String, Float> shortages = new LinkedHashMap<>();
        /** 0.27.0 (FZ-111): the part of {@link #used} that production modules took. */
        public final Map<String, Float> inputs = new LinkedHashMap<>();
        /** 0.27.0: the kinds of production module that worked, by type id: the best share of full work any had. */
        public final Map<String, Float> ran = new LinkedHashMap<>();
        /** 0.27.0: the kinds with crew that made nothing, by type id, and why ("no ore in the stores"). */
        public final Map<String, String> stopped = new LinkedHashMap<>();
        public float supplies;
        public float fuel;
    }

    // ---- The math (no game needed) ----

    /**
     * One share {@code f} of a month: people first, then every production module. {@code stock} changes in place.
     * {@code room} is the free room in the stores, {@code suppliesRoom} and {@code fuelRoom} the room in the fleet's cargo
     * and fuel tanks.
     */
    public static Tick run(List<Frame> frames, int embarked, Map<String, Float> stock, float room, float suppliesRoom,
            float fuelRoom, float f) {
        return run(frames, embarked, stock, room, suppliesRoom, fuelRoom, f, 1f);
    }

    /**
     * 0.12.0: the same with {@code work}, the share stability gives production (FZ-27); each module's AI core changes what
     * it uses and makes (FZ-67).
     */
    public static Tick run(List<Frame> frames, int embarked, Map<String, Float> stock, float room, float suppliesRoom,
            float fuelRoom, float f, float work) {
        Tick t = new Tick();
        // People: food, domestic and luxury goods; 0.13.0 (FZ-64): plus what the frames' decisions use.
        for (Map.Entry<String, Float> e : needs(frames, embarked).entrySet()) {
            float need = e.getValue() * f;
            if (need <= 0f) continue;
            float have = get(stock, e.getKey());
            float take = Math.min(have, need);
            put(stock, e.getKey(), have - take);
            room += take;
            add(t.used, e.getKey(), take);
            if (take < need - 1e-4f) t.shortages.put(e.getKey(), (need - take) / need);
        }
        // Production: short inputs or tools give a matching share. 0.27.2: so does more of it than the fleet can run.
        work *= running(productionCells(frames));
        for (Frame fr : frames) {
            for (Module m : fr.modules()) {
                Modules.Type type = m.type();
                if (type == null || type.makes.isEmpty() && type.uses.isEmpty()) continue;
                Map<String, Float> uses = m.uses();
                Map<String, Float> makes = m.makes();
                float base = scale(fr, m, frames);
                if (base <= 0f) continue;
                float scale = base * Math.max(0f, work);
                if (scale <= 0f) continue;
                float useK = scale * Flotilla.coreUses(fr, m);
                float makeK = scale * Flotilla.coreMakes(fr, m);
                float eff = 1f;
                // 0.27.0 (FZ-111): what holds it back most: a good that is short, or where there is no room.
                String lacks = null;
                String full = null;
                for (Map.Entry<String, Float> u : uses.entrySet()) {
                    float need = u.getValue() * useK * f;
                    float e = need > 0f ? get(stock, u.getKey()) / need : 1f;
                    if (e < eff) {
                        eff = e;
                        lacks = u.getKey();
                    }
                }
                // Tools are needed in stock for the module as built, whatever its core, its bonuses (0.27.0) or the
                // fleet's mood.
                float strength = Flotilla.strength(fr, m);
                for (Map.Entry<String, Float> u : type.tools.entrySet()) {
                    float need = u.getValue() * strength;
                    float e = need > 0f ? get(stock, u.getKey()) / need : 1f;
                    if (e < eff) {
                        eff = e;
                        lacks = u.getKey();
                    }
                }
                // Room for what it makes: in the stores, the fleet's cargo (supplies) or its tanks (fuel).
                float intoStores = 0f;
                for (Map.Entry<String, Float> mk : makes.entrySet()) {
                    float out = mk.getValue() * makeK * f;
                    if (Commodities.SUPPLIES.equals(mk.getKey())) {
                        if (out > 0f && suppliesRoom / out < eff) {
                            eff = suppliesRoom / out;
                            full = "there's no room in your cargo hold";
                        }
                    } else if (Commodities.FUEL.equals(mk.getKey())) {
                        if (out > 0f && fuelRoom / out < eff) {
                            eff = fuelRoom / out;
                            full = "your fuel tanks are full";
                        }
                    } else {
                        intoStores += out;
                    }
                }
                float freed = 0f;
                for (Map.Entry<String, Float> u : uses.entrySet()) freed += u.getValue() * useK * f;
                if (intoStores > 0f) {
                    float e = (room + freed * Math.min(1f, eff)) / intoStores;
                    if (e < eff) {
                        eff = e;
                        full = "there's no room in your stores";
                    }
                }
                eff = Math.max(0f, Math.min(1f, eff));
                String kind = kind(m);
                if (eff < STOPPED) t.stopped.putIfAbsent(kind, full != null ? full : "you don't have enough " + name(lacks) + " in your stores");
                else t.ran.merge(kind, eff, Math::max);
                if (eff <= 0f) continue;
                for (Map.Entry<String, Float> u : uses.entrySet()) {
                    float take = u.getValue() * useK * f * eff;
                    put(stock, u.getKey(), Math.max(0f, get(stock, u.getKey()) - take));
                    room += take;
                    add(t.used, u.getKey(), take);
                    add(t.inputs, u.getKey(), take);
                }
                for (Map.Entry<String, Float> mk : makes.entrySet()) {
                    float out = mk.getValue() * makeK * f * eff;
                    if (Commodities.SUPPLIES.equals(mk.getKey())) {
                        t.supplies += out;
                        suppliesRoom -= out;
                    } else if (Commodities.FUEL.equals(mk.getKey())) {
                        t.fuel += out;
                        fuelRoom -= out;
                    } else {
                        put(stock, mk.getKey(), get(stock, mk.getKey()) + out);
                        room -= out;
                    }
                    add(t.made, mk.getKey(), out);
                }
            }
        }
        // Two of a kind, one of them short: that kind works.
        t.stopped.keySet().removeAll(t.ran.keySet());
        return t;
    }

    /** 1.9.0 (FZ-138): after the type id of a module that is switched over, in {@link #kind}. */
    private static final String SWITCHED = "+alt";

    /** 1.9.0 (FZ-138): the kind of production a module does: its type, and which goods it is switched to. */
    static String kind(Module m) {
        return m.alt && m.type().switches() ? m.type + SWITCHED : m.type;
    }

    private static Modules.Type typeOf(String kind) {
        return Modules.get().type(kind.endsWith(SWITCHED) ? kind.substring(0, kind.length() - SWITCHED.length()) : kind);
    }

    /** What a kind of production makes ({@link #kind}); empty for a module that is gone. */
    public static Map<String, Float> makes(String kind) {
        Modules.Type t = typeOf(kind);
        return t == null ? new LinkedHashMap<>() : t.makes(kind.endsWith(SWITCHED));
    }

    /** Under this share of full work a production module counts as stopped. */
    private static final float STOPPED = 0.01f;

    /**
     * 0.27.0 (FZ-111): the kinds of production module that stopped and were not said to yet ({@code known}, kept up to date
     * here). A kind is news again only after it worked at half its full rate or more, so goods that trickle in don't
     * repeat the message every few days.
     */
    public static List<String> newlyStopped(Tick t, List<String> known) {
        known.removeIf(id -> !t.stopped.containsKey(id) && (!t.ran.containsKey(id) || t.ran.get(id) >= 0.5f));
        List<String> out = new ArrayList<>();
        for (String id : t.stopped.keySet()) {
            if (known.contains(id)) continue;
            known.add(id);
            out.add(id);
        }
        return out;
    }

    /**
     * What people and the frames' decisions use a month, by commodity id: people's goods first (food, domestic, luxury),
     * then any other good a decision uses.
     */
    public static Map<String, Float> needs(List<Frame> frames, int embarked) {
        Modules mods = Modules.get();
        Map<String, Float> out = new LinkedHashMap<>();
        // 0.24.0 (FZ-100, Substrate rations): people need less food and domestic goods.
        float rations = Math.max(0f, 1f + fromzero.research.Research.bonus("rations"));
        // 0.26.0 (FZ-104): the crew in Cryo Quarters use nothing.
        int people = Math.max(0, embarked - Rares.fed(frames));
        for (String id : peopleOrder()) {
            boolean cut = Commodities.FOOD.equals(id) || Commodities.DOMESTIC_GOODS.equals(id);
            out.put(id, mods.people.get(id) * people * (cut ? rations : 1f));
        }
        // 0.26.0 (FZ-107): the miners' drugs.
        int miners = miners(frames);
        if (miners > 0) for (Map.Entry<String, Float> e : mods.minerGoods.entrySet()) {
            out.merge(e.getKey(), e.getValue() * miners, Float::sum);
        }
        Map<String, Float> decided = decisionGoods(frames);
        for (Map.Entry<String, Float> e : decided.entrySet()) out.merge(e.getKey(), e.getValue(), Float::sum);
        return out;
    }

    /** 0.26.0 (FZ-107): crew units working in Mining Drone Bays. */
    public static int miners(List<Frame> frames) {
        int n = 0;
        for (Frame f : frames) {
            for (Module m : f.modules()) {
                Modules.Family fam = m.type() == null ? null : Modules.get().family(m.type().family);
                if (fam != null && Modules.MINE.equals(fam.effect)) n += m.assigned;
            }
        }
        return n;
    }

    /** 0.26.0 (FZ-107): the share of their work miners do with these shortages (1 with all their drugs). */
    public static float minersWork(Map<String, Float> shortages) {
        Modules mods = Modules.get();
        float worst = 0f;
        for (String id : mods.minerGoods.keySet()) worst = Math.max(worst, get(shortages, id));
        return Math.max(0f, 1f - mods.minerShort * Math.min(1f, worst));
    }

    /** Goods the frames' decisions use a month (none before 0.13.0's files are loaded). */
    public static Map<String, Float> decisionGoods(List<Frame> frames) {
        try {
            return Upgrades.get().goods(frames);
        } catch (IllegalStateException e) {
            return new LinkedHashMap<>();
        }
    }

    /** How hard a production module works: its crew, synergies, set bonus, traits, captain and research. */
    static float scale(Frame f, Module m, List<Frame> all) {
        Modules.Type t = m.type();
        if (t.amount > 0f) return Flotilla.effect(f, m, all) / t.amount;
        return Flotilla.strength(f, m);
    }

    /** 0.27.2 (FZ-110): cells of production modules at work (with crew, or needing none) in the whole fleet. */
    public static int productionCells(List<Frame> frames) {
        Modules mods = Modules.get();
        int n = 0;
        for (Frame f : frames) {
            for (Module m : f.modules()) {
                if (mods.produces(m.type()) && Flotilla.strength(f, m) > 0f) n += m.type().size();
            }
        }
        return n;
    }

    /**
     * 0.27.2 (FZ-110, the author: "Cut both"): how fast production modules work with this many cells of them: all of them
     * slow down to match past modules.json productionCells, whatever frame they are on.
     */
    public static float running(int cells) {
        float most = Modules.get().productionCells;
        return cells <= most ? 1f : most / cells;
    }

    private static float get(Map<String, Float> m, String k) {
        Float v = m.get(k);
        return v == null ? 0f : v;
    }

    private static void put(Map<String, Float> m, String k, float v) {
        if (v <= 1e-4f) m.remove(k);
        else m.put(k, v);
    }

    private static void add(Map<String, Float> m, String k, float v) {
        if (v <= 0f) return;
        m.put(k, get(m, k) + v);
    }

    /** Room in the stores from every Stores module. */
    public static float capacity(List<Frame> frames) {
        return Flotilla.totals(frames).stores;
    }

    public static float used(Map<String, Float> stock) {
        float u = 0f;
        for (float v : stock.values()) u += v;
        return u;
    }

    /** Stability: base, plus the average Charisma of captains on frames, minus each short good's share of its weight. */
    public static float stability(float charisma, Map<String, Float> shortages) {
        Modules mods = Modules.get();
        float s = mods.stabilityBase + charisma;
        for (Map.Entry<String, Float> e : shortages.entrySet()) {
            Float w = mods.shortStability.get(e.getKey());
            if (w != null) s -= w * Math.min(1f, e.getValue()) + 1e-6f;
        }
        return fromzero.RuleHooks.stability(s, mods.stabilityMax);
    }

    // ---- In the game ----

    public static Map<String, Float> stock() {
        return State.get().stores();
    }

    public static float capacity() {
        return capacity(Frames.owned());
    }

    /**
     * The Charisma stability of captains on frames, added up. 0.22.0 (FZ-84 Changes, the author: "S tier charismatics
     * should contribute +1 stab to the fleet as a whole"): only S gives any (+1 each); Charisma's other grades work on
     * the labs, Berthing and Quarters of their frame (Captains.work).
     */
    public static float charisma() {
        float sum = 0f;
        for (fromzero.captains.Captain c : fromzero.captains.Captains.hired()) {
            if (c.frameId == null || Frames.find(c.frameId) == null) continue;
            sum += fromzero.captains.Captains.stability(c);
        }
        return sum;
    }

    /** 0.13.0 (FZ-64): what the frames' decisions add to stability. */
    public static float decisions() {
        return Upgrades.get().stability(Frames.owned());
    }

    /** 0.20.0 (FZ-84): what the Entertainment Decks add to stability. */
    public static float entertainment() {
        return Flotilla.totals(Frames.owned()).stability;
    }

    /**
     * 0.20.0 (FZ-84, the author: "Stability needs to go down with amount of embarked crew"): the stability this many
     * embarked crew units take (0 or less).
     */
    public static float crewStability(int embarked) {
        return -Math.max(0, embarked) * Modules.get().crewStability;
    }

    public static float stability() {
        return stability(charisma() + decisions() + entertainment() + crewStability(Crew.embarked())
                + fromzero.research.Research.bonus("stability"), State.get().shortages());
    }

    /**
     * 0.12.0 (FZ-27): the share of their normal work production and research do at this stability: each point above or
     * below the base is stabilityStep more or less (0 is 75%, 10 is 125% with the defaults).
     */
    public static float work(float stability) {
        Modules mods = Modules.get();
        return Math.max(0f, 1f + mods.stabilityStep * (stability - mods.stabilityBase));
    }

    public static float work() {
        return work(stability());
    }

    /**
     * What people use a month now, by commodity id, the most used first (food, domestic, luxury). 0.13.0: with what the
     * frames' decisions use.
     */
    public static Map<String, Float> peopleUse() {
        return needs(Frames.owned(), Crew.embarked());
    }

    /** The goods people use, the most used first (the file's order is not kept when it is read). */
    public static List<String> peopleOrder() {
        List<String> ids = new ArrayList<>(Modules.get().people.keySet());
        ids.sort((a, b) -> Float.compare(Modules.get().people.get(b), Modules.get().people.get(a)));
        return ids;
    }

    /** 0.27.0 (FZ-111): what {@code id} the stores can give for a cost: whole units above its minimum. */
    public static float spare(String id) {
        return spare(get(stock(), id), min(id));
    }

    static float spare(float have, float min) {
        return Math.max(0f, (float) Math.floor(have - min + 1e-3f));
    }

    public static void take(String id, float units) {
        put(stock(), id, Math.max(0f, get(stock(), id) - units));
    }

    /**
     * 0.27.0 (FZ-111, the author: "do ... 28"): what production really uses and makes a month as things are now: the next
     * tick's work with today's goods and room, times the ticks of a month. Nothing is moved.
     */
    public static Tick rateNow() {
        float f = tickShare();
        CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
        Map<String, Float> stock = new HashMap<>(stock());
        Tick t = run(Frames.owned(), Crew.embarked(), stock, Math.max(0f, capacity() - used(stock)), suppliesRoom(cargo),
                fuelRoom(cargo), f, work());
        for (Map<String, Float> m : java.util.Arrays.asList(t.used, t.made, t.inputs)) {
            for (Map.Entry<String, Float> e : m.entrySet()) e.setValue(e.getValue() / f);
        }
        return t;
    }

    /** An economy tick's share of a month. */
    private static float tickShare() {
        return 1f / Global.getSettings().getFloat("economyIterPerMonth");
    }

    private static float suppliesRoom(CargoAPI cargo) {
        return Math.max(0f, cargo.getMaxCapacity() - cargo.getSpaceUsed());
    }

    private static float fuelRoom(CargoAPI cargo) {
        return Math.max(0f, cargo.getMaxFuel() - cargo.getFuel());
    }

    /** What production modules use and make a month at full inputs, by commodity id. */
    public static Map<String, Float>[] productionRates() {
        @SuppressWarnings("unchecked")
        Map<String, Float>[] out = new Map[] {new LinkedHashMap<String, Float>(), new LinkedHashMap<String, Float>()};
        List<Frame> frames = Frames.owned();
        // 0.25.1 (FZ-103): counted once, not once a module: it goes over the whole fleet.
        float work = work() * running(productionCells(frames));
        for (Frame f : frames) {
            for (Module m : f.modules()) {
                Modules.Type t = m.type();
                if (t == null) continue;
                float scale = t.makes.isEmpty() && t.uses.isEmpty() ? 0f : scale(f, m, frames) * work;
                for (Map.Entry<String, Float> u : m.uses().entrySet()) {
                    add(out[0], u.getKey(), u.getValue() * scale * Flotilla.coreUses(f, m));
                }
                for (Map.Entry<String, Float> u : m.makes().entrySet()) {
                    add(out[1], u.getKey(), u.getValue() * scale * Flotilla.coreMakes(f, m));
                }
            }
        }
        return out;
    }

    /** Every good the Stores page lists: what people use, what is in stock, has a limit, or is used or made. */
    public static List<String> goods() {
        // People's goods first, the most used first; then the rest by name.
        Set<String> rest = new java.util.TreeSet<>();
        State s = State.get();
        rest.addAll(s.stores().keySet());
        rest.addAll(s.stockMin().keySet());
        rest.addAll(s.stockMax().keySet());
        rest.remove(ALL);
        Map<String, Float>[] rates = productionRates();
        rest.addAll(rates[0].keySet());
        rest.addAll(rates[1].keySet());
        for (Frame f : Frames.owned()) for (Module m : f.modules()) if (m.type() != null) rest.addAll(m.type().tools.keySet());
        // 0.26.0 (FZ-107): and whatever else the crew and the decisions use (the miners' drugs).
        for (Map.Entry<String, Float> e : peopleUse().entrySet()) if (e.getValue() > 0f) rest.add(e.getKey());
        Set<String> out = new LinkedHashSet<>(peopleOrder());
        out.addAll(rest);
        return new ArrayList<>(out);
    }

    public static float min(String id) {
        Float v = State.get().stockMin().get(id);
        return v == null ? 0f : v;
    }

    /** 0.27.0 (FZ-111): the id in {@link State#stockMax} of the one maximum for every good without its own. */
    public static final String ALL = "*";

    /** The maximum, or -1 for none. 0.27.0: the good's own, else the one for every good. */
    public static float max(String id) {
        return max(State.get().stockMax().get(id), State.get().stockMax().get(ALL), min(id));
    }

    static float max(Float own, Float all, float min) {
        return own != null ? own : all != null ? Math.max(all, min) : -1f;
    }

    /** Whether the good has a maximum of its own. */
    public static boolean ownMax(String id) {
        return State.get().stockMax().containsKey(id);
    }

    public static void setMin(String id, float v) {
        if (v <= 0f) State.get().stockMin().remove(id);
        else State.get().stockMin().put(id, v);
        // A maximum below the minimum would sell what was just bought.
        float mx = max(id);
        if (mx >= 0f && mx < v) State.get().stockMax().put(id, v);
    }

    public static void setMax(String id, float v) {
        if (v < 0f) State.get().stockMax().remove(id);
        else State.get().stockMax().put(id, Math.max(v, min(id)));
    }

    /** Units the Trading Posts may still sell this month. */
    public static float sellLeft() {
        return Math.max(0f, Flotilla.totals(Frames.owned()).trade - State.get().soldThisMonth());
    }

    /** Each economy tick: its share of a month of people and production. */
    public static void economyTick() {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet == null) return;
        State s = State.get();
        CargoAPI cargo = fleet.getCargo();
        float room = Math.max(0f, capacity() - used(s.stores()));
        Tick t = run(Frames.owned(), Crew.embarked(), s.stores(), room, suppliesRoom(cargo), fuelRoom(cargo), tickShare(),
                work());
        if (t.supplies > 0f) cargo.addSupplies(t.supplies);
        if (t.fuel > 0f) cargo.addFuel(t.fuel);
        float made = 0f;
        for (float v : t.made.values()) made += v;
        fromzero.Milestones.add("made", made);
        s.shortages().clear();
        s.shortages().putAll(t.shortages);
        // 0.27.0 (FZ-111): one message when production stops.
        List<String> said = new ArrayList<>();
        for (String id : newlyStopped(t, s.productionStopped())) {
            String line = stopLine(id, t.stopped.get(id));
            // 1.9.0 (FZ-138): refineries on both kinds of ore may stop for the same reason.
            if (!said.contains(line)) said.add(line);
        }
        if (!said.isEmpty() && Global.getSector().getCampaignUI() != null) {
            Global.getSector().getCampaignUI().addMessage(String.join(" ", said),
                    Misc.getHighlightColor());
        }
    }

    /** "Your Refinery (S) stopped because you don't have enough ore in your stores." */
    public static String stopLine(String kind, String why) {
        Modules.Type t = typeOf(kind);
        return "Your " + (t == null ? kind : t.name) + " stopped because " + why + ".";
    }

    /** Each month: the Trading Posts may sell their full amount again. */
    public static void monthly() {
        State.get().setSoldThisMonth(0f);
    }

    /**
     * Docked at a market: above a good's maximum the Trading Posts sell it; below its minimum it is bought (any market,
     * no module needed). 0.25.1 (FZ-103): sold first, so full stores have room for what is bought.
     */
    public static void docked(MarketAPI market) {
        if (market == null || market.isPlanetConditionMarketOnly()) return;
        // 0.24.0 (FZ-100, Ghost brokers): Trading Posts sell at hostile markets too; the stores buy only where welcome.
        boolean hostile = market.getFaction() != null
                && market.getFaction().isHostileTo(Global.getSector().getPlayerFaction());
        if (hostile && !fromzero.research.Perks.on("hostileTrade")) return;
        // 0.27.0 (FZ-111): your own colonies trade too: most have no open market. No tariff there.
        boolean own = market.isPlayerOwned();
        SubmarketAPI open = market.getSubmarket(Submarkets.SUBMARKET_OPEN);
        CargoAPI marketCargo = open == null ? null : open.getCargo();
        if (marketCargo == null && !own) return;
        CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
        State s = State.get();
        Map<String, Float> stock = s.stores();
        List<String> sold = new ArrayList<>();
        float earned = sell(market, marketCargo, sold);
        float room = Math.max(0f, capacity() - used(stock));
        // 0.14.0 (FZ-26): Bulk buying and Customs clearance cut the tariff the stores pay.
        float tariff = own || market.getTariff() == null ? 0f : market.getTariff().getModifiedValue() * buyTariffMult();
        List<String> bought = new ArrayList<>();
        float spent = 0f;
        for (String id : goods()) {
            if (hostile) break;
            float want = min(id) - (float) Math.floor(get(stock, id));
            if (want < 1f) continue;
            // 0.26.0 (FZ-107): nothing illegal is bought on an open market.
            if (market.isIllegal(id)) continue;
            // The open market's cargo is only filled once its trade screen opens: what the market has decides instead.
            com.fs.starfarer.api.campaign.econ.CommodityOnMarketAPI com = market.getCommodityData(id);
            if (com == null || com.getAvailable() <= 0) continue;
            float units = (float) Math.floor(Math.min(want, room));
            if (units < 1f) continue;
            float price = market.getSupplyPrice(id, units, true) * (1f + tariff);
            float credits = cargo.getCredits().get();
            if (price > credits) {
                units = (float) Math.floor(units * credits / Math.max(1f, price));
                if (units < 1f) continue;
                price = market.getSupplyPrice(id, units, true) * (1f + tariff);
            }
            cargo.getCredits().subtract(price);
            if (marketCargo != null) {
                marketCargo.removeCommodity(id, Math.min(units, marketCargo.getCommodityQuantity(id)));
            }
            put(stock, id, get(stock, id) + units);
            room -= units;
            spent += price;
            bought.add(Requirement.num(units) + " " + name(id));
        }
        logTrade(market, bought, spent, sold, earned, false);
    }

    /**
     * 0.24.0 (FZ-100, Swarm couriers, the author: "but at full price, otherwise it's a straight nerf"): the Trading Posts
     * sell at a market without docking, at the price they get docked.
     */
    public static void courierSale(MarketAPI market) {
        if (market == null) return;
        SubmarketAPI open = market.getSubmarket(Submarkets.SUBMARKET_OPEN);
        if (open == null || open.getCargo() == null) return;
        List<String> sold = new ArrayList<>();
        float earned = sell(market, open.getCargo(), sold);
        logTrade(market, new ArrayList<>(), 0f, sold, earned, true);
    }

    /** Above each good's maximum the Trading Posts sell (this month's room). Lists what went; returns the credits. */
    private static float sell(MarketAPI market, CargoAPI marketCargo, List<String> sold) {
        CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
        State s = State.get();
        Map<String, Float> stock = s.stores();
        float earned = 0f;
        float left = sellLeft();
        for (String id : goods()) {
            float mx = max(id);
            if (mx < 0f || left < 1f || market.isIllegal(id)) continue;
            float units = (float) Math.floor(Math.min(get(stock, id) - mx, left));
            if (units < 1f) continue;
            float price = market.getDemandPrice(id, units, true) * sellShare();
            put(stock, id, get(stock, id) - units);
            if (marketCargo != null) marketCargo.addCommodity(id, units);
            cargo.getCredits().add(price);
            left -= units;
            s.setSoldThisMonth(s.soldThisMonth() + units);
            earned += price;
            sold.add(Requirement.num(units) + " " + name(id));
        }
        fromzero.Milestones.add("traded", earned);
        return earned;
    }

    /** The trade log's line and one message each for what was bought and sold. */
    private static void logTrade(MarketAPI market, List<String> bought, float spent, List<String> sold, float earned,
            boolean courier) {
        State s = State.get();
        // 0.14.0 (FZ-26): the trade log, newest first.
        if (!bought.isEmpty() || !sold.isEmpty()) {
            TradeEntry e = new TradeEntry();
            e.at = Global.getSector().getClock().getTimestamp();
            e.market = market.getName() + (courier ? " (courier)" : "");
            e.bought = String.join(", ", bought);
            e.spent = spent;
            e.sold = String.join(", ", sold);
            e.earned = earned;
            log(s.tradeLog(), e);
        }
        if (Global.getSector().getCampaignUI() == null) return;
        if (!bought.isEmpty()) {
            Global.getSector().getCampaignUI().addMessage("Your stores bought " + String.join(", ", bought) + " for "
                    + Misc.getDGSCredits(spent) + ".", Misc.getTextColor(), Misc.getDGSCredits(spent), null,
                    Misc.getHighlightColor(), null);
        }
        if (!sold.isEmpty()) {
            Global.getSector().getCampaignUI().addMessage("Your Trading Posts sold " + String.join(", ", sold)
                    + (courier ? " at " + market.getName() + " by courier" : "") + " for "
                    + Misc.getDGSCredits(earned) + ".", Misc.getTextColor(), Misc.getDGSCredits(earned), null,
                    Misc.getHighlightColor(), null);
        }
    }

    /** 0.14.0 (FZ-26): how many trades the log keeps. */
    public static final int LOG_SIZE = 12;

    /** Puts a trade first in the log and drops the oldest past {@link #LOG_SIZE}. */
    public static void log(List<TradeEntry> log, TradeEntry e) {
        log.add(0, e);
        while (log.size() > LOG_SIZE) log.remove(log.size() - 1);
    }

    /** 0.14.0 (FZ-26): the share of a market's tariff the stores pay when they buy (Bulk buying, Customs clearance). */
    public static float buyTariffMult() {
        return Math.max(0f, 1f + fromzero.research.Research.bonus("buyTariff"));
    }

    /** 0.14.0 (FZ-26): the share of the market price Trading Posts sell at (Brokers). */
    public static float sellShare() {
        return Modules.get().sellShare + fromzero.research.Research.bonus("sellShare");
    }

    /**
     * 0.17.0 (FZ-32, FZ-75): goods from mining and suction go into the stores as far as there is room; returns what went in.
     */
    public static Map<String, Float> receive(Map<String, Float> goods) {
        Map<String, Float> stock = State.get().stores();
        float room = Math.max(0f, capacity() - used(stock));
        Map<String, Float> took = new LinkedHashMap<>();
        for (Map.Entry<String, Float> g : goods.entrySet()) {
            float in = Math.min(room, g.getValue());
            if (in < 0.5f) continue;
            put(stock, g.getKey(), get(stock, g.getKey()) + in);
            room -= in;
            took.put(g.getKey(), in);
        }
        return took;
    }

    // ---- 1.13.0 (FZ-145): mined goods and the room in the stores ----

    /** What mining and suction brought in, by where it went. */
    public static final class Gathered {
        public final Map<String, Float> stores = new LinkedHashMap<>();
        public final Map<String, Float> cargo = new LinkedHashMap<>();

        public Map<String, Float> all() {
            Map<String, Float> out = new LinkedHashMap<>(stores);
            for (Map.Entry<String, Float> c : cargo.entrySet()) out.merge(c.getKey(), c.getValue(), Float::sum);
            return out;
        }
    }

    /** The goods below their minimum and how much of each is missing: gathered goods leave this much room free. */
    public static Map<String, Float> missing(Map<String, Float> stock, Map<String, Float> min) {
        Map<String, Float> out = new LinkedHashMap<>();
        // As on the Stores page: people's goods first.
        Set<String> order = new LinkedHashSet<>(peopleOrder());
        order.addAll(new java.util.TreeSet<>(min.keySet()));
        for (String id : order) {
            float lacks = get(min, id) - get(stock, id);
            if (lacks >= 0.5f) out.put(id, lacks);
        }
        return out;
    }

    /**
     * Puts gathered goods away. Each good goes into the stores up to its maximum, and never into the room other goods below
     * their minimum need. A good with a maximum sends the rest to the cargo hold ({@code hold} units of room), and what
     * doesn't fit there goes back to the stores. {@code max} gives -1 for a good without a maximum. {@code stock} changes in
     * place.
     */
    public static Gathered gather(Map<String, Float> goods, Map<String, Float> stock, Map<String, Float> min,
            java.util.function.Function<String, Float> max, float room, float hold) {
        Gathered out = new Gathered();
        for (Map.Entry<String, Float> g : goods.entrySet()) {
            String id = g.getKey();
            float kept = 0f;
            for (Map.Entry<String, Float> m : missing(stock, min).entrySet()) {
                if (!m.getKey().equals(id)) kept += m.getValue();
            }
            float free = Math.max(0f, room - kept);
            float mx = max.apply(id);
            float rest = g.getValue();
            float in = Math.min(free, mx < 0f ? rest : Math.min(rest, Math.max(0f, mx - get(stock, id))));
            rest -= in;
            if (mx >= 0f) {
                float over = Math.min(Math.round(rest), (float) Math.floor(hold));
                if (over >= 1f) {
                    out.cargo.put(id, over);
                    hold -= over;
                    rest = Math.max(0f, rest - over);
                }
            }
            in = Math.min(free, in + rest);
            if (in < 0.5f) continue;
            put(stock, id, get(stock, id) + in);
            room -= in;
            out.stores.put(id, in);
        }
        return out;
    }

    /** With less room than this in the hold, goods wait in the stores instead of trickling over a unit at a time. */
    static final float SPILL_LEAST = 10f;

    /** Takes what is above each maximum out of {@code stock}, as far as {@code hold} has room, and says what it was. */
    public static Map<String, Float> spill(Map<String, Float> stock, java.util.function.Function<String, Float> max,
            float hold) {
        Map<String, Float> over = new LinkedHashMap<>();
        float all = 0f;
        for (Map.Entry<String, Float> e : new java.util.TreeMap<>(stock).entrySet()) {
            float mx = max.apply(e.getKey());
            float units = mx < 0f ? 0f : (float) Math.floor(e.getValue() - mx + 1e-3f);
            if (units < 1f) continue;
            over.put(e.getKey(), units);
            all += units;
        }
        Map<String, Float> out = new LinkedHashMap<>();
        if (all > hold && hold < SPILL_LEAST) return out;
        for (Map.Entry<String, Float> e : over.entrySet()) {
            float units = Math.min(e.getValue(), (float) Math.floor(hold));
            if (units < 1f) break;
            put(stock, e.getKey(), get(stock, e.getKey()) - units);
            hold -= units;
            out.put(e.getKey(), units);
        }
        return out;
    }

    /** Whether a Trading Post with crew sells what is above the maximums. */
    public static boolean selling() {
        return Flotilla.totals(Frames.owned()).trade > 0f;
    }

    /** What mining and suction found, into the stores and the cargo hold. */
    public static Gathered gather(Map<String, Float> goods) {
        CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
        State s = State.get();
        boolean selling = selling();
        Gathered got = gather(goods, s.stores(), s.stockMin(), id -> selling ? -1f : max(id),
                Math.max(0f, capacity() - used(s.stores())), suppliesRoom(cargo));
        for (Map.Entry<String, Float> g : got.cargo.entrySet()) cargo.addCommodity(g.getKey(), g.getValue());
        return got;
    }

    /** Each day: without a working Trading Post, what is above the maximums goes to the cargo hold. */
    public static void spill() {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet == null || State.get().stockMax().isEmpty() || selling()) return;
        Map<String, Float> moved = spill(State.get().stores(), Stores::max, suppliesRoom(fleet.getCargo()));
        if (moved.isEmpty()) return;
        for (Map.Entry<String, Float> g : moved.entrySet()) fleet.getCargo().addCommodity(g.getKey(), g.getValue());
        if (Global.getSector().getCampaignUI() == null) return;
        Global.getSector().getCampaignUI().addMessage("Your stores held more than the maximum you set, so "
                + Extraction.list(moved) + " went to your cargo hold.");
    }

    /** Why these gathered goods found no room: "your stores are full". A good with a maximum had no room in the hold either. */
    static String noRoom(Map<String, Float> goods) {
        if (!selling()) for (String id : goods.keySet()) if (max(id) >= 0f) return "your cargo hold is full";
        Map<String, Float> missing = missing(stock(), State.get().stockMin());
        if (capacity() - used(stock()) < 1f || missing.isEmpty()) return "your stores are full";
        List<String> names = new ArrayList<>();
        for (String id : missing.keySet()) names.add(name(id));
        return "the room left in your stores is kept for " + Extraction.and(names);
    }

    public static String name(String id) {
        try {
            return Global.getSettings().getCommoditySpec(id).getName().toLowerCase();
        } catch (RuntimeException e) {
            return id;
        }
    }
}
