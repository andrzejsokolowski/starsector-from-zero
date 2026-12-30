package fromzero.production;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.WeaponAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.loading.FighterWingSpecAPI;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import com.fs.starfarer.api.util.Misc;

import fromzero.State;
import fromzero.flotilla.Flotilla;
import fromzero.flotilla.Module;
import fromzero.flotilla.Modules;
import fromzero.flotilla.Workshop;
import fromzero.frames.Frame;
import fromzero.frames.Frames;
import fromzero.req.GamePlayer;
import fromzero.research.Research;

/**
 * 0.18.0 (FZ-82, the author: "Make a research in the high tech tier for fleet -> Nanoforge usage. This will unlock a new
 * screen ... S should allow you to create weapons, wings and frigates. M should allow you to make destroyers and
 * cruisers. L should allow you to make capitals. XL should allow you to make everything, but also faster and cheaper."):
 * the Production queue. Nanoforge modules on frames, with their crew, work the queue in order, one line each; a free
 * Nanoforge takes the first waiting line it can build, or one unit of a line another Nanoforge is working. Each unit is
 * paid when a Nanoforge starts it (its base value, times the Nanoforge's costMult) and takes its base value in work.
 * Ships join the fleet as bare hulls; weapons and wings go to the cargo. Bigger Nanoforges build what the smaller ones
 * build too.
 */
public final class Production {

    private Production() {
    }

    /** Below this an item still takes this much work, so nothing is made for free in no time. */
    public static final float MIN_VALUE = 500f;

    /**
     * The Production page is open once a finished node raises the "production" stat, or while a Nanoforge is on your frames
     * (0.26.0, FZ-104: a found one works without the research).
     */
    public static boolean unlocked() {
        return Research.bonus("production") > 0f || (Global.getSector() != null && !forges().isEmpty());
    }

    // ---- Plain math (RuntimeCheck) ----

    /** 0 (S) for weapons, wings and frigates, 1 (M) for destroyers and cruisers, 2 (L) for capitals. */
    public static int classOf(String kind, int hullSizeRank) {
        if (!ProdJob.SHIP.equals(kind)) return 0;
        return hullSizeRank <= 0 ? 0 : hullSizeRank <= 2 ? 1 : 2;
    }

    /**
     * A Nanoforge builds every class up to its own size: S class 0, M up to 1, L and XL everything. 0.26.0: the Domain
     * Nanoforge (M) builds as an L.
     */
    public static boolean builds(Modules.Type forge, int cls) {
        return forge != null && forge.nanoforge && forge.forgeRank() >= cls;
    }

    /** "S", "M" or "L": the smallest Nanoforge that builds this class. */
    public static String smallestFor(int cls) {
        return cls <= 0 ? "S" : cls == 1 ? "M" : "L";
    }

    /** What a unit costs at this Nanoforge (the XL builds cheaper); its base value when no Nanoforge is named. */
    public static float price(float value, Modules.Type forge) {
        return Math.max(MIN_VALUE, value) * (forge == null ? 1f : forge.costMult);
    }

    /** The work a unit takes, in credits' worth. */
    public static float work(float value) {
        return Math.max(MIN_VALUE, value);
    }

    /**
     * Credits' worth of work a Nanoforge does a day: its amount (thousands) at its crew's strength, with what lifts every
     * module (synergies, the frame's set bonus and traits, research), and fabricator research (Assembly drones).
     */
    public static float rate(Frame f, Module forge, List<Frame> all) {
        Modules.Type t = forge == null ? null : forge.type();
        if (t == null || !t.nanoforge) return 0f;
        // 0.25.0 (FZ-101, Fabricator feedback): faster while the stores hold more metals than their minimum.
        float feedback = metalsAboveMin() ? Math.max(0f, Research.bonus("forgeFeedback")) : 0f;
        return Flotilla.effect(f, forge, all) * 1000f * Math.max(0f, 1f + Research.bonus("fabricate")) * (1f + feedback)
                * fromzero.RuleHooks.forgeSpeed();
    }

