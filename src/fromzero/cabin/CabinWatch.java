package fromzero.cabin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.apache.log4j.Logger;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCampaignEventListener;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CargoStackAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.PlayerMarketTransaction;
import com.fs.starfarer.api.campaign.RepLevel;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.SubmarketAPI;
import com.fs.starfarer.api.campaign.listeners.ColonyInteractionListener;
import com.fs.starfarer.api.campaign.listeners.ShowLootListener;
import com.fs.starfarer.api.characters.OfficerDataAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.ids.Submarkets;
import com.fs.starfarer.api.impl.campaign.intel.contacts.ContactIntel;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.WeightedRandomPicker;

import fromzero.Clock;
import fromzero.Leader;
import fromzero.State;
import fromzero.cabin.CabinDefs.Def;
import fromzero.cabin.CabinDefs.Effect;
import fromzero.cabin.CabinDefs.Scope;
import oddiszcommons.furniture.Furniture;

/**
 * 0.9.0 (FZ-47): the cabin over time, added on every load and never saved. Twice a second it sets the fleet effects
 * for what the fleet is doing; it pays the month's yields and experience, the relationship from docking and the combat
 * readiness after a won battle; and it puts From Zero's own furniture in markets and loot.
 */
public final class CabinWatch implements EveryFrameScript, ColonyInteractionListener, ShowLootListener {

    private static final Logger LOG = Global.getLogger(CabinWatch.class);
    private static final float EVERY = 0.5f;

    private final Random random = new Random();
    private float since = EVERY;
    private String lastShips = null;

    public static void install() {
        CabinWatch w = new CabinWatch();
        Global.getSector().addTransientScript(w);
        Global.getSector().getListenerManager().addListener(w, true);
        Global.getSector().addTransientListener(new Battles());
        Cabin.tidy();
    }

    /** Registered once at startup: the shared furniture tooltips say what each piece does in the cabin. */
    public static final oddiszcommons.furniture.Furniture.Place PLACE = CabinWatch::describe;

    static boolean describe(String id, TooltipMakerAPI tooltip, float pad) {
        List<String> lines = Cabin.lines(id);
        if (lines.isEmpty()) return false;
        tooltip.addPara("In the captain's cabin:", Misc.getHighlightColor(), pad);
        for (String l : lines) tooltip.addPara("   " + l, Misc.getPositiveHighlightColor(), 2f);
        return true;
    }

    // ---- Twice a second ----

    @Override
    public void advance(float amount) {
        since += amount;
        if (since < EVERY) return;
        since = 0f;
        try {
            CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
            if (fleet == null) return;
            CabinEffects.Situation s = CabinEffects.now(fleet);
            CabinEffects.applyFleet(fleet, s);
            String ships = CabinEffects.shipSignature(s);
            if (lastShips != null && !ships.equals(lastShips)) fromzero.flotilla.Workshop.refreshFleet();
            lastShips = ships;
        } catch (RuntimeException e) {
            LOG.error("From Zero: the cabin's fleet effects failed", e);
        }
    }

    @Override
    public boolean isDone() {
        return false;
    }

    @Override
    public boolean runWhilePaused() {
        return false;
    }

    // ---- The month's end ----

    public static final Clock.Monthly MONTHLY = CabinWatch::month;

    static void month() {
        if (!Cabin.working()) return;
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        List<String> said = new ArrayList<>();
        for (String id : Cabin.placed()) {
            Def d = CabinDefs.get().def(id);
            if (d == null) continue;
            for (Effect e : d.effects) {
                if (e.scope() != Scope.MONTH) continue;
                int n = Math.round(e.amount);
                if ("yield".equals(e.kind)) {
                    fleet.getCargo().addCommodity(e.arg, n);
                } else if ("officer_xp".equals(e.kind)) {
                    for (OfficerDataAPI o : fleet.getFleetData().getOfficersCopy()) {
                        if (o.getPerson() != null && !o.getPerson().isAICore()) o.addXP(n);
                    }
                } else if ("player_xp".equals(e.kind)) {
                    Global.getSector().getPlayerStats().addXP(n);
                }
                said.add(CabinDefs.line(e, "", NAMES_FOR_MONTH));
            }
        }
        if (!said.isEmpty()) {
            Global.getSector().getCampaignUI().addMessage("Captain's cabin: " + String.join(", ", trim(said)) + ".",
                    Misc.getPositiveHighlightColor());
        }
    }

