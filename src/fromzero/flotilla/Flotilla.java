package fromzero.flotilla;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import fromzero.frames.Catalog;
import fromzero.frames.Frame;

/**
 * The frames' numbers as plain math over frames and their modules: housing, staffing, strength, synergies, weight,
 * fuel use, sensor profile, supplies, drive bubble push and what the modules add to the fleet. No game calls here, so
 * the runtime check can run it. (The class keeps its 0.3.0 name; players see "fleet".)
 */
public final class Flotilla {

    private Flotilla() {
    }

    /** What every frame and module together adds right now. */
    public static final class Totals {
        public float cargo;
        public float fuel;
        public float crew;
        /** Embarked crew units the frames and quarters can house. */
        public int housing;
        /** Embarked crew units working in modules. */
        public int working;
        /** 0.4.0 (FZ-45): frames and the modules on them. */
        public float weight;
        /** Fuel per light-year. */
        public float fuelUse;
        /** 0.5.0: supplies per month. */
        public float supplies;
        /** 0.5.0 (FZ-30): the frames' push in the drive bubble. */
        public float thrust;
        /** Crew places in modules: what the modules need. */
        public int needed;
        /** 0.7.0: sensor range the modules add (none does yet). */
        public float sensor;
        /** 0.10.0 (FZ-36): research points a day from labs, before research's own bonus. */
        public float research;
        /** 0.11.0 (FZ-25): room in the frames' own stores, and units the Trading Posts may sell a month. */
        public float stores;
        public float trade;
        /** 0.13.0 (FZ-46): the cargo from haulers on frames with Shielded Cargo Holds (part of {@link #cargo}). */
        public float shieldedCargo;
        /** 0.20.0 (FZ-84): stability the Entertainment Decks add. */
        public float stability;
        /**
         * 0.20.0 (FZ-34): fleet support in percent, after diminishing returns (0.20.1, modules.json "supportFull"): fewer
         * supplies a month and less fuel per light-year for every ship and frame (already taken off {@link #supplies} and
         * {@link #fuelUse}), more thrust from the frames' engines (already in {@link #thrust}), more salvage.
         */
        public float maintenance, recycle, mixture, salvage;
        /** 0.26.0 (FZ-108): Vaults of Knowledge Research Facilities the Colonial Research Labs count as. */
        public float colonial;
        /** Colonial Research Lab Modules with crew at work, each counted whole. */
        public int colonialModules;
        /** 0.20.1 (FZ-34 Changes): what the modules add up to before diminishing returns. */
        public float sensorSum, maintenanceSum, recycleSum, mixtureSum, salvageSum;
    }

    /** 0.13.0: the share a frame's fittings and decisions give a frame number (0 before they are loaded). */
    private static float upgrade(Frame f, String stat) {
        return loaded() ? Upgrades.get().share(f, stat) : 0f;
    }

    private static boolean loaded() {
        try {
            Upgrades.get();
            return true;
        } catch (IllegalStateException e) {
            return false;
        }
    }

    /**
     * Embarked crew units a frame houses by itself, before quarters. 0.21.8 (the author: "I have 9 possible embarked crew,
     * while having only 1 quarters (S) module. Wtf? I should have 3."): modules.json cellsPerHousing is 0, so only
     * Quarters and the frame's traits house crew; above 0 it is one unit per that many cells. 0.25.1 (FZ-103): below 0
     * on a Cramped frame, so it takes a place from the fleet's quarters; {@link #totals} never goes under 0.
     */
    public static int frameHousing(Frame f) {
        float per = Modules.get().cellsPerHousing;
        int h = per > 0f ? (int) Math.floor(Grid.cells(f) / per) : 0;
        // 0.9.2 (FZ-60): Spacious and Cramped.
        // 1.14.0 (FZ-150): Old Ione.
        float[] ione = f.traits().isEmpty() ? null : fromzero.captains.Captains.traits();
        for (String id : f.traits()) {
            Catalog.Trait t = Catalog.get().traits.get(id);
            if (t != null) h += ione == null ? t.housing : Math.round(t.housing * ione[t.good ? 0 : 1]);
        }
        return h;
    }