    /** Fabricator feedback: the stores hold more metals than their minimum (false outside a game). */
    public static boolean metalsAboveMin() {
        if (com.fs.starfarer.api.Global.getSector() == null) return false;
        Float have = fromzero.State.get().stores().get(com.fs.starfarer.api.impl.campaign.ids.Commodities.METALS);
        return have != null && have > fromzero.flotilla.Stores.min(com.fs.starfarer.api.impl.campaign.ids.Commodities.METALS);
    }

    // ---- What can be built ----

    private static List<Item> cached;
    private static int cachedSig = -1;

    /** 0.25.1 (FZ-103): on every load: another save may know as many blueprints, but others. */
    public static void clear() {
        cached = null;
        cachedSig = -1;
    }

    /** Every ship hull, weapon and fighter wing the player's faction knows, as the game's own production lists them. */
    public static List<Item> items() {
        FactionAPI pf = Global.getSector().getPlayerFaction();
        int sig = pf.getKnownShips().size() * 31 * 31 + pf.getKnownWeapons().size() * 31 + pf.getKnownFighters().size();
        if (cached != null && sig == cachedSig) return cached;
        List<Item> out = new ArrayList<>();
        for (String id : pf.getKnownShips()) {
            Item it = ship(id);
            if (it != null) out.add(it);
        }
        for (String id : pf.getKnownWeapons()) {
            Item it = weapon(id);
            if (it != null) out.add(it);
        }
        for (String id : pf.getKnownFighters()) {
            Item it = wing(id);
            if (it != null) out.add(it);
        }
        cached = out;
        cachedSig = sig;
        return out;
    }

    public static Item item(String kind, String id) {
        if (kind == null || id == null) return null;
        for (Item it : items()) if (it.kind.equals(kind) && it.id.equals(id)) return it;
        // Not known any more (a blueprint from a mod that was removed): still described when the game has it.
        if (ProdJob.SHIP.equals(kind)) return ship(id);
        if (ProdJob.WEAPON.equals(kind)) return weapon(id);
        return ProdJob.WING.equals(kind) ? wing(id) : null;
    }

    public static Item item(ProdJob j) {
        return j == null ? null : item(j.kind, j.spec);
    }

    private static Item ship(String id) {
        ShipHullSpecAPI s;
        try {
            s = Global.getSettings().getHullSpec(id);
        } catch (RuntimeException e) {
            return null;
        }
        if (s == null || s.getHullSize() == ShipAPI.HullSize.FIGHTER || s.getHullSize() == ShipAPI.HullSize.DEFAULT
                || s.getHints().contains(ShipHullSpecAPI.ShipTypeHints.STATION) || id.startsWith("fz_")) {
            return null;
        }
        Item it = new Item();
        it.kind = ProdJob.SHIP;
        it.id = id;
        it.name = s.getHullName();
        int rank = hullRank(s.getHullSize());
        it.sizeOrder = rank;
        it.size = HULL_SIZES[rank];
        it.cls = classOf(ProdJob.SHIP, rank);
        it.type = s.isCivilianNonCarrier() ? "Civilian" : s.isPhase() ? "Phase" : s.isCarrier() ? "Carrier" : "Warship";
        it.design = design(s.getManufacturer());
        it.value = s.getBaseValue();
        it.sprite = s.getSpriteName();
        return it;
    }

    private static final String[] HULL_SIZES = {"Frigate", "Destroyer", "Cruiser", "Capital"};

    private static int hullRank(ShipAPI.HullSize h) {
        if (h == ShipAPI.HullSize.DESTROYER) return 1;
        if (h == ShipAPI.HullSize.CRUISER) return 2;
        if (h == ShipAPI.HullSize.CAPITAL_SHIP) return 3;
        return 0;
    }

