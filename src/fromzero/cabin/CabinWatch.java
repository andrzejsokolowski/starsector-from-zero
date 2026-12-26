package fromzero.cabin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CargoStackAPI;
import com.fs.starfarer.api.campaign.EngagementResultForFleetAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.PlayerMarketTransaction;
import com.fs.starfarer.api.campaign.RepLevel;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.campaign.econ.Industry;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.SubmarketAPI;
import com.fs.starfarer.api.campaign.listeners.ColonyInteractionListener;
import com.fs.starfarer.api.campaign.listeners.CurrentLocationChangedListener;
import com.fs.starfarer.api.campaign.listeners.ColonyPlayerHostileActListener;
import com.fs.starfarer.api.campaign.listeners.ShipRecoveryListener;
import com.fs.starfarer.api.campaign.listeners.ShowLootListener;
import com.fs.starfarer.api.characters.OfficerDataAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.PlayerFleetPersonnelTracker;
import com.fs.starfarer.api.impl.campaign.DModManager;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Conditions;
import com.fs.starfarer.api.impl.campaign.ids.Entities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.Industries;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.ids.Submarkets;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.contacts.ContactIntel;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.MarketCMD.TempData;
import com.fs.starfarer.api.loading.HullModSpecAPI;
import com.fs.starfarer.api.plugins.OfficerLevelupPlugin;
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
 * for what the fleet is doing. It pays the month's goods and experience, the relationship from docking, tariffs back,
 * crew and combat readiness after battles, marines after raids and the bonuses on recovered ships (0.9.1, Captain's
 * Quarters' effects), and puts From Zero's own furniture in markets and loot.
 */
public final class CabinWatch implements EveryFrameScript, ColonyInteractionListener, ShowLootListener,
        ColonyPlayerHostileActListener, ShipRecoveryListener, CurrentLocationChangedListener {

    private static final Logger LOG = Global.getLogger(CabinWatch.class);
    private static final float EVERY = 0.5f;
    private static final String MSG = "Captain's cabin: ";

    private final Random random = new Random();
    private float since = EVERY;
    private String lastShips = null;

    /** Crew, marines and the leader ship's combat readiness before a battle: the campaign pauses in its dialog. */
    private static int crewBefore = -1;
    private static float leaderCrBefore = -1f;
    private static boolean shipLost;

    public static void install() {
        CabinWatch w = new CabinWatch();
        Global.getSector().addTransientScript(w);
        Global.getSector().getListenerManager().addListener(w, true);
        Global.getSector().addTransientListener(new Battles());
        crewBefore = -1;
        leaderCrBefore = -1f;
        // 0.21.0 (FZ-96): the cabin is left as it is while the leader ship is turned off.
        if (fromzero.Settings.shipHalf()) Cabin.tidy();
    }

    /** Registered once at startup: the shared furniture tooltips say what each piece does in the cabin. */
    public static final oddiszcommons.furniture.Furniture.Place PLACE = CabinWatch::describe;

    static boolean describe(String id, TooltipMakerAPI tooltip, float pad) {
        // 0.21.0 (FZ-96): no cabin while the leader ship is turned off.
        if (!fromzero.Settings.shipHalf()) return false;
        List<String> lines = Cabin.lines(id);
        if (lines.isEmpty()) return false;
        tooltip.addPara("In the captain's cabin:", Misc.getHighlightColor(), pad);
        if (fromzero.RuleHooks.furniture() <= 0f) {
            tooltip.addPara("   Nothing, because of your rules", Misc.getNegativeHighlightColor(), 2f);
            return true;
        }
        for (String l : lines) tooltip.addPara("   " + l, Misc.getPositiveHighlightColor(), 2f);
        return true;
    }

    private static void say(String text) {
        try {
            Global.getSector().getCampaignUI().addMessage(MSG + text, Misc.getPositiveHighlightColor());
        } catch (RuntimeException ignored) {
            // No campaign UI: nothing to show.
        }
    }

    /** The placed pieces' effects of a kind, with their pieces, while the cabin works. */
    private static List<Object[]> active(String kind) {
        List<Object[]> out = new ArrayList<>();
        if (!Cabin.working()) return out;
        for (String id : Cabin.placed()) {
            Def d = CabinDefs.get().def(id);
            if (d == null) continue;
            for (Effect e : d.effects) if (kind.equals(e.kind)) out.add(new Object[] {d, e});
        }
        return out;
    }

    // ---- Every frame (the pre-battle numbers), twice a second (fleet effects) ----

    @Override
    public void advance(float amount) {
        try {
            CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
            if (fleet == null) return;
            crewBefore = fleet.getCargo().getCrew();
            FleetMemberAPI leader = Leader.inFleet();
            leaderCrBefore = leader == null ? -1f : leader.getRepairTracker().getCR();
            shipLost = false;
            since += amount;
            if (since < EVERY) return;
            since = 0f;
            // 1.10.0 (FZ-140): the rules of Rule Book - Renewed.
            fromzero.RuleWatch.watch();
            CabinEffects.Situation s = CabinEffects.now(fleet);
            CabinEffects.applyFleet(fleet, s);
            String ships = CabinEffects.shipSignature(s);
            if (lastShips != null && !ships.equals(lastShips)) fromzero.flotilla.Workshop.refreshFleet();
            lastShips = ships;
            // 0.13.0 (FZ-46): the leader ship's hidden Shielded Cargo Holds follow the frames' fittings.
            fromzero.flotilla.Upgrades.watchShield();
            // 0.18.1 (FZ-35): a Dock Hangar lets the fleet fit dock-only hull mods anywhere.
            fromzero.flotilla.Upgrades.watchDock();
            // 0.24.0 (FZ-100): Silent hulls, Silent drive and Phase holds follow Go Dark and hyperspace at once.
            // 0.26.0 (FZ-108): Colonial Research Lab Modules work in Vaults of Knowledge's research.
            fromzero.flotilla.ColonialLabs.watch();
            if (fromzero.Settings.logisticsHalf()) fromzero.research.Perks.watch();
            // 0.27.3 (FZ-104): a unique module left behind in a loot screen can turn up again.
            fromzero.flotilla.RareFinds.watch();
            // 0.28.0 (FZ-106): Go home is on the ability bar while the fleet has the Boomerang.
            fromzero.frames.Uniques.watch();
        } catch (RuntimeException e) {
            LOG.error("From Zero: the cabin's fleet effects failed", e);
        }
    }

    /** 0.28.0 (FZ-106): a system the Threat is in may hold the Carousel. */
    @Override
    public void reportCurrentLocationChanged(LocationAPI prev, LocationAPI curr) {
        try {
            if (fromzero.Settings.logisticsHalf()) fromzero.frames.Uniques.arrived(curr, random);
        } catch (RuntimeException e) {
            LOG.error("From Zero: looking for a unique frame failed", e);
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
        State.get().tariffBack().clear();
        if (!Cabin.working()) return;
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        float power = Cabin.power();
        List<String> said = new ArrayList<>();
        Map<String, Integer> missed = new LinkedHashMap<>();
        for (String id : Cabin.placed()) {
            Def d = CabinDefs.get().def(id);
            if (d == null) continue;
            for (Effect e : d.effects) {
                if (e.scope() != Scope.MONTH) continue;
                float a = e.powered(power);
                if ("yield".equals(e.kind)) {
                    // 1.6.0 (FZ-130): only what there is room for, like the frames' production. Bigger amounts would
                    // otherwise put a fleet with full tanks over its capacity at every month's end.
                    int want = Math.round(a);
                    int got = Math.min(want, room(fleet.getCargo(), e.arg));
                    if (got > 0) {
                        fleet.getCargo().addCommodity(e.arg, got);
                        said.add("+" + got + " " + Cabin.NAMES.commodity(e.arg));
                    }
                    if (got < want) missed.merge(Cabin.NAMES.commodity(e.arg), want - got, Integer::sum);
                    continue;
                }
                if ("xp".equals(e.kind)) experience(fleet, e.arg, a);
                said.add(CabinDefs.line(e, "", power, Cabin.NAMES).replace(" each month", ""));
            }
        }
        String text = monthText(said, missed);
        if (!text.isEmpty()) say(text);
    }

    /** How many units of a good the fleet still has room for: fuel in its tanks, everything else in the hold. */
    private static int room(CargoAPI cargo, String good) {
        if (Commodities.FUEL.equals(good)) return (int) Math.max(0f, cargo.getMaxFuel() - cargo.getFuel());
        return (int) Math.max(0f, cargo.getMaxCapacity() - cargo.getSpaceUsed());
    }

    /** "+50 Supplies. There was no room for 100 Fuel." */
    public static String monthText(List<String> said, Map<String, Integer> missed) {
        String got = said.isEmpty() ? "" : String.join(", ", said) + ".";
        if (missed.isEmpty()) return got;
        List<String> left = new ArrayList<>();
        for (Map.Entry<String, Integer> m : missed.entrySet()) left.add(m.getValue() + " " + m.getKey());
        String all = left.size() < 2 ? left.get(0)
                : String.join(", ", left.subList(0, left.size() - 1)) + " and " + left.get(left.size() - 1);
        return (got.isEmpty() ? "there" : got + " There") + " was no room for " + all + ".";
    }

    /** Experience for the player, officers (all, the 2 highest below the top level, the 2 lowest, below level 3) or marines. */
    static void experience(CampaignFleetAPI fleet, String who, float a) {
        if ("player".equals(who)) {
            Global.getSector().getPlayerStats().addXP(Math.round(a));
            return;
        }
        if ("marines".equals(who)) {
            int marines = fleet.getCargo().getMarines();
            if (marines > 0) PlayerFleetPersonnelTracker.getInstance().getMarineData().addXP(marines * a / 100f);
            return;
        }
        List<OfficerDataAPI> officers = new ArrayList<>();
        for (OfficerDataAPI o : fleet.getFleetData().getOfficersCopy()) {
            if (o.getPerson() != null && !o.getPerson().isAICore()) officers.add(o);
        }
        Comparator<OfficerDataAPI> byLevel = Comparator.comparingInt(o -> o.getPerson().getStats().getLevel());
        List<OfficerDataAPI> gain = new ArrayList<>();
        if ("officers".equals(who)) {
            gain.addAll(officers);
        } else if ("officers_below_3".equals(who)) {
            for (OfficerDataAPI o : officers) if (o.getPerson().getStats().getLevel() < 3) gain.add(o);
        } else if ("officer_lowest".equals(who)) {
            officers.sort(byLevel);
            gain.addAll(officers.subList(0, Math.min(2, officers.size())));
        } else if ("officer_highest".equals(who)) {
            OfficerLevelupPlugin plugin = (OfficerLevelupPlugin) Global.getSettings().getPlugin("officerLevelUp");
            officers.removeIf(o -> plugin != null && o.getPerson().getStats().getLevel() >= plugin.getMaxLevel(o.getPerson()));
            officers.sort(byLevel.reversed());
            gain.addAll(officers.subList(0, Math.min(2, officers.size())));
        }
        for (OfficerDataAPI o : gain) o.addXP(Math.round(a));
    }

    // ---- Docking ----

    @Override
    public void reportPlayerOpenedMarket(MarketAPI market) {
        try {
            docked(market);
        } catch (RuntimeException e) {
            LOG.error("From Zero: the cabin's docking effects failed", e);
        }
        // 0.11.0 (FZ-25): the frames' stores buy below their minimums and the Trading Posts sell above their maximums.
        // 0.21.0 (FZ-96): only while frames and logistics are on.
        try {
            if (fromzero.Settings.logisticsHalf()) {
                fromzero.flotilla.Stores.docked(market);
            }
        } catch (RuntimeException e) {
            LOG.error("From Zero: the stores' trading failed", e);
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
            // 0.21.0 (FZ-96): From Zero's furniture is for the cabin, so none while the leader ship is turned off.
            if (fromzero.Settings.shipHalf()) stock(market);
        } catch (RuntimeException e) {
            LOG.error("From Zero: stocking furniture failed", e);
        }
    }

    private void docked(MarketAPI market) {
        if (market == null || market.isPlanetConditionMarketOnly()) return;
        Map<String, Long> gains = State.get().dockGains();
        float power = Cabin.power();
        Set<String> said = new HashSet<>();
        for (Object[] de : active("relationship")) {
            Def d = (Def) de[0];
            Effect e = (Effect) de[1];
            float points = e.powered(power) / 100f;
            String head = e.argHead();
            int days = e.argDays("faction".equals(head) ? 90 : 30);
            if ("faction".equals(head)) {
                FactionAPI f = market.getFaction();
                if (f == null || f.isPlayerFaction() || f.isHostileTo(Factions.PLAYER)) continue;
                String key = "f:" + d.id + ":" + f.getId();
                if (due(gains, key, days) && f.adjustRelationship(Factions.PLAYER, points, RepLevel.WELCOMING)) {
                    gains.put(key, Global.getSector().getClock().getTimestamp());
                    said.add(f.getDisplayNameWithArticle());
                }
                continue;
            }
            for (IntelInfoPlugin intel : Global.getSector().getIntelManager().getIntel(ContactIntel.class)) {
                PersonAPI p = ((ContactIntel) intel).getPerson();
                if (p == null || p.getMarket() != market || !ContactIntel.playerHasContact(p, false)) continue;
                if (!"contacts".equals(head) && !p.hasTag(head)) continue;
                if (p.getRelToPlayer().isHostile()) continue;
                String key = "c:" + d.id + ":" + p.getId();
                if (!due(gains, key, days)) continue;
                if (p.getRelToPlayer().adjustRelationship(points, RepLevel.COOPERATIVE)) {
                    gains.put(key, Global.getSector().getClock().getTimestamp());
                    said.add(p.getNameString());
                }
            }
        }
        if (!said.isEmpty()) say("your relations with " + Misc.getAndJoined(said.toArray(new String[0])) + " improved.");
    }

    private static boolean due(Map<String, Long> gains, String key, int days) {
        Long at = gains.get(key);
        return at == null || at == 0L || Global.getSector().getClock().getElapsedDaysSince(at) >= days;
    }

    // ---- Tariffs ----

    @Override
    public void reportPlayerMarketTransaction(PlayerMarketTransaction transaction) {
        try {
            tariffs(transaction);
        } catch (RuntimeException e) {
            LOG.error("From Zero: the cabin's tariffs failed", e);
        }
    }

    private void tariffs(PlayerMarketTransaction t) {
        MarketAPI market = t == null ? null : t.getMarket();
        if (market == null) return;
        float tariff = 0f;
        for (PlayerMarketTransaction.TransactionLineItem line : t.getLineItems()) tariff += Math.abs(line.getTariff());
        if (tariff <= 0f) return;
        float power = Cabin.power();
        Map<String, Float> used = State.get().tariffBack();
        float back = 0f;
        for (Object[] de : active("tariff")) {
            Def d = (Def) de[0];
            Effect e = (Effect) de[1];
            if (!inGroup(market, e.arg)) continue;
            Float u = used.get(d.id);
            float left = e.cap - (u == null ? 0f : u);
            // 0.28.0 (FZ-116): each piece refunds its share of what the others left.
            float give = Math.min(left, (tariff - back) * e.powered(power) / 100f);
            if (give < 1f) continue;
            give = (float) Math.floor(give);
            used.put(d.id, (u == null ? 0f : u) + give);
            back += give;
        }
        if (back > 0f) {
            Global.getSector().getPlayerFleet().getCargo().getCredits().add(back);
            say("you got back " + Misc.getDGSCredits(back) + " of tariffs.");
        }
    }

    /** True when the market is in the group: a faction id, independent, luddic_majority, military_base, commission. */
    static boolean inGroup(MarketAPI m, String group) {
        switch (group) {
            case "luddic_majority": return m.hasCondition(Conditions.LUDDIC_MAJORITY);
            case "military_base": return m.hasIndustry(Industries.MILITARYBASE) || m.hasIndustry(Industries.HIGHCOMMAND);
            case "commission": return m.getFactionId() != null && m.getFactionId().equals(Misc.getCommissionFactionId());
            case "heavy_industry":
                for (Industry i : m.getIndustries()) if (i.getSpec().hasTag(Industries.TAG_HEAVYINDUSTRY)) return true;
                return false;
            default: return group.equals(m.getFactionId());
        }
    }

    // ---- After a battle ----

    private static final class Battles extends BaseCampaignEventListener {
        Battles() {
            super(false);
        }

        @Override
        public void reportPlayerEngagement(EngagementResultAPI result) {
            try {
                EngagementResultForFleetAPI player = result.getWinnerResult().isPlayer() ? result.getWinnerResult()
                        : result.getLoserResult();
                if (player != null && player.getDestroyed() != null && !player.getDestroyed().isEmpty()) shipLost = true;
            } catch (RuntimeException e) {
                LOG.error("From Zero: the cabin could not read a battle", e);
            }
        }

        @Override
        public void reportBattleFinished(CampaignFleetAPI primaryWinner, BattleAPI battle) {
            try {
                if (battle == null || !battle.isPlayerInvolved()) return;
                afterBattle();
            } catch (RuntimeException e) {
                LOG.error("From Zero: the cabin's after-battle effects failed", e);
            }
        }
    }

    static void afterBattle() {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        float power = Cabin.power();
        List<String> said = new ArrayList<>();
        int lost = crewBefore < 0 ? 0 : crewBefore - fleet.getCargo().getCrew();
        if (lost > 0) {
            int back = 0;
            for (Object[] de : active("crew_returned")) {
                Effect e = (Effect) de[1];
                if ("hyperspace".equals(e.arg) && !fleet.isInHyperspace()) continue;
                if ("no_ship_destroyed".equals(e.arg) && shipLost) continue;
                back += (int) Math.min(e.cap, Math.round((lost - back) * e.powered(power) / 100f));
            }
            if (back > 0) {
                fleet.getCargo().addCrew(back);
                said.add(back + " crew came back");
            }
        }
        FleetMemberAPI leader = Leader.inFleet();
        if (leader != null && leaderCrBefore >= 0f) {
            float cr = leader.getRepairTracker().getCR();
            float cost = leaderCrBefore - cr;
            float kept = 1f;
            for (Object[] de : active("cr_regained")) kept *= 1f - ((Effect) de[1]).powered(power) / 100f;
            if (cost > 0f && kept < 1f) {
                float gain = cost * (1f - kept);
                leader.getRepairTracker().setCR(Math.min(leader.getRepairTracker().getMaxCR(), cr + gain));
                said.add("the leader ship got back " + Math.round(gain * 100f) + "% combat readiness");
            }
        }
        crewBefore = fleet.getCargo().getCrew();
        leaderCrBefore = leader == null ? -1f : leader.getRepairTracker().getCR();
        if (!said.isEmpty()) say(String.join(", ", said) + ".");
    }

    // ---- After a raid ----

    @Override
    public void reportRaidForValuablesFinishedBeforeCargoShown(InteractionDialogAPI dialog, MarketAPI market,
            TempData actionData, CargoAPI cargo) {
        raided(actionData);
    }

    @Override
    public void reportRaidToDisruptFinished(InteractionDialogAPI dialog, MarketAPI market, TempData actionData,
            Industry industry) {
        raided(actionData);
    }

    @Override
    public void reportTacticalBombardmentFinished(InteractionDialogAPI dialog, MarketAPI market, TempData actionData) {
    }

    @Override
    public void reportSaturationBombardmentFinished(InteractionDialogAPI dialog, MarketAPI market, TempData actionData) {
    }

    private void raided(TempData data) {
        try {
            int lost = data == null ? 0 : data.marinesLost;
            if (lost <= 0) return;
            float power = Cabin.power();
            int back = 0;
            for (Object[] de : active("marines_returned")) {
                Effect e = (Effect) de[1];
                back += (int) Math.min(e.cap, Math.round((lost - back) * e.powered(power) / 100f));
            }
            if (back <= 0) return;
            Global.getSector().getPlayerFleet().getCargo().addMarines(back);
            say(back + " marines came back.");
        } catch (RuntimeException e) {
            LOG.error("From Zero: the cabin's raid effect failed", e);
        }
    }

    // ---- Recovered ships ----

    @Override
    public void reportShipsRecovered(List<FleetMemberAPI> ships, InteractionDialogAPI dialog) {
        try {
            recovered(ships, dialog);
        } catch (RuntimeException e) {
            LOG.error("From Zero: the cabin's recovery effects failed", e);
        }
    }

    private void recovered(List<FleetMemberAPI> ships, InteractionDialogAPI dialog) {
        if (ships == null || ships.isEmpty()) return;
        SectorEntityToken target = dialog == null ? null : dialog.getInteractionTarget();
        boolean derelict = target != null && Entities.WRECK.equals(target.getCustomEntityType());
        float power = Cabin.power();
        List<String> said = new ArrayList<>();
        for (FleetMemberAPI m : ships) {
            int fewer = 0;
            for (Object[] de : active("recovery_dmods")) {
                Effect e = (Effect) de[1];
                if (!inGroup(m, e.arg, derelict)) continue;
                fewer += Math.round(e.powered(power));
            }
            int removed = removeDMods(m, fewer);
            if (removed > 0) said.add(m.getShipName() + " has " + removed + " less d-mod" + (removed > 1 ? "s" : ""));
        }
        Map<String, Long> last = State.get().recoveryCargo();
        for (Object[] de : active("recovery_cargo")) {
            Def d = (Def) de[0];
            Effect e = (Effect) de[1];
            boolean match = false;
            for (FleetMemberAPI m : ships) if (inGroup(m, e.argHead(), derelict)) match = true;
            Long at = last.get(d.id);
            if (!match || (at != null && at != 0L
                    && Global.getSector().getClock().getElapsedDaysSince(at) < CabinDefs.get().recoveryCargoDays)) {
                continue;
            }
            int n = Math.round(e.powered(power));
            Global.getSector().getPlayerFleet().getCargo().addCommodity(e.argTail(), n);
            last.put(d.id, Global.getSector().getClock().getTimestamp());
            said.add("+" + n + " " + Cabin.NAMES.commodity(e.argTail()));
        }
        if (!said.isEmpty()) say(String.join(", ", said) + ".");
    }

    /** True when the ship is in the group: a hull size, civilian, a design type, pirate, or from a derelict. */
    static boolean inGroup(FleetMemberAPI m, String group, boolean derelict) {
        ShipHullSpecAPI h = m.getHullSpec();
        if (h == null) return false;
        String maker = h.getManufacturer() == null ? "" : h.getManufacturer().toLowerCase();
        switch (group) {
            case "frigate": return m.isFrigate();
            case "destroyer": return m.isDestroyer();
            case "cruiser": return m.isCruiser();
            case "capital": return m.isCapital();
            case "civilian": return m.isCivilian();
            case "low_tech": return maker.equals("low tech");
            case "midline": return maker.equals("midline");
            case "high_tech": return maker.equals("high tech");
            case "pirate": return maker.equals("pirate");
            case "derelict": return derelict;
            default: return false;
        }
    }

    /** Takes up to n d-mods off a recovered ship, always leaving one; a ship the game marks unrestorable keeps all. */
    static int removeDMods(FleetMemberAPI m, int n) {
        ShipVariantAPI v = m.getVariant();
        if (n <= 0 || v == null || v.hasTag(Tags.VARIANT_UNRESTORABLE)) return 0;
        List<String> dmods = new ArrayList<>();
        for (String id : v.getHullMods()) {
            HullModSpecAPI spec = Global.getSettings().getHullModSpec(id);
            if (spec != null && spec.hasTag(Tags.HULLMOD_DMOD)) dmods.add(id);
        }
        int removed = 0;
        while (removed < n && dmods.size() > 1) {
            DModManager.removeDMod(v, dmods.remove(dmods.size() - 1));
            removed++;
        }
        if (removed > 0) m.updateStats();
        return removed;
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
            // 0.19.0 (FZ-91): Fractal Fragments from the Omega ships of the battle, before the no-furniture rule below.
            fromzero.frames.Fragments.intoLoot(loot);
            fromzero.research.Perks.coresIntoLoot(loot);
            // 0.26.0 (FZ-104): unique modules, from the battle or the place being salvaged.
            fromzero.flotilla.RareFinds.intoLoot(loot, dialog);
        } catch (RuntimeException e) {
            LOG.error("From Zero: Fractal Fragment loot failed", e);
        }
        try {
            // 0.21.0 (FZ-96): no cabin furniture while the leader ship is turned off.
            if (loot == null || special(dialog) || !fromzero.Settings.shipHalf()) return;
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