    private static final CabinDefs.Names NAMES_FOR_MONTH = id -> {
        try {
            return Global.getSettings().getCommoditySpec(id).getName();
        } catch (RuntimeException e) {
            return id;
        }
    };

    /** "+20 Food each month" reads "+20 Food" in the month's message. */
    private static List<String> trim(List<String> lines) {
        List<String> out = new ArrayList<>();
        for (String l : lines) out.add(l.replace(" each month", ""));
        return out;
    }

    // ---- Docking ----

    @Override
    public void reportPlayerOpenedMarket(MarketAPI market) {
        try {
            docked(market);
        } catch (RuntimeException e) {
            LOG.error("From Zero: the cabin's docking effects failed", e);
        }
    }

    @Override
    public void reportPlayerClosedMarket(MarketAPI market) {
        if (market == null || market.isPlanetConditionMarketOnly()) return;
        State.get().setLastUndock(Global.getSector().getClock().getTimestamp());
    }

    @Override
    public void reportPlayerOpenedMarketAndCargoUpdated(MarketAPI market) {
        try {
            stock(market);
        } catch (RuntimeException e) {
            LOG.error("From Zero: stocking furniture failed", e);
        }
    }

    @Override
    public void reportPlayerMarketTransaction(PlayerMarketTransaction transaction) {
    }

    private void docked(MarketAPI market) {
        if (market == null || market.isPlanetConditionMarketOnly() || !Cabin.working()) return;
        Map<String, Long> gains = State.get().dockGains();
        CabinDefs defs = CabinDefs.get();
        float contacts = 0f, faction = 0f;
        for (String id : Cabin.placed()) {
            Def d = defs.def(id);
            if (d == null) continue;
            for (Effect e : d.effects) {
                if ("contacts".equals(e.kind)) contacts += e.amount;
                if ("faction".equals(e.kind)) faction += e.amount;
            }
        }
        List<String> said = new ArrayList<>();
        if (contacts > 0f) {
            for (IntelInfoPlugin intel : Global.getSector().getIntelManager().getIntel(ContactIntel.class)) {
                ContactIntel c = (ContactIntel) intel;
                PersonAPI p = c.getPerson();
                if (p == null || p.getMarket() != market || !ContactIntel.playerHasContact(p, false)) continue;
                String key = "c:" + p.getId();
                if (!due(gains, key, defs.contactDays)) continue;
                if (p.getRelToPlayer().adjustRelationship(contacts / 100f, RepLevel.COOPERATIVE)) {
                    gains.put(key, Global.getSector().getClock().getTimestamp());
                    said.add(p.getNameString());
                }
            }
        }
        FactionAPI f = market.getFaction();
        if (faction > 0f && f != null && !f.isPlayerFaction() && !f.isHostileTo(Factions.PLAYER)) {
            String key = "f:" + f.getId();
            if (due(gains, key, defs.factionDays) && f.adjustRelationship(Factions.PLAYER, faction / 100f, RepLevel.WELCOMING)) {
                gains.put(key, Global.getSector().getClock().getTimestamp());
                said.add(f.getDisplayNameWithArticle());
            }
        }
        if (!said.isEmpty()) {
            Global.getSector().getCampaignUI().addMessage("Captain's cabin: better relations with "
                    + Misc.getAndJoined(said.toArray(new String[0])) + ".", Misc.getPositiveHighlightColor());
        }
    }

    private static boolean due(Map<String, Long> gains, String key, int days) {
        Long at = gains.get(key);
        return at == null || at == 0L || Global.getSector().getClock().getElapsedDaysSince(at) >= days;
    }

    // ---- After a battle ----

    private static final class Battles extends BaseCampaignEventListener {
        Battles() {
            super(false);
        }

        @Override
        public void reportBattleFinished(CampaignFleetAPI primaryWinner, BattleAPI battle) {
            try {
                if (battle == null || !battle.isPlayerInvolved() || primaryWinner == null
                        || !battle.isOnPlayerSide(primaryWinner) || !Cabin.working()) {
                    return;
                }
                float back = 0f;
                for (String id : Cabin.placed()) {
                    Def d = CabinDefs.get().def(id);
                    if (d == null) continue;
                    for (Effect e : d.effects) if ("cr_back".equals(e.kind)) back += e.amount;
                }
                FleetMemberAPI leader = Leader.inFleet();
                if (back <= 0f || leader == null) return;
                float max = leader.getRepairTracker().getMaxCR();
                float cr = leader.getRepairTracker().getCR();
                if (cr < max) leader.getRepairTracker().setCR(Math.min(max, cr + back / 100f));
            } catch (RuntimeException e) {
                LOG.error("From Zero: the cabin's after-battle effect failed", e);
            }
        }
    }

