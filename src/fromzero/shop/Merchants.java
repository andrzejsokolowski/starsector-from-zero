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
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Frames;
import fromzero.req.GamePlayer;
import fromzero.req.Requirement;
import fromzero.req.Requirements;

/**
 * Frame merchants (every market of size 4 or more with a spaceport, not your own) and frame-wright foremen (markets
 * with Heavy Industry, not your own), in the markets' comm directories. Merchants' listings are rolled again every
 * 60 days.
 */
public final class Merchants {

    public static final String MERCHANT_FLAG = "$fz_frameMerchant";
    public static final String MERCHANT_POST = "fz_frame_merchant";
    public static final String FOREMAN_FLAG = "$fz_foreman";
    public static final String FOREMAN_POST = "fz_foreman";
    private static final int MAX_LISTINGS = 6;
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

    public static boolean hasForeman(MarketAPI m) {
        return usable(m) && hasHeavyIndustry(m);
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
        return Math.max(1, Math.min(c.maxTier(), best));
    }

    // ---- Placing people ----

    /** On load and every day: merchants and foremen arrive and leave as markets change, listings are renewed. */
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
            if (age >= Catalog.get().shopRefreshDays) roll(s, m, random);
        }

        Map<String, PersonAPI> foremen = State.get().foremen();
        Iterator<Map.Entry<String, PersonAPI>> f = foremen.entrySet().iterator();
        while (f.hasNext()) {
            Map.Entry<String, PersonAPI> e = f.next();
            MarketAPI m = Global.getSector().getEconomy().getMarket(e.getKey());
            if (m != null && hasForeman(m) && e.getValue() != null) continue;
            leave(e.getValue(), m);
            f.remove();
        }
        for (MarketAPI m : Global.getSector().getEconomy().getMarketsCopy()) {
            if (foremen.containsKey(m.getId()) || !hasForeman(m)) continue;
            PersonAPI p = arrive(m, random, FOREMAN_POST, FOREMAN_FLAG, PersonImportance.LOW);
            if (p != null) foremen.put(m.getId(), p);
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

    /** New frames for sale: 3 on a size 4 market, one more per size, at most 6, lower tiers more often. */
    public static void roll(Shop s, MarketAPI m, Random random) {
        Catalog c = Catalog.get();
        s.listings().clear();
        int count = Math.min(MAX_LISTINGS, c.shopBaseListings + Math.max(0, m.getSize() - c.shopMinSize));
        int top = maxTier(m);
        for (int i = 0; i < count; i++) {
            int tier = pickTier(top, random);
            List<Catalog.Model> models = c.modelsOfTier(tier);
            if (models.isEmpty()) continue;
            Catalog.Model model = models.get(random.nextInt(models.size()));
            Shop.Listing l = new Shop.Listing();
            l.model = model.id;
            l.traits = Frames.rollTraits(random);
            l.price = price(model, l.traits);
            s.listings().add(l);
        }
        s.rolledAt = Global.getSector().getClock().getTimestamp();
    }

    /** Tier 1 is picked {@code top} times as often as the top tier. */
    private static int pickTier(int top, Random random) {
        int total = 0;
        for (int t = 1; t <= top; t++) total += top - t + 1;
        int r = random.nextInt(total);
        for (int t = 1; t <= top; t++) {
            r -= top - t + 1;
            if (r < 0) return t;
        }
        return 1;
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
        return Requirements.of(new Requirement.Credits(l.price)).plus(extra);
    }

    /** Pays for the listing and adds the frame to the flotilla. Null when it cannot be paid. */
    public static Frame buy(Shop s, Shop.Listing l, MarketAPI m) {
        Catalog.Model model = Catalog.get().model(l.model);
        if (model == null || !s.listings().contains(l)) return null;
        if (!cost(l).pay(GamePlayer.INSTANCE)) return null;
        s.listings().remove(l);
        return Frames.add(model, l.traits(), l.price, "Bought at " + m.getName());
    }

    // ---- Frame-wright crews ----

    /** What the next crew costs, or -1 when you have every crew there is. */
    public static float nextCrewPrice() {
        List<Float> prices = new ArrayList<>(Catalog.get().crewPrices);
        int have = State.get().getCrews();
        return have >= prices.size() ? -1f : prices.get(have);
    }

    public static int maxCrews() {
        return Catalog.get().crewPrices.size();
    }

    public static boolean hire() {
        float price = nextCrewPrice();
        if (price < 0) return false;
        if (!Requirements.of(new Requirement.Credits(price)).pay(GamePlayer.INSTANCE)) return false;
        State.get().setCrews(State.get().getCrews() + 1);
        return true;
    }
}