    private static Item weapon(String id) {
        WeaponSpecAPI w;
        try {
            w = Global.getSettings().getWeaponSpec(id);
        } catch (RuntimeException e) {
            return null;
        }
        if (w == null || w.getAIHints().contains(WeaponAPI.AIHints.SYSTEM)) return null;
        WeaponAPI.WeaponType type = w.getType();
        if (type == WeaponAPI.WeaponType.SYSTEM || type == WeaponAPI.WeaponType.DECORATIVE
                || type == WeaponAPI.WeaponType.BUILT_IN || type == WeaponAPI.WeaponType.LAUNCH_BAY
                || type == WeaponAPI.WeaponType.STATION_MODULE) {
            return null;
        }
        Item it = new Item();
        it.kind = ProdJob.WEAPON;
        it.id = id;
        it.name = w.getWeaponName();
        WeaponAPI.WeaponSize size = w.getSize();
        it.sizeOrder = size == WeaponAPI.WeaponSize.LARGE ? 2 : size == WeaponAPI.WeaponSize.MEDIUM ? 1 : 0;
        it.size = it.sizeOrder == 2 ? "Large" : it.sizeOrder == 1 ? "Medium" : "Small";
        it.cls = 0;
        it.type = title(type.name());
        it.design = design(w.getManufacturer());
        it.value = w.getBaseValue();
        it.sprite = w.getTurretSpriteName();
        return it;
    }

    private static Item wing(String id) {
        FighterWingSpecAPI f;
        try {
            f = Global.getSettings().getFighterWingSpec(id);
        } catch (RuntimeException e) {
            return null;
        }
        if (f == null) return null;
        Item it = new Item();
        it.kind = ProdJob.WING;
        it.id = id;
        it.name = f.getWingName();
        it.size = "Wing";
        it.sizeOrder = 0;
        it.cls = 0;
        it.type = f.getRole() == null ? "Fighter" : title(f.getRole().name());
        ShipHullSpecAPI hull = f.getVariant() == null ? null : f.getVariant().getHullSpec();
        it.design = design(hull == null ? null : hull.getManufacturer());
        it.value = f.getBaseValue();
        it.sprite = hull == null ? null : hull.getSpriteName();
        return it;
    }

    private static String design(String manufacturer) {
        return manufacturer == null || manufacturer.trim().isEmpty() ? "Common" : manufacturer.trim();
    }