    /** 0.9.2 (FZ-60): the share more (or less) the frame's traits give this module, by its family. */
    public static float traitBonus(Frame f, Module m) {
        if (f == null || m.type() == null) return 0f;
        float b = 0f;
        float[] ione = f.traits().isEmpty() ? null : fromzero.captains.Captains.traits();
        for (String id : f.traits()) {
            Catalog.Trait t = Catalog.get().traits.get(id);
            Float v = t == null ? null : t.families.get(m.type().family);
            if (v != null) b += ione == null ? v : v * ione[t.good ? 0 : 1];
        }
        // 1.14.0 (FZ-150): the captains' effects. 0.13.0: the frame's fittings and decisions.
        // 0.28.0 (FZ-106): the Patchwork's different modules.
        return b + fromzero.frames.Uniques.variety(f) + fromzero.captains.Captains.moduleBonus(f, m)
                + (loaded() ? Upgrades.get().moduleBonus(f, m) : 0f);
    }

    /** The frame's own weight, by its Weight grade (0.13.0: and its fittings and decisions). */
    public static float frameWeight(Frame f) {
        Catalog.Model m = f.model();
        return m == null ? 0f : Math.round(Frame.weight(m, f.grade(Catalog.WEIGHT))
                * Math.max(0f, 1f + upgrade(f, Upgrades.WEIGHT)));
    }

    /** The frame and every module on it. */
    public static float weight(Frame f) {
        float w = frameWeight(f);
        float heaviest = 0f, second = 0f;
        for (Module m : f.modules()) {
            float own = lightened(f, m);
            w += own;
            second = Math.max(second, Math.min(heaviest, own));
            heaviest = Math.max(heaviest, own);
        }
        // 1.14.0 (FZ-150): Marta Keel's frame doesn't feel its heaviest module.
        float cut = fromzero.captains.Captains.heaviestCut(f);
        return cut <= 0f ? w : w - heaviest * Math.min(1f, cut) - second * Math.max(0f, cut - 1f);
    }

    /** 1.14.0 (FZ-150): what this module weighs on this frame, for its card; {@code f} null: in the stock. */
    public static float weight(Frame f, Module m) {
        if (f == null) return m.weight();
        float own = lightened(f, m);
        float cut = own > 0f ? fromzero.captains.Captains.heaviestCut(f) : 0f;
        if (cut <= 0f) return own;
        Module first = heaviest(f, null);
        if (m == first) return own * (1f - Math.min(1f, cut));
        return cut > 1f && m == heaviest(f, first) ? own * (2f - cut) : own;
    }

    /** The module Marta Keel's frame doesn't feel: the first of the heaviest but {@code not}, or null. */
    private static Module heaviest(Frame f, Module not) {
        Module top = null;
        for (Module m : f.modules()) if (m != not && lightened(f, m) > (top == null ? 0f : lightened(f, top))) top = m;
        return top;
    }

    /** A module's weight with what the captains take off any module. */
    private static float lightened(Frame f, Module m) {
        // 0.26.0 (FZ-104): modules touching a Gravity Ring weigh nothing.
        if (m.type() == null || Rares.touches(f, m, Rares.WEIGHTLESS)) return 0f;
        int alike = 0;
        if (fromzero.captains.Captains.countsAlike()) for (Module o : f.modules()) if (o != m && m.type().family.equals(family(o))) alike++;
        return Math.round(m.weight() * fromzero.captains.Captains.weightMult(m, alike) * fromzero.captains.Captains.phased(f));
    }

    public static float fuelUse(Frame f) {
        if (fromzero.captains.Captains.freeFuel(f)) return 0f;
        return Frame.fuelUse(weight(f), f.grade(Catalog.FUEL)) * Math.max(0f, 1f + upgrade(f, Upgrades.FUEL_USE));
    }

    /** 0.28.0 (FZ-115): one ship or frame and its sensor profile, as the game rounds it. */
    public static final class Profile {
        public final String name;
        public final float value;
        public final boolean frame;

        public Profile(String name, float value, boolean frame) {
            this.name = name;
            this.value = Math.round(value);
            this.frame = frame;
        }
    }

    /** Every frame with a sensor profile above 0. */
    public static List<Profile> profiles(List<Frame> frames) {
        List<Profile> out = new ArrayList<>();
        for (Frame f : frames) {
            Profile p = new Profile(f.name, profile(f), true);
            if (p.value > 0f) out.add(p);
        }
        return out;
    }

    /**
     * 0.28.0 (FZ-115, the author: "Sensor detection = 5 biggest ships OR frames"): the {@code most} biggest profiles of
     * ships and frames together, biggest first (a ship before a frame of the same size). Before, the five biggest frames
     * came on top of the five biggest ships.
     */
    public static List<Profile> mostVisible(List<Profile> ships, List<Profile> frames, int most) {
        List<Profile> all = new ArrayList<>(ships);
        all.addAll(frames);
        all.sort((a, b) -> Float.compare(b.value, a.value));
        return new ArrayList<>(all.subList(0, Math.min(most, all.size())));
    }

