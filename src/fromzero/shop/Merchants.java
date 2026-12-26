package fromzero.shop;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.apache.log4j.Logger;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CommDirectoryAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.PersonImportance;
import com.fs.starfarer.api.campaign.econ.Industry;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.impl.campaign.ids.Industries;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.ids.Voices;

import fromzero.State;
import fromzero.flotilla.Modules;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Frames;
import fromzero.req.GamePlayer;
import fromzero.req.Requirement;
import fromzero.req.Requirements;

/**
 * Frame merchants (every market of size 4 or more with a spaceport, not your own), in the markets' comm directories.
 * Their listings are rolled again every 60 days.
 */
public final class Merchants {

    public static final String MERCHANT_FLAG = "$fz_frameMerchant";
    public static final String MERCHANT_POST = "fz_frame_merchant";
    private static final Logger LOG = Global.getLogger(Merchants.class);

    private Merchants() {
    }

    // ---- Where ----

    private static boolean usable(MarketAPI m) {
        if (m == null || !m.isInEconomy() || m.isHidden() || m.isPlanetConditionMarketOnly() || m.isPlayerOwned()) {
            return false;
        }
        boolean station = m.getPrimaryEntity() != null && m.getPrimaryEntity().hasTag(Tags.STATION);
        return m.hasSpaceport() || station;
    }

    public static boolean sellsFrames(MarketAPI m) {
        return usable(m) && m.getSize() >= Catalog.get().shopMinSize;
    }

    public static boolean hasHeavyIndustry(MarketAPI m) {
        for (Industry i : m.getIndustries()) {
            if (i.getSpec() != null && i.getSpec().hasTag(Industries.TAG_HEAVYINDUSTRY)) return true;
        }
        return false;
    }

    /** The highest tier a merchant on a market this size sells. */
    public static int maxTier(MarketAPI m) {
        Catalog c = Catalog.get();
        int best = 1;
        int bestSize = -1;
        for (Map.Entry<Integer, Integer> e : c.shopMaxTierBySize.entrySet()) {
            if (e.getKey() <= m.getSize() && e.getKey() > bestSize) {
                bestSize = e.getKey();
                best = e.getValue();
            }
        }
        // 0.19.0 (FZ-91, the author: "normal merchants should sell only up to tier 3 (high tier), and only specific merchants
        // on AI-Allowed markets like trytach markets should ever sell a tier 4. Anything above must be player made.")
        if (best >= 3 && c.shopAiMarketTier > best && aiCoresLegal(m)) best = c.shopAiMarketTier;
        return Math.max(1, Math.min(c.maxTier(), best));
    }