    /** "BALLISTIC" to "Ballistic", "LAUNCH_BAY" to "Launch bay". */
    static String title(String s) {
        String t = s.toLowerCase().replace('_', ' ');
        return t.isEmpty() ? t : Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    // ---- The Nanoforges ----

    /** Nanoforge modules placed on frames. */
    public static List<Module> forges() {
        List<Module> out = new ArrayList<>();
        for (Frame f : Frames.owned()) {
            for (Module m : f.modules()) if (m.type() != null && m.type().nanoforge) out.add(m);
        }
        return out;
    }

    public static Module forgeById(String id) {
        if (id == null) return null;
        for (Module m : forges()) if (id.equals(m.id)) return m;
        return null;
    }

    /** Credits' worth of work this Nanoforge does a day. */
    public static float rate(Module forge) {
        return rate(Workshop.frameOf(forge), forge, Frames.owned());
    }

    /**
     * 1.13.3: what your Nanoforges can do for each class of item now, worked out once: the Production page asks for every
     * item you know, and how fast a Nanoforge works takes the whole fleet to work out.
     */
    public static final class Offer {
        private static final int CLASSES = 3;
        private final boolean[] builds = new boolean[CLASSES];
        /** The lowest costMult among all that build it, and among those with crew. */
        private final float[] any = new float[CLASSES];
        private final float[] crewed = new float[CLASSES];
        private final float[] rate = new float[CLASSES];

        public Offer() {
            java.util.Arrays.fill(any, Float.MAX_VALUE);
            java.util.Arrays.fill(crewed, Float.MAX_VALUE);
            List<Frame> all = Frames.owned();
            for (Frame f : all) {
                for (Module m : f.modules()) {
                    Modules.Type t = m.type();
                    if (t == null || !t.nanoforge) continue;
                    float r = rate(f, m, all);
                    for (int c = 0; c < CLASSES; c++) {
                        if (!Production.builds(t, c)) continue;
                        builds[c] = true;
                        any[c] = Math.min(any[c], t.costMult);
                        if (r > 0f) crewed[c] = Math.min(crewed[c], t.costMult);
                        rate[c] = Math.max(rate[c], r);
                    }
                }
            }
        }

        /** True when one of your Nanoforges, crewed or not, builds this item. */
        public boolean builds(Item it) {
            return builds[it.cls];
        }

        /**
         * The lowest price among your crewed Nanoforges that build it (one without crew takes no work); among all that
         * build it when none has crew; its base value when none builds it.
         */
        public float price(Item it) {
            float mult = crewed[it.cls] < Float.MAX_VALUE ? crewed[it.cls] : any[it.cls] < Float.MAX_VALUE ? any[it.cls] : 1f;
            return Math.max(MIN_VALUE, it.value) * mult;
        }

        /** Days one unit takes at your fastest Nanoforge that builds it; infinite when none can. */
        public float days(Item it) {
            return rate[it.cls] <= 0f ? Float.POSITIVE_INFINITY : work(it.value) / rate[it.cls];
        }
    }

    /** {@link Offer#price} for one item. */
    public static float bestPrice(Item it) {
        return new Offer().price(it);
    }

    // ---- The queue ----

    public static List<ProdJob> queue() {
        return State.get().production();
    }

    /** Adds so many of an item at the end of the queue (onto the last line when it is the same item). */
    public static ProdJob add(Item it, int count) {
        if (it == null || count <= 0) return null;
        List<ProdJob> q = queue();
        ProdJob last = q.isEmpty() ? null : q.get(q.size() - 1);
        if (last != null && last.kind.equals(it.kind) && last.spec.equals(it.id)) {
            last.count += count;
        } else {
            last = new ProdJob();
            last.id = State.get().newId("prod");
            last.kind = it.kind;
            last.spec = it.id;
            last.count = count;
            q.add(last);
        }
        takeWaiting();
        return last;
    }

    /** Takes a line out of the queue. The credits for work not done on the unit in hand come back. */
    public static float cancel(ProdJob j) {
        if (j == null || !queue().remove(j)) return 0f;
        float back = 0f;
        if (j.paid > 0f) {
            Item it = item(j);
            float w = it == null ? 1f : work(it.value);
            back = j.paid * Math.max(0f, 1f - Math.min(1f, j.done / w));
            GamePlayer.INSTANCE.addCredits(back);
        }
        takeWaiting();
        return back;
    }

    /** 0.27.0 (FZ-111): a line goes to the front of the queue, or one place up. */
    public static void moveUp(ProdJob j, boolean top) {
        fromzero.flotilla.Workshop.moveUp(queue(), j, top);
        takeWaiting();
    }

    /** Free Nanoforges with crew take the first waiting line they build, or one unit of a line another one works. */
    public static void takeWaiting() {
        List<ProdJob> q = queue();
        Set<String> busy = new HashSet<>();
        for (ProdJob j : q) {
            Module f = forgeById(j.forge);
            // A Nanoforge that is gone or has no crew lets its line go; the line keeps its progress.
            if (f == null || rate(f) <= 0f) j.forge = null;
            else busy.add(f.id);
        }
        for (Module f : forges()) {
            if (busy.contains(f.id) || rate(f) <= 0f) continue;
            ProdJob pick = null;
            for (ProdJob j : q) {
                if (j.forge == null && canBuild(f, j)) {
                    pick = j;
                    break;
                }
            }
            if (pick == null) {
                for (int i = 0; i < q.size(); i++) {
                    ProdJob j = q.get(i);
                    if (j.forge != null && j.count > 1 && canBuild(f, j)) {
                        ProdJob n = new ProdJob();
                        n.id = State.get().newId("prod");
                        n.kind = j.kind;
                        n.spec = j.spec;
                        n.count = 1;
                        j.count--;
                        q.add(i + 1, n);
                        pick = n;
                        break;
                    }
                }
            }
            if (pick != null) {
                pick.forge = f.id;
                busy.add(f.id);
            }
        }
        // 0.27.0 (FZ-111): what is being made stays first, the waiting ones keep their order.
        q.sort(java.util.Comparator.comparing(j -> j.forge == null));
    }

    private static boolean canBuild(Module f, ProdJob j) {
        Item it = item(j);
        return it != null && builds(f.type(), it.cls);
    }

    /** Lines whose credits ran short, warned about once (not in the save). */
    private static final Set<String> warned = new HashSet<>();

    /**
     * One day of production: every Nanoforge with a line pays for its unit when it starts one (it waits while the credits
     * are short), works it, and delivers each unit it finishes; a fast Nanoforge may finish several cheap units a day.
     */
    public static void daily() {
        List<ProdJob> q = queue();
        q.removeIf(j -> j.count <= 0);
        takeWaiting();
        Map<String, Integer> made = new LinkedHashMap<>();
        for (ProdJob j : new ArrayList<>(q)) {
            Module f = forgeById(j.forge);
            if (f == null) continue;
            Item it = item(j);
            if (it == null) {
                cancel(j);
                continue;
            }
            float r = rate(f);
            if (r <= 0f) continue;
            float w = work(it.value);
            if (j.paid <= 0f && !pay(j, it, f)) continue;
            j.done += r;
            int guard = 0;
            while (j.done >= w && j.count > 0 && guard++ < 1000) {
                deliver(it);
                made.merge(it.name, 1, Integer::sum);
                j.count--;
                j.done -= w;
                j.paid = 0f;
                if (j.count > 0 && !pay(j, it, f)) {
                    j.done = 0f;
                    break;
                }
            }
            if (j.count <= 0) q.remove(j);
        }
        takeWaiting();
        if (!made.isEmpty()) {
            List<String> parts = new ArrayList<>();
            for (Map.Entry<String, Integer> e : made.entrySet()) {
                parts.add(e.getValue() > 1 ? e.getValue() + " " + e.getKey() : e.getKey());
            }
            String what = String.join(", ", parts);
            Color hl = Misc.getHighlightColor();
            Global.getSoundPlayer().playUISound("ui_cargo_special_industrial_drop", 1f, 1f);
            // 0.27.0 (FZ-111): the last one says so.
            Global.getSector().getCampaignUI().addMessage("Your Nanoforges built " + what + "."
                    + (q.isEmpty() ? " The production queue is empty." : ""), Misc.getTextColor(),
                    what, what, hl, hl);
        }
    }

    private static boolean pay(ProdJob j, Item it, Module f) {
        float price = price(it.value, f.type());
        GamePlayer p = GamePlayer.INSTANCE;
        if (p.credits() < price) {
            if (warned.add(j.id)) {
                Color hl = Misc.getHighlightColor();
                String c = Misc.getDGSCredits(price);
                Global.getSector().getCampaignUI().addMessage("A Nanoforge needs " + c + " to start building "
                        + it.name + ".", Misc.getTextColor(), c, c, hl, hl);
            }
            return false;
        }
        warned.remove(j.id);
        p.addCredits(-price);
        j.paid = price;
        return true;
    }

    /** Whether the line's unit in hand waits for credits (it has a Nanoforge but is not paid and cannot be). */
    public static boolean waitingForCredits(ProdJob j) {
        if (j.forge == null || j.paid > 0f) return false;
        Module f = forgeById(j.forge);
        Item it = item(j);
        return f != null && it != null && GamePlayer.INSTANCE.credits() < price(it.value, f.type());
    }

    private static void deliver(Item it) {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet == null) return;
        if (ProdJob.SHIP.equals(it.kind)) {
            FleetMemberAPI m = Global.getFactory().createFleetMember(FleetMemberType.SHIP, it.id + "_Hull");
            m.setShipName(Global.getSector().getPlayerFaction().pickRandomShipName());
            fleet.getFleetData().addFleetMember(m);
            // 1.10.0 (FZ-140): d-mods or built-in hull mods from a rule.
            fromzero.Milestones.add("shipsBuilt", 1);
            if (m.isCapital()) fromzero.Milestones.mark("capitalBuilt");
            Finish.apply(m, fromzero.RuleHooks.shipDMods(), fromzero.RuleHooks.shipHullMods(), new java.util.Random());
            m.updateStats();
            m.getRepairTracker().setCR(m.getRepairTracker().getMaxCR());
        } else if (ProdJob.WEAPON.equals(it.kind)) {
            fleet.getCargo().addWeapons(it.id, 1);
        } else {
            fleet.getCargo().addFighters(it.id, 1);
        }
    }