    public static float sum(List<Profile> list) {
        float s = 0f;
        for (Profile p : list) s += p.value;
        return s;
    }

    public static float profile(Frame f) {
        // 0.26.0 (FZ-104): the Veil Organ.
        if (Rares.has(f, Rares.UNSEEN)) return 0f;
        return Frame.profile(f.model(), f.grade(Catalog.STEALTH))
                * Math.max(0f, 1f + fromzero.research.Research.bonus("profile"))
                * Math.max(0f, 1f + upgrade(f, Upgrades.PROFILE));
    }

    /** 0.7.0: the frame's own supplies a month, by its tier and Maintenance grade; modules add none. */
    public static float supplies(Frame f) {
        float captain = fromzero.captains.Captains.supplies(f);
        if (captain <= 0f) return 0f;
        return captain * Frame.supplies(f.model(), f.grade(Catalog.MAINTENANCE))
                * Math.max(0f, 1f + fromzero.research.Research.bonus("supplies"))
                * Math.max(0f, 1f + upgrade(f, Upgrades.SUPPLIES));
    }

    /** The frame's own engines: its tier's weight times frameThrust, by its Engines grade (0.7.0), whatever it carries. */
    public static float thrust(Frame f) {
        return Frame.thrust(f.model(), f.grade(Catalog.ENGINES))
                * Math.max(0f, 1f + fromzero.research.Research.bonus("thrust"))
                * Math.max(0f, 1f + upgrade(f, Upgrades.THRUST)) * fromzero.captains.Captains.thrust(f);
    }

    /** The category a module shows under, or null. */
    private static String category(Module m) {
        return m.type() == null ? null : Modules.get().categoryOf(m.type());
    }

    /** 0.8.0: a frame's set bonus, its specialization at a level. */
    public static final class Spec {
        public final Modules.Specialization spec;
        public final int level;

        Spec(Modules.Specialization spec, int level) {
            this.spec = spec;
            this.level = level;
        }

        public float bonus() {
            return spec.bonus(level);
        }
    }

    /**
     * 0.7.0 (FZ-55) set bonus, 0.8.0 (the author: "if the tanker has 1 small quarters compartment, it shouldn't destroy the
     * tanker specialization ... 10% rounded up", and "with small stuff, you can only get level 1 ... with at least 1
     * medium of that type, you can ascend to level 2. Then if you have 1 large, ... level 3"): the category whose modules
     * take the most cells, when it has enough modules and the other categories take no more than the slack share of the
     * frame's cells, rounded up. Its level is 1 plus the size rank of its biggest module there. Null when none.
     */
    public static Spec specialization(Frame f) {
        List<Spec> s = specializations(f);
        return s.isEmpty() ? null : s.get(0);
    }

    /**
     * 1.14.0 (FZ-152): every set bonus the frame has: one, or up to two with the fitting for it (the modules of other
     * categories than these still take no more than the slack). The biggest first.
     */
    public static List<Spec> specializations(Frame f) {
        Modules mods = Modules.get();
        java.util.Map<String, int[]> by = new java.util.LinkedHashMap<>();
        int total = 0;
        for (Module m : f.modules()) {
            Modules.Type t = m.type();
            String c = category(m);
            if (t == null || c == null) continue;
            int[] s = by.computeIfAbsent(c, k -> new int[3]);
            s[0] += t.size();
            s[1]++;
            s[2] = Math.max(s[2], Modules.sizeRank(t.size));
            total += t.size();
        }
        List<String> order = new ArrayList<>();
        for (String c : by.keySet()) {
            if (by.get(c)[1] >= mods.specializationMinModules && mods.specialization(c) != null) order.add(c);
        }
        order.sort((a, b) -> by.get(a)[0] != by.get(b)[0] ? by.get(b)[0] - by.get(a)[0] : by.get(b)[1] - by.get(a)[1]);
        int most = loaded() && Upgrades.get().twoSpecializations(f) ? 2 : 1;
        if (order.size() > most) order = order.subList(0, most);
        List<Spec> out = new ArrayList<>();
        if (order.isEmpty()) return out;
        int others = total;
        for (String c : order) others -= by.get(c)[0];
        if (others > (int) Math.ceil(Grid.cells(f) * mods.specializationSlack - 1e-6)) return out;
        for (String c : order) {
            Modules.Specialization sp = mods.specialization(c);
            // 1.14.0 (FZ-150): Ada Kessler.
            int level = by.get(c)[2] + 1 + fromzero.captains.Captains.specLevels();
            // 0.27.0 (FZ-110): Replicator works.
            if ("production".equals(c)) level += Math.round(fromzero.research.Research.bonus("worksLevel"));
            out.add(new Spec(sp, Math.min(level, sp.levels.length)));
        }
        return out;
    }

