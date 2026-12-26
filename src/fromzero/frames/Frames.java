package fromzero.frames;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.fs.starfarer.api.Global;

import fromzero.State;

/** The player's frames: adding, naming, selling and destroying, and rolling traits for frames on sale. */
public final class Frames {

    public static final int MAX_NAME = 28;

    private Frames() {
    }

    public static List<Frame> owned() {
        return State.get().frames();
    }

    public static Frame find(String id) {
        if (id == null) return null;
        for (Frame f : owned()) if (id.equals(f.id)) return f;
        return null;
    }

    /**
     * 0.22.0 (the author: "I would like to have a limit on frames you can have. Starting out with 4, upgradable to 8 with
     * research"): frames.json frameLimit plus research bonus {@code frames}.
     */
    public static int limit() {
        return fromzero.RuleHooks.frameLimit(Catalog.get().frameLimit + Math.round(fromzero.research.Research.bonus("frames")));
    }

    /**
     * Frames owned plus frames on order at your colonies: what the limit counts. 0.27.0 (FZ-111): an order that replaces
     * a frame of yours takes that one's place.
     */
    public static int counted() {
        int n = inLimit();
        for (fromzero.yard.Job j : State.get().jobs()) if (j.replaced() == null || !takesPlace(j.replaced())) n++;
        return n;
    }

    /** 0.28.0 (FZ-106): frames owned that take a place in the limit: all but the Stowaway. */
    public static int inLimit() {
        int n = 0;
        for (Frame f : owned()) if (takesPlace(f)) n++;
        return n;
    }

    public static boolean takesPlace(Frame f) {
        return !Uniques.is(f, Uniques.NO_LIMIT);
    }

    /** Why one more frame cannot be bought or ordered now, or null when it can. */
    public static String cannotAdd() {
        int limit = limit();
        if (counted() < limit) return null;
        return "You already have " + counted() + " of " + limit + " frames" + (State.get().jobs().isEmpty() ? "." : ", including the ones you ordered.");
    }

    /** A new frame in the fleet, named from the player faction's ship names. */
    public static Frame add(Catalog.Model model, List<String> traits, float paid, String origin) {
        Frame f = new Frame();
        f.id = State.get().newId("frame");
        f.model = model.id;
        f.traits = new ArrayList<>(traits == null ? new ArrayList<String>() : traits);
        f.paid = paid;
        f.origin = origin;
        f.name = model.unique != null ? model.name : clean(madeName(model.name));
        owned().add(f);
        // 0.22.0 (the author: "I added every single frame ... my maintenance did not update ... neither did the fuel
        // marker"): a bought frame or a finished order did not sync the fleet, so its supplies and fuel use showed late.
        if (Global.getSector() != null && Global.getSector().getPlayerFleet() != null) fromzero.flotilla.Workshop.refreshFleet();
        return f;
    }

    /**
     * A ship name from the player faction's list that fits {@link #MAX_NAME} whole (FZ-66: a long one was cut mid-word):
     * up to 30 tries, then the shortest one seen, cut at a word.
     */
    static String madeName(String fallback) {
        String shortest = null;
        try {
            for (int i = 0; i < 30; i++) {
                String n = Global.getSector().getPlayerFaction().pickRandomShipName();
                if (n == null || n.trim().isEmpty()) continue;
                n = withoutPrefix(n.trim());
                if (n.isEmpty()) continue;
                if (n.length() <= MAX_NAME) return n;
                if (shortest == null || n.length() < shortest.length()) shortest = n;
            }
        } catch (RuntimeException ignored) {
            // A faction without ship names: fall back to the model name below.
        }
        if (shortest == null) return fallback;
        return wordCut(shortest);
    }

    /**
     * 0.15.0 (FZ-71, the author: "remove "ISS" tag before every frame name, just keep the autogen name"): the name
     * without the faction's ship prefix (ISS and the like), or any short all-capitals first word.
     */
    public static String withoutPrefix(String n) {
        String prefix = null;
        try {
            prefix = Global.getSector().getPlayerFaction().getShipNamePrefix();
        } catch (RuntimeException ignored) {
            // No sector (the runtime check): only the capitals rule below.
        }
        if (prefix != null && !prefix.isEmpty() && n.startsWith(prefix + " ")) return n.substring(prefix.length() + 1).trim();
        int sp = n.indexOf(' ');
        if (sp >= 2 && sp <= 4 && n.substring(0, sp).equals(n.substring(0, sp).toUpperCase(java.util.Locale.ROOT))
                && n.substring(0, sp).chars().allMatch(Character::isLetter)) {
            return n.substring(sp + 1).trim();
        }
        return n;
    }