    // ---- Timers ----

    /**
     * Days until each line is done, by line id (infinite while no Nanoforge of yours builds it): the units in hand first,
     * then every other unit in queue order at the Nanoforge that frees up first among those that build it.
     */
    public static Map<String, Float> schedule() {
        Map<String, Float> eta = new HashMap<>();
        Map<String, Float> freeAt = new HashMap<>();
        List<Module> forges = new ArrayList<>();
        Map<String, Float> rates = new HashMap<>();
        for (Module m : forges()) {
            float r = rate(m);
            if (r <= 0f) continue;
            forges.add(m);
            rates.put(m.id, r);
            freeAt.put(m.id, 0f);
        }
        List<ProdJob> q = queue();
        for (ProdJob j : q) {
            Item it = item(j);
            if (it == null || j.forge == null || !rates.containsKey(j.forge)) continue;
            float t = freeAt.get(j.forge) + Math.max(0f, work(it.value) - j.done) / rates.get(j.forge);
            freeAt.put(j.forge, t);
            eta.put(j.id, t);
        }
        for (ProdJob j : q) {
            Item it = item(j);
            if (it == null) {
                eta.put(j.id, Float.POSITIVE_INFINITY);
                continue;
            }
            int units = j.forge != null && rates.containsKey(j.forge) ? j.count - 1 : j.count;
            float end = eta.containsKey(j.id) ? eta.get(j.id) : 0f;
            for (int u = 0; u < units; u++) {
                Module best = null;
                float bestEnd = Float.POSITIVE_INFINITY;
                for (Module m : forges) {
                    if (!builds(m.type(), it.cls)) continue;
                    float e = freeAt.get(m.id) + work(it.value) / rates.get(m.id);
                    if (e < bestEnd) {
                        bestEnd = e;
                        best = m;
                    }
                }
                if (best == null) {
                    end = Float.POSITIVE_INFINITY;
                    break;
                }
                freeAt.put(best.id, bestEnd);
                end = Math.max(end, bestEnd);
            }
            eta.put(j.id, units > 0 || eta.containsKey(j.id) ? end : 0f);
        }
        return eta;
    }

    /** What the rest of the queue still costs: every unit not paid yet, at the price its Nanoforge (or the best) charges. */
    public static float costLeft() {
        float sum = 0f;
        for (ProdJob j : queue()) {
            Item it = item(j);
            if (it == null) continue;
            Module f = forgeById(j.forge);
            float unit = f != null ? price(it.value, f.type()) : bestPrice(it);
            sum += unit * (j.paid > 0f ? j.count - 1 : j.count);
        }
        return sum;
    }

    public static int unitsLeft() {
        int n = 0;
        for (ProdJob j : queue()) n += j.count;
        return n;
    }

    /** "S" for a Nanoforge (S) module, and so on. */
    public static String sizeLetter(Module m) {
        return m == null || m.type() == null ? "" : Modules.sizeName(m.type().size);
    }
}