    /** The specialization that lifts this module, or null. */
    public static Spec specialization(Frame f, Module m) {
        for (Spec s : specializations(f)) if (s.spec.category.equals(category(m))) return s;
        return null;
    }

    /** The set bonus for this module: its share when a specialization of the frame is the module's category. */
    public static float specBonus(Frame f, Module m) {
        Spec s = specialization(f, m);
        return s == null ? 0f : s.bonus();
    }

    /**
     * 0.7.0 (FZ-50, the author: "I have no idea what adding crews to the small fabricator does"): crew-days of work a
     * fabricator does each day, one per crew, more on a Factory.
     */
    public static float workRate(Frame f, Module fab) {
        // 0.25.0 (FZ-101): its full crew's work at its strength, so Autonomous decks and Drone-assisted crews count.
        float s = fab == null ? 0f : strength(f, fab);
        if (s <= 0f) return 0f;
        if (Rares.mirrored(f, fab)) s *= 2f;
        // 0.24.0 (FZ-100, Time-folded workshops): builds take a third of the time (buildSpeed 2: three times the work).
        // 0.25.1 (FZ-103): research's "every module" nodes and Grown modules count here too, as in effect().
        // 0.26.0 (FZ-104): times its amount (1 but for the Fragment Fab, whose crew does more).
        return fab.type().output() * s * lift(bonuses(f, fab, null))
                * Math.max(1f, 1f + fromzero.research.Research.bonus("buildSpeed"));
    }

    /**
     * The extra burn. 0.18.4 (FZ-81, the author: "With just 4 ships, I am able to go into +38 burn", then picked
     * "Ratio-based burn"): thrust DIVIDED by weight, so it is the same for 2 frames or 20. 0.22.0 (FZ-81 Changes 3, the
     * author: "1x = 0 burn. 1.20x = +1, 1.65 = +2, 2x = +3"): +1 for each of {@code steps} the ratio reaches; weight over
     * thrust takes burn away by the same steps, at most {@code maxLoss}. No weight at all: 0; no thrust: -maxLoss.
     */
    public static int burnChange(float thrust, float weight, float[] steps, int maxLoss) {
        if (weight <= 0f) return 0;
        if (thrust <= 0f) return -maxLoss;
        float up = thrust / weight;
        float down = weight / thrust;
        int n = 0;
        if (up >= 1f) {
            for (float s : steps) if (up + 1e-6f >= s) n++;
            return n;
        }
        for (float s : steps) if (down + 1e-6f >= s) n++;
        return -Math.min(maxLoss, n);
    }

    /** {@link #burnChange} with frames.json's steps. */
    public static int burnChange(float thrust, float weight) {
        fromzero.frames.Catalog c = fromzero.frames.Catalog.get();
        return burnChange(thrust, weight, c.burnSteps, c.maxBurnLoss);
    }

    /**
     * The fleet's burn: the base burn plus {@link #burnChange} (the extra burn), between 1 and {@code max}. 0.11.1 (FZ-61
     * Changes): the base is frames.json baseBurn plus research, no longer the slowest ship's burn.
     */
    public static float burn(float base, float thrust, float weight, float[] steps, int maxLoss, float max) {
        return Math.max(1f, Math.min(max, base + burnChange(thrust, weight, steps, maxLoss)));
    }

    /** 0 to 1: the share of its crew the module has. Modules that need nobody always work fully. */
    public static float strength(Module m) {
        return strength(fromzero.research.Perks.frameOf(m), m);
    }

    /** The same for a module of this frame. */
    public static float strength(Frame f, Module m) {
        Modules.Type t = m.type();
        if (t == null) return 0f;
        if (t.crew <= 0) return 1f;
        return strength(f, m, fromzero.research.Perks.autonomousIn(f));
    }