    // ---- Where From Zero's furniture comes from ----

    /** A market's open market restocks its From Zero furniture every marketDays: maybe one piece, by market size. */
    private void stock(MarketAPI market) {
        CabinDefs d = CabinDefs.get();
        if (market == null || market.isHidden() || market.isPlanetConditionMarketOnly()
                || market.getSize() < d.marketMinSize) {
            return;
        }
        SubmarketAPI open = market.getSubmarket(Submarkets.SUBMARKET_OPEN);
        if (open == null) return;
        Map<String, Long> stocked = State.get().furnitureStocked();
        Long last = stocked.get(market.getId());
        if (last != null && last != 0L && Global.getSector().getClock().getElapsedDaysSince(last) < d.marketDays) return;
        stocked.put(market.getId(), Global.getSector().getClock().getTimestamp());
        CargoAPI cargo = open.getCargo();
        for (CargoStackAPI s : cargo.getStacksCopy()) {
            if (s.isSpecialStack() && dropping(s.getSpecialDataIfSpecial().getId())) cargo.removeStack(s);
        }
        float chance = d.marketChance + d.marketChancePerSize * (market.getSize() - 4);
        if (random.nextFloat() >= chance) return;
        String id = pick("market", random);
        if (id != null) cargo.addSpecial(new SpecialItemData(id, null), 1f);
    }

    @Override
    public void reportAboutToShowLootToPlayer(CargoAPI loot, InteractionDialogAPI dialog) {
        try {
            if (loot == null || special(dialog)) return;
            SectorEntityToken target = dialog == null ? null : dialog.getInteractionTarget();
            boolean battle = target instanceof CampaignFleetAPI;
            CabinDefs d = CabinDefs.get();
            if (random.nextFloat() >= (battle ? d.battleChance : d.salvageChance)) return;
            String id = pick(battle ? "battle" : "salvage", random);
            if (id != null) loot.addSpecial(new SpecialItemData(id, null), 1f);
        } catch (RuntimeException e) {
            LOG.error("From Zero: furniture loot failed", e);
        }
    }

    /** One of From Zero's own pieces, weighted by rarity for the source; null when there is none. */
    static String pick(String source, Random random) {
        CabinDefs d = CabinDefs.get();
        Map<String, Float> w = d.weights.get(source);
        if (w == null) return null;
        WeightedRandomPicker<String> picker = new WeightedRandomPicker<>(random);
        for (Def def : d.defs.values()) {
            Float weight = w.get(def.rarity);
            if (def.drops() && weight != null && weight > 0f && Furniture.isPiece(def.id)) picker.add(def.id, weight);
        }
        return picker.isEmpty() ? null : picker.pick();
    }

    private static boolean dropping(String id) {
        Def d = CabinDefs.get().def(id);
        return d != null && d.drops();
    }

    /** Factions of special encounters (Omega, the Threat, the Dwellers): no furniture from them. */
    private static final Set<String> SPECIAL = new HashSet<>(Arrays.asList(Factions.OMEGA, Factions.THREAT,
            Factions.DWELLER));

    /** Loot from a special encounter: an Omega, Threat or Dweller fleet or object, or a story fleet. */
    private static boolean special(InteractionDialogAPI dialog) {
        SectorEntityToken target = dialog != null ? dialog.getInteractionTarget() : null;
        if (target == null) return false;
        if (special(target)) return true;
        if (target instanceof CampaignFleetAPI) {
            BattleAPI battle = ((CampaignFleetAPI) target).getBattle();
            if (battle != null) {
                for (CampaignFleetAPI f : battle.getBothSides()) {
                    if (f != null && !f.isPlayerFleet() && special(f)) return true;
                }
            }
        }
        return false;
    }

    private static boolean special(SectorEntityToken e) {
        if (e.getFaction() != null && SPECIAL.contains(e.getFaction().getId())) return true;
        return e instanceof CampaignFleetAPI && e.getMemoryWithoutUpdate().getBoolean(MemFlags.MEMORY_KEY_NO_SHIP_RECOVERY);
    }
}