    /** At most {@link #MAX_NAME} characters, ending at a whole word. */
    public static String wordCut(String name) {
        if (name.length() <= MAX_NAME) return name;
        int cut = name.lastIndexOf(' ', MAX_NAME);
        return (cut > 0 ? name.substring(0, cut) : name.substring(0, MAX_NAME)).trim();
    }

    /** Printable characters only, at most {@link #MAX_NAME}: other characters can make a save unloadable. */
    public static String clean(String name) {
        if (name == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : name.toCharArray()) {
            if (c >= 32 && c != 127 && !Character.isISOControl(c) && Character.isDefined(c)) sb.append(c);
            if (sb.length() >= MAX_NAME) break;
        }
        return sb.toString().trim();
    }

    public static void rename(Frame f, String name) {
        String n = clean(name);
        if (!n.isEmpty()) f.name = n;
    }

    /** 0.27.0 (FZ-110): what ordering this model costs, credits and goods (goods at the base game's prices). */
    public static float orderWorth(Catalog.Model m) {
        Catalog c = Catalog.get();
        Catalog.Tier t = c.tier(m.tier);
        return (t.credits ? m.price * c.orderPriceMult : 0f) + t.orderWorth * m.orderMult;
    }

    /**
     * 0.27.0 (FZ-110, the author: "frames should all sell at a loss, a very big one"): a share of what ordering it costs. Half
     * the list price before, and from tier V the goods for an order cost less than that.
     */
    public static float sellValue(Frame f) {
        Catalog.Model m = f.model();
        // 0.26.0 (FZ-105): a damaged frame is worth a share of that.
        return m == null ? 0f : round(orderWorth(m) * Catalog.get().sellFraction * fromzero.RuleHooks.worth() * (f.damaged() ? Catalog.get().derelictSell : 1f));
    }

    /** Takes the frame out of the fleet and pays {@code value} credits. Its modules go to Your modules (0.4.0). */
    public static void remove(Frame f, float value) {
        if (!owned().contains(f)) return;
        fromzero.flotilla.Workshop.emptyFrame(f);
        owned().remove(f);
        if (value > 0) Global.getSector().getPlayerFleet().getCargo().getCredits().add(value);
        fromzero.flotilla.Workshop.refreshFleet();
    }

    /** {@code count} good traits that change different properties (0.5.0: frames built with Skunkworks). */
    public static List<String> rollGoodTraits(Random random, int count) {
        List<Catalog.Trait> pool = new ArrayList<>();
        for (Catalog.Trait t : Catalog.get().traits.values()) if (t.good) pool.add(t);
        List<String> out = new ArrayList<>();
        java.util.Set<String> used = new java.util.HashSet<>();
        while (out.size() < count && !pool.isEmpty()) {
            Catalog.Trait t = pool.remove(random.nextInt(pool.size()));
            boolean clash = false;
            for (String p : t.touches()) if (used.contains(p)) clash = true;
            if (clash) continue;
            used.addAll(t.touches());
            out.add(t.id);
        }
        return out;
    }

    /** 0, 1 or 2 traits, never two that change the same thing (a property, a module family, housing). */
    public static List<String> rollTraits(Random random) {
        Catalog c = Catalog.get();
        float r = random.nextFloat();
        int count = r < c.rollNone ? 0 : (r < c.rollNone + c.rollOne ? 1 : 2);
        List<String> out = new ArrayList<>();
        List<Catalog.Trait> pool = new ArrayList<>(c.traits.values());
        for (int i = 0; i < count && !pool.isEmpty(); i++) {
            Catalog.Trait t = pool.remove(random.nextInt(pool.size()));
            boolean clash = false;
            for (String id : out) {
                Catalog.Trait o = c.trait(id);
                for (String p : t.touches()) if (o.touches().contains(p)) clash = true;
            }
            if (clash) {
                i--;
                continue;
            }
            out.add(t.id);
        }
        return out;
    }

    public static float round(float credits) {
        return Math.round(credits / 100f) * 100f;
    }
}