    private static float strength(Frame f, Module m, Module auto) {
        Modules.Type t = m.type();
        if (t == null) return 0f;
        if (t.crew <= 0) return 1f;
        // 0.25.0 (FZ-101): Autonomous decks (one module a frame needs nobody), Drone-assisted crews (one crew less).
        // 0.26.0 (FZ-104): next to a Swarm Nest nobody is needed.
        if (fromzero.research.Perks.unmanned(f, m, auto)) return 1f;
        int needed = fromzero.research.Perks.crewNeeded(f, m);
        // 1.10.0 (FZ-140): a rule can leave it with no crew to need.
        if (needed <= 0) return 1f;
        return Math.max(0f, Math.min(1f, m.assigned / (float) needed));
    }

    private static Set<String> families(Frame f) {
        Set<String> out = new HashSet<>();
        for (Module m : f.modules()) if (m.type() != null) out.add(m.type().family);
        return out;
    }

    private static String family(Module m) {
        return m.type() == null ? null : m.type().family;
    }

    /** The synergies that lift this module, on this frame, in this flotilla. */
    public static List<Modules.Synergy> synergies(Frame f, Module m, List<Frame> all) {
        List<Modules.Synergy> out = new ArrayList<>();
        Modules.Type t = m.type();
        if (t == null) return out;
        Set<String> here = families(f);
        for (Modules.Synergy y : Modules.get().synergies) {
            if (Modules.SET.equals(y.scope)) {
                if (f.modules().size() >= y.minModules && here.size() == 1) out.add(y);
            } else if (Modules.TOUCH.equals(y.scope)) {
                if (!t.family.equals(y.family)) continue;
                if (found(y, f, m, y.good() && fromzero.captains.Captains.anywhere(f))) out.add(y);
            } else if (Modules.ALONE.equals(y.scope)) {
                if (t.family.equals(y.family) && Grid.neighbours(f, m).isEmpty()) out.add(y);
            } else if (Modules.FLEET.equals(y.scope)) {
                if (!t.family.equals(y.family)) continue;
                int frames = 0;
                for (Frame g : all) {
                    // 0.8.0 (the author: "Tank Farm ... require 3 specialization tankers"): count specialized frames.
                    if (y.specialization != null) {
                        for (Spec s : specializations(g)) if (s.spec.id.equals(y.specialization)) frames++;
                    } else if (families(g).contains(y.family)) {
                        frames++;
                    }
                }
                if (frames >= y.minFrames) out.add(y);
            }
        }
        return out;
    }

    /**
     * 1.1.0 (FZ-123): the modules that count as adjacent for a synergy: those sharing an edge and, for good ones with
     * Symbiosis, those that meet at a corner. Bad ones never reach over a corner, so the research can't hurt.
     */
    static List<Module> near(Frame f, Module m, boolean good) {
        return near(f, m, good, good && fromzero.captains.Captains.anywhere(f));
    }

    /** 1.16.0 (FZ-156): with {@code all} (Vesna Holm) every other module on the frame. */
    private static List<Module> near(Frame f, Module m, boolean good, boolean all) {
        if (all) {
            List<Module> others = new ArrayList<>(f.modules());
            others.remove(m);
            return others;
        }
        List<Module> out = Grid.neighbours(f, m);
        if (!good || !fromzero.research.Perks.on("corners")) return out;
        for (Module o : f.modules()) if (!out.contains(o) && Grid.corner(m, o)) out.add(o);
        return out;
    }

    /** This neighbor is one the synergy needs: its family or rule, and for Full chain what is next to it. */
    private static boolean partner(Modules.Synergy y, Frame f, Module o) {
        return partner(y, f, o, y.good() && fromzero.captains.Captains.anywhere(f));
    }

    private static boolean partner(Modules.Synergy y, Frame f, Module o, boolean all) {
        if (y.touchingRule != null ? !Rares.is(o, y.touchingRule) : !y.touching.equals(family(o))) return false;
        if (y.through == null) return true;
        for (Module q : near(f, o, y.good(), all)) if (y.through.equals(family(q))) return true;
        return false;
    }

    /** Whether {@code m} has enough neighbors for this synergy; {@code all}: the whole frame is next to it. */
    private static boolean found(Modules.Synergy y, Frame f, Module m, boolean all) {
        int n = 0;
        for (Module o : near(f, m, y.good(), all)) if (partner(y, f, o, all)) n++;
        return n >= y.atLeast;
    }

    /** 1.16.0 (FZ-156): how strong Vesna Holm makes this synergy of {@code m}: 1 but for the rules on captains' effects. */
    private static float captain(Modules.Synergy y, Frame f, Module m) {
        if (f == null || !y.good() || !Modules.TOUCH.equals(y.scope) || fromzero.captains.Captains.power() == 1f
                || !fromzero.captains.Captains.anywhere(f)) return 1f;
        return fromzero.captains.Captains.synergy(f, found(y, f, m, false));
    }