    /** 0.19.0: a market where AI cores are not illegal (Tri-Tachyon's and the like). */
    public static boolean aiCoresLegal(MarketAPI m) {
        try {
            return m != null && !m.isIllegal(com.fs.starfarer.api.impl.campaign.ids.Commodities.ALPHA_CORE);
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ---- Placing people ----

    /** On load and every day: merchants arrive and leave as markets change, listings are renewed. */
    public static void update(Random random) {
        Map<String, Shop> shops = State.get().shops();
        Iterator<Map.Entry<String, Shop>> it = shops.entrySet().iterator();
        while (it.hasNext()) {
            Shop s = it.next().getValue();
            MarketAPI m = Global.getSector().getEconomy().getMarket(s.marketId);
            if (m != null && sellsFrames(m) && s.person != null) continue;
            leave(s.person, m);
            it.remove();
        }
        for (MarketAPI m : Global.getSector().getEconomy().getMarketsCopy()) {
            if (!sellsFrames(m)) continue;
            Shop s = shops.get(m.getId());
            if (s == null) {
                PersonAPI p = arrive(m, random, MERCHANT_POST, MERCHANT_FLAG, PersonImportance.MEDIUM);
                if (p == null) continue;
                s = new Shop();
                s.marketId = m.getId();
                s.person = p;
                shops.put(m.getId(), s);
            }
            float age = s.rolledAt == 0L ? Float.MAX_VALUE
                    : Global.getSector().getClock().getElapsedDaysSince(s.rolledAt);
            if (age >= Catalog.get().shopRefreshDays) {
                roll(s, m, random);
                continue;
            }
            // 1.5.0 (FZ-128): a save from before merchants had one of every frame.
            if (!s.everyFrame) stock(s, maxTier(m), random);
            // 1.2.0 (FZ-125): a save from before modules were sold, or a new game before the first blueprints.
            if (s.modules == null) rollModules(s, m, random);
        }

    }

    /**
     * 0.21.0 (FZ-96): with frames and logistics turned off the merchants stay in the save but leave the comm directories
     * (their entries are hidden); turned on again, they are back.
     */
    public static void setHidden(boolean hidden) {
        for (Shop s : State.get().shops().values()) {
            MarketAPI m = Global.getSector().getEconomy().getMarket(s.marketId);
            hide(s.person, m, hidden);
        }
    }

    /** 0.21.0 (FZ-96): hides or shows a person's entry in their market's comm directory. */
    public static void hide(PersonAPI p, MarketAPI m, boolean hidden) {
        if (p == null || m == null) return;
        try {
            CommDirectoryAPI dir = m.getCommDirectory();
            com.fs.starfarer.api.campaign.CommDirectoryEntryAPI e = dir == null ? null : dir.getEntryForPerson(p);
            if (e != null && e.isHidden() != hidden) e.setHidden(hidden);
        } catch (RuntimeException e) {
            LOG.warn("From Zero: a comm directory entry could not change on " + m.getId(), e);
        }
    }

    private static PersonAPI arrive(MarketAPI m, Random random, String post, String flag, PersonImportance imp) {
        try {
            FactionAPI faction = m.getFaction();
            if (faction == null) return null;
            PersonAPI p = faction.createRandomPerson(random);
            if (p == null) return null;
            p.setRankId(post);
            p.setPostId(post);
            p.setVoice(Voices.BUSINESS);
            p.setImportance(imp);
            p.getMemoryWithoutUpdate().set(flag, true);
            p.setMarket(m);
            m.addPerson(p);
            CommDirectoryAPI dir = m.getCommDirectory();
            if (dir != null) dir.addPerson(p);
            return p;
        } catch (RuntimeException e) {
            LOG.warn("From Zero: nobody could be placed on " + m.getId(), e);
            return null;
        }
    }

    private static void leave(PersonAPI p, MarketAPI m) {
        if (p == null || m == null) return;
        try {
            CommDirectoryAPI dir = m.getCommDirectory();
            if (dir != null) dir.removePerson(p);
            m.removePerson(p);
        } catch (RuntimeException e) {
            LOG.warn("From Zero: a person could not be removed from " + m.getId(), e);
        }
    }

    // ---- Listings ----

    /** New frames and modules for sale. */
    public static void roll(Shop s, MarketAPI m, Random random) {
        s.listings().clear();
        stock(s, maxTier(m), random);
        s.rolledAt = Global.getSector().getClock().getTimestamp();
        rollModules(s, m, random);
    }

    /**
     * 1.5.0 (FZ-128, the author: "I want them to sell + frames ... I want frame merchants to have a bigger selection of
     * frames - It's possible to never find a crate, only rafts"): one of every frame up to the merchant's top tier, + frames
     * too, each with its own traits. A frame that is for sale already stays; a second one of the same model goes.
     */
    public static void stock(Shop s, int top, Random random) {
        Catalog c = Catalog.get();
        List<Shop.Listing> before = new ArrayList<>(s.listings());
        s.listings().clear();
        for (int tier = 1; tier <= top; tier++) {
            for (Catalog.Model model : c.modelsOfTier(tier)) {
                Shop.Listing l = null;
                for (Shop.Listing old : before) if (l == null && model.id.equals(old.model)) l = old;
                if (l == null) {
                    l = new Shop.Listing();
                    l.model = model.id;
                    l.traits = Frames.rollTraits(random);
                    l.price = price(model, l.traits);
                }
                s.listings().add(l);
            }
        }
        s.everyFrame = true;
    }

    // ---- 1.2.0 (FZ-125): modules ----

    /** New modules for sale. With no blueprint yet for anything sold here the list stays null, to be rolled another day. */
    private static void rollModules(Shop s, MarketAPI m, Random random) {
        s.modules = null;
        List<Modules.Type> types = sold(m.getSize(), State.get().blueprints());
        if (types.isEmpty()) return;
        s.modules = new ArrayList<>();
        for (Modules.Type t : pick(types, moduleCount(m.getSize()), random)) {
            Shop.ModuleListing l = new Shop.ModuleListing();
            l.type = t.id;
            l.price = price(t, id -> Global.getSettings().getCommoditySpec(id).getBasePrice());
            s.modules.add(l);
        }
    }

    /** How many modules a merchant on a market this size has: 4 on size 4, two more per size, at most 10. */
    public static int moduleCount(int marketSize) {
        Modules mods = Modules.get();
        return Math.min(mods.merchantMost,
                mods.merchantListings + mods.merchantPerSize * Math.max(0, marketSize - Catalog.get().shopMinSize));
    }

    /** What a merchant on a market this size can have: modules you have the blueprint for, up to the market's largest size. */
    public static List<Modules.Type> sold(int marketSize, java.util.Collection<String> blueprints) {
        Modules mods = Modules.get();
        int most = -1;
        int bestSize = -1;
        for (Map.Entry<Integer, String> e : mods.merchantMaxSize.entrySet()) {
            if (e.getKey() <= marketSize && e.getKey() > bestSize) {
                bestSize = e.getKey();
                most = Modules.sizeRank(e.getValue());
            }
        }
        List<Modules.Type> out = new ArrayList<>();
        for (Modules.Type t : mods.allTypes()) {
            if (t.rare || !blueprints.contains(t.id) || mods.merchantNever.contains(t.id)) continue;
            if (Modules.sizeRank(t.size) > most || price(t, id -> 0f) < 0f) continue;
            out.add(t);
        }
        return out;
    }

    /** Each size as often as the others, and no more than two of a kind while there are others; small ones first. */
    public static List<Modules.Type> pick(List<Modules.Type> types, int count, Random random) {
        List<Modules.Type> out = new ArrayList<>();
        for (int i = 0; i < count && !types.isEmpty(); i++) {
            List<Modules.Type> pool = new ArrayList<>(types);
            pool.removeIf(t -> java.util.Collections.frequency(out, t) >= 2);
            if (pool.isEmpty()) pool = new ArrayList<>(types);
            List<String> sizes = new ArrayList<>();
            for (Modules.Type t : pool) if (!sizes.contains(t.size)) sizes.add(t.size);
            String size = sizes.get(random.nextInt(sizes.size()));
            pool.removeIf(t -> !t.size.equals(size));
            out.add(pool.get(random.nextInt(pool.size())));
        }
        out.sort(java.util.Comparator.<Modules.Type>comparingInt(t -> Modules.sizeRank(t.size)).thenComparingInt(types::indexOf));
        return out;
    }

    /** What building it costs, all in credits by the goods' base prices, and 25% more; -1 when it takes more than credits and goods. */
    public static float price(Modules.Type t, java.util.function.Function<String, Float> basePrice) {
        float sum = 0f;
        for (Requirement r : t.cost.list()) {
            if (r instanceof Requirement.Credits) sum += ((Requirement.Credits) r).amount;
            else if (r instanceof Requirement.Commodity) {
                sum += ((Requirement.Commodity) r).amount * basePrice.apply(((Requirement.Commodity) r).id);
            } else return -1f;
        }
        return Frames.round(sum * Modules.get().merchantPriceMult);
    }

    /** 1.10.0 (FZ-140): a listing's price with the rules on it. */
    public static float now(float price) {
        return fromzero.RuleHooks.cost() == 1f ? price : Frames.round(price * fromzero.RuleHooks.cost());
    }

    public static Requirements cost(Shop.ModuleListing l) {
        return Requirements.of(new Requirement.Credits(now(l.price)));
    }

    /** Pays for the module and puts it in Your modules. Null when it cannot be paid. */
    public static fromzero.flotilla.Module buy(Shop s, Shop.ModuleListing l) {
        if (l.type() == null || !s.modules().contains(l) || !cost(l).pay(GamePlayer.INSTANCE)) return null;
        s.modules().remove(l);
        fromzero.Milestones.add("bought", 1);
        return fromzero.flotilla.Workshop.give(l.type);
    }

    public static float price(Catalog.Model model, List<String> traits) {
        Catalog c = Catalog.get();
        float mult = 1f;
        for (String id : traits) {
            Catalog.Trait t = c.trait(id);
            if (t != null) mult += t.good ? c.traitPriceStep : -c.traitPriceStep;
        }
        return Frames.round(model.price * mult);
    }

    public static Shop shopAt(MarketAPI m) {
        return m == null ? null : State.get().shops().get(m.getId());
    }

    /** What buying this listing takes: its price and the tier's requirements. */
    public static Requirements cost(Shop.Listing l) {
        Catalog.Model model = Catalog.get().model(l.model);
        Requirements extra = model == null ? Requirements.NONE : Catalog.get().tier(model.tier).buy;
        return Requirements.of(new Requirement.Credits(now(l.price))).plus(fromzero.RuleHooks.cost(extra));
    }

    /** Pays for the listing and adds the frame to the flotilla. Null when it cannot be paid. */
    /**
     * 0.23.0 (the author: "So a player can just outright purchase a tier IV frame at game start? Preposterous. We need to
     * lock them behind research as well"): why the fleet cannot run this model yet, or null once its "Tier N frames"
     * node is done (the same blueprint that lets your yards build it).
     */
    public static String locked(Catalog.Model model) {
        if (model == null || fromzero.yard.Yards.known(model)) return null;
        fromzero.research.ResearchDefs.Node n = fromzero.research.Research.frameNode(model.id);
        return n == null ? "Unable to operate yet." : "Unable to operate yet: research " + n.name + " first.";
    }

    public static Frame buy(Shop s, Shop.Listing l, MarketAPI m) {
        Catalog.Model model = Catalog.get().model(l.model);
        if (model == null || !s.listings().contains(l)) return null;
        if (locked(model) != null) return null;
        if (Frames.cannotAdd() != null) return null;
        if (!cost(l).pay(GamePlayer.INSTANCE)) return null;
        s.listings().remove(l);
        fromzero.Milestones.add("bought", 1);
        return Frames.add(model, l.traits(), now(l.price), "Bought at " + m.getName());
    }
}