    /**
     * The modules that share a synergy with {@code m}, either way: the ones it lifts and the ones that lift it, for the
     * outlines on hover. True: a good one; false: at least one hurts. 1.1.0: Full chain links its two ends too.
     */
    public static java.util.Map<Module, Boolean> partners(Frame f, Module m) {
        java.util.Map<Module, Boolean> out = new java.util.LinkedHashMap<>();
        if (family(m) == null) return out;
        for (Modules.Synergy y : Modules.get().synergies) {
            if (!Modules.TOUCH.equals(y.scope)) continue;
            for (Module lifted : f.modules()) {
                if (!y.family.equals(family(lifted))) continue;
                for (Module o : near(f, lifted, y.good())) {
                    if (!partner(y, f, o)) continue;
                    link(out, m, lifted, o, y.good());
                    if (y.through == null) continue;
                    for (Module q : near(f, o, y.good())) if (y.through.equals(family(q))) link(out, m, lifted, q, y.good());
                }
            }
        }
        return out;
    }

    private static void link(java.util.Map<Module, Boolean> out, Module m, Module a, Module b, boolean good) {
        if (a != b && (m == a || m == b)) out.merge(m == a ? b : a, good, (x, z) -> x && z);
    }

    /** 1.1.0 (FZ-123): how strong good synergies are: Handshake protocol and Symbiosis add half each. */
    private static float power(Modules.Synergy y) {
        return y.good() ? Math.max(0f, 1f + fromzero.research.Research.bonus("synergies")) : 1f;
    }

    /** The share a synergy gives now. */
    public static float share(Modules.Synergy y) {
        return y.bonus * power(y);
    }

    /** The flat amount a synergy gives now, in whole units: 1 more crew room is 2 with both research nodes. */
    public static int plus(Modules.Synergy y) {
        return y.flat < 0f ? Math.round(y.flat) : (int) Math.floor(y.flat * power(y) + 1e-4f);
    }

    /** The same for a module on a frame. */
    public static float share(Modules.Synergy y, Frame f, Module m) {
        return share(y) * captain(y, f, m);
    }

    public static int plus(Modules.Synergy y, Frame f, Module m) {
        float k = captain(y, f, m);
        return k == 1f || y.flat < 0f ? plus(y) : (int) Math.floor(y.flat * power(y) * k + 1e-4f);
    }

    public static float bonus(Frame f, Module m, List<Frame> all) {
        return bonusOf(f, m, synergies(f, m, all));
    }

    private static float bonusOf(Frame f, Module m, List<Modules.Synergy> found) {
        float b = 0f;
        for (Modules.Synergy y : found) b += share(y, f, m);
        return b;
    }

    /** 0.7.0: what the synergies add to the amount (such as 1 more embarked crew housed). */
    public static float flat(Frame f, Module m, List<Frame> all) {
        return flatOf(f, m, synergies(f, m, all));
    }

    private static float flatOf(Frame f, Module m, List<Modules.Synergy> found) {
        float b = 0f;
        for (Modules.Synergy y : found) b += plus(y, f, m);
        return b;
    }

    /**
     * 0.28.0 (FZ-116, the author: "scan other effects for ... numbers that can stack so much? Add diminishing effects to
     * those"): everything that makes one module do more, added up: its synergies, its frame's specialization, traits,
     * captains, fittings and decisions, research and the months it has grown.
     */
    public static float bonuses(Frame f, Module m, List<Frame> all) {
        return bonusesWith(f, m, f == null ? null : synergies(f, m, all));
    }

    private static float bonusesWith(Frame f, Module m, List<Modules.Synergy> found) {
        float b = (f == null ? 0f : specBonus(f, m) + traitBonus(f, m))
                // 0.10.0: research's "every module" nodes. 0.24.0 (FZ-100): what the module gained on its frame.
                + fromzero.research.Research.bonus("modules") + fromzero.research.Perks.grown(m);
        if (found != null) b += bonusOf(f, m, found);
        // Research makes a Module Fab faster.
        if (m.type().isFabricator()) return b + fromzero.research.Research.bonus("fabricate");
        // 0.27.0: Two shifts and Production lines (FZ-110).
        return b + fromzero.research.Perks.works(f, m);
    }

    /** What {@link #bonuses} come to: in full up to modules.json bonusFull, less and less above it. 1 is no change. */
    public static float lift(float bonuses) {
        return Math.max(0f, 1f + Modules.diminish(false, Modules.get().bonusFull, bonuses));
    }

    /**
     * What the module adds now: its amount, lifted by its synergies and its frame's specialization, plus the synergies'
     * flat amounts, times its strength.
     */
    public static float effect(Frame f, Module m, List<Frame> all) {
        Modules.Type t = m.type();
        if (t == null) return 0f;
        return effect(f, m, all, t.crew <= 0 ? null : fromzero.research.Perks.autonomousIn(f),
                Modules.get().produces(t) ? fromzero.research.Perks.fractal(all) : null);
    }

    /**
     * 1.13.3: the same with the frame's module that needs nobody ({@code auto}) and the fleet's doubled one ({@code fractal})
     * already known, so {@link #totals} looks for them once and not for every module.
     */
    private static float effect(Frame f, Module m, List<Frame> all, Module auto, Module fractal) {
        Modules.Type t = m.type();
        if (t == null) return 0f;
        List<Modules.Synergy> found = synergies(f, m, all);
        float base = t.amount * lift(bonusesWith(f, m, found)) + flatOf(f, m, found);
        // 0.27.0: Fractal works (0.27.2: the fleet's biggest production module).
        if (fractal == m) base *= 2f;
        // 0.17.0 (FZ-80): an AI core in a storage module: its flat amount, then its multiplier.
        Modules.Core c = Modules.get().effectiveCore(Rares.core(f, m));
        if (c != null && c.storage > 0f && Modules.get().isStorage(t)) base = (base + c.storageFlat) * c.storage;
        // 0.26.0 (FZ-104): the Fractal Mirror.
        if (Rares.mirrored(f, m)) base *= 2f;
        return Math.max(0f, base * strength(f, m, auto));
    }

    /**
     * 0.12.0 (FZ-67): the research a day its AI core adds to a lab that makes {@code perDay} without it (0 with none).
     * 1.4.0 (FZ-126): a share of the lab's own, up to the core's limit.
     */
    public static float coreResearch(Frame f, Module m, float perDay) {
        Modules.Core c = Modules.get().effectiveCore(Rares.core(f, m));
        if (c == null || fromzero.RuleHooks.noLabCores()) return 0f;
        return Math.min(perDay * (c.research - 1f), c.researchMax * fromzero.RuleHooks.research());
    }

    /**
     * 0.12.0 (FZ-67): what a production module's AI core does to the goods it uses (1 with none). 0.27.0 (FZ-110): and
     * Closed loops. 1.14.0 (FZ-150): and Dell Iyer.
     */
    public static float coreUses(Frame f, Module m) {
        Modules.Core c = Modules.get().effectiveCore(Rares.core(f, m));
        return (c == null ? 1f : c.uses) * Math.max(0f, 1f + fromzero.research.Research.bonus("worksUses"))
                * fromzero.captains.Captains.uses(f);
    }

    /** What its AI core does to the goods it makes (1 with none). 0.27.0 (FZ-110): and the frame's colony item. */
    public static float coreMakes(Frame f, Module m) {
        Modules.Core c = Modules.get().effectiveCore(Rares.core(f, m));
        return (c == null ? 1f : c.makes) * ColonyItems.makes(f, m) * fromzero.RuleHooks.makes();
    }

    public static Totals totals(List<Frame> frames) {
        Totals t = new Totals();
        Module fractal = fromzero.research.Perks.fractal(frames);
        for (Frame f : frames) {
            Module auto = fromzero.research.Perks.autonomousIn(f);
            // 1.14.0 (FZ-150): and what Hollis Brandt makes room for.
            t.housing += frameHousing(f) + fromzero.captains.Captains.housing(f);
            t.weight += weight(f);
            t.fuelUse += fuelUse(f);
            t.supplies += supplies(f);
            t.thrust += thrust(f);
            // 0.13.0 (FZ-46): Auxiliary Fuel Tanks and the like.
            // 0.24.0 (FZ-100, Black holds): every frame's cargo counts as shielded.
            boolean shielded = (loaded() && Upgrades.get().shielded(f)) || fromzero.research.Perks.on("blackHolds");
            // 1.14.0 (FZ-150, FZ-152): and cargo space from Petra Solvang and Expanded Cargo Holds.
            float hold = fromzero.captains.Captains.cargo(f);
            if (loaded()) {
                t.fuel += Upgrades.get().fuelSpace(f);
                hold += Upgrades.get().cargoSpace(f);
                t.housing += Upgrades.get().housing(f);
                t.sensor += Upgrades.get().sensors(f);
            }
            t.cargo += hold;
            if (shielded) t.shieldedCargo += hold;
            for (Module m : f.modules()) {
                Modules.Type type = m.type();
                if (type == null) continue;
                t.working += m.assigned;
                t.needed += fromzero.research.Perks.unmanned(f, m, auto) ? 0
                        : Math.max(0, fromzero.research.Perks.crewNeeded(f, m));
                Modules.Family fam = Modules.get().family(type.family);
                float e = effect(f, m, frames, auto, fractal);
                if (fam == null) continue;
                if (Modules.CARGO.equals(fam.effect)) {
                    t.cargo += e;
                    if (shielded) t.shieldedCargo += e;
                } else if (Modules.FUEL.equals(fam.effect)) t.fuel += e;
                else if (Modules.CREW.equals(fam.effect)) t.crew += e;
                else if (Modules.HOUSING.equals(fam.effect)) t.housing += (int) Math.floor(e);
                else if (Modules.SENSOR.equals(fam.effect)) t.sensor += e;
                else if (Modules.RESEARCH.equals(fam.effect)) t.research += e;
                else if (Modules.STORES.equals(fam.effect)) t.stores += e;
                else if (Modules.TRADE.equals(fam.effect)) t.trade += e;
                else if (Modules.STABILITY.equals(fam.effect)) t.stability += e;
                else if (Modules.MAINTENANCE.equals(fam.effect)) t.maintenance += e;
                else if (Modules.RECYCLE.equals(fam.effect)) t.recycle += e;
                else if (Modules.MIXTURE.equals(fam.effect)) t.mixture += e;
                else if (Modules.SALVAGE.equals(fam.effect)) t.salvage += e;
                else if (Modules.COLONIAL.equals(fam.effect)) {
                    t.colonial += e;
                    if (e > 0f) t.colonialModules++;
                }
            }
        }
        t.housing = Math.max(0, t.housing);
        // 0.20.0 (FZ-34): fleet support worked into the fleet's numbers; 0.20.1 (FZ-34 Changes): diminishing returns, no
        // limits.
        Modules mods = Modules.get();
        t.sensorSum = t.sensor;
        t.sensor = mods.diminish(Modules.SENSOR, t.sensor);
        t.maintenanceSum = t.maintenance;
        t.maintenance = mods.diminish(Modules.MAINTENANCE, t.maintenance);
        t.recycleSum = t.recycle;
        t.recycle = mods.diminish(Modules.RECYCLE, t.recycle);
        t.mixtureSum = t.mixture;
        t.mixture = mods.diminish(Modules.MIXTURE, t.mixture);
        t.salvageSum = t.salvage;
        t.salvage = mods.diminish(Modules.SALVAGE, t.salvage);
        t.supplies *= Math.max(0f, 1f - t.maintenance / 100f);
        t.fuelUse *= Math.max(0f, 1f - t.recycle / 100f);
        t.thrust *= 1f + t.mixture / 100f;
        t.sensor = Math.round(t.sensor);
        t.cargo = Math.round(t.cargo);
        t.shieldedCargo = Math.min(t.cargo, Math.round(t.shieldedCargo));
        // 0.14.0 (FZ-26): Trade contacts and Trade network.
        t.trade = Math.round(t.trade * Math.max(0f, 1f + fromzero.research.Research.bonus("tradeCap")));
        t.fuel = Math.round(t.fuel);
        t.crew = Math.round(t.crew);
        return t;
    }

    /** Embarked crew units not working in a module. */
    public static int spare(int embarked, List<Frame> frames) {
        return Math.max(0, embarked - totals(frames).working);
    }

    /**
     * Puts spare units into modules that lack crew, in order. Returns how many were placed.
     */
    public static int fill(int spare, List<Frame> frames) {
        int placed = 0;
        for (Frame f : frames) {
            for (Module m : f.modules()) {
                Modules.Type t = m.type();
                if (t == null || t.crew <= 0 || fromzero.research.Perks.unmanned(f, m)) continue;
                int want = fromzero.research.Perks.crewNeeded(f, m) - m.assigned;
                int give = Math.min(want, spare - placed);
                if (give > 0) {
                    m.assigned += give;
                    placed += give;
                }
            }
        }
        return placed;
    }

    /** Days a build still needs at this many crew-days of work a day. */
    public static float daysLeft(Build b, float rate) {
        Modules.Type t = b.type();
        if (t == null) return 0f;
        float left = Math.max(0f, t.work() - b.done);
        return rate <= 0f ? Float.POSITIVE_INFINITY : left / rate;
    }
}
