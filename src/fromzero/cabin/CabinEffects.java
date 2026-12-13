package fromzero.cabin;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.characters.AbilityPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.MutableFleetStatsAPI;
import com.fs.starfarer.api.impl.campaign.ids.Abilities;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Stats;
import com.fs.starfarer.api.util.Misc;

import fromzero.State;
import fromzero.cabin.CabinDefs.Def;
import fromzero.cabin.CabinDefs.Effect;
import fromzero.cabin.CabinDefs.Scope;

/**
 * 0.9.0 (FZ-47): puts the cabin's effects on the game's stats. Fleet effects go on the fleet's stats ({@link CabinWatch}
 * checks the fleet's situation twice a second), every-ship effects on each ship when the fleet syncs (FleetRules),
 * leader ship effects on the leader ship (LeaderCore): always-on ones when its stats are built, battle ones every frame
 * of a battle. Nothing works while the leader ship is out of the fleet.
 */
public final class CabinEffects {

    static final String PREFIX = "fz_cabin_";
    static final String DESC = "Captain's cabin";

    private CabinEffects() {
    }

    static String key(Def d, int i) {
        return PREFIX + d.id + "_" + i;
    }

    // ---- The fleet's situation ----

    /** What the fleet is doing now, for occasions. */
    public static final class Situation {
        boolean hyperspace, dark, slow, burn, noMarket, lowSupplies, docked;

        boolean ok(String when) {
            if (when == null || when.isEmpty()) return true;
            switch (when) {
                case "hyperspace": return hyperspace;
                case "dark": return dark;
                case "slow": return slow;
                case "burn": return burn;
                case "no_market": return noMarket;
                case "low_supplies": return lowSupplies;
                case "docked": return docked;
                default: return false;
            }
        }
    }

    public static Situation now(CampaignFleetAPI fleet) {
        Situation s = new Situation();
        if (fleet == null) return s;
        CabinDefs d = CabinDefs.get();
        s.hyperspace = fleet.isInHyperspace();
        s.dark = !fleet.isTransponderOn();
        s.slow = Misc.isSlowMoving(fleet);
        AbilityPlugin burn = fleet.getAbility(Abilities.SUSTAINED_BURN);
        s.burn = burn != null && burn.isActive();
        if (!fleet.isInHyperspace() && fleet.getStarSystem() != null) {
            boolean market = false;
            for (MarketAPI m : Misc.getMarketsInLocation(fleet.getContainingLocation())) {
                if (!m.isHidden() && !m.isPlanetConditionMarketOnly()) market = true;
            }
            s.noMarket = !market;
        }
        float perDay = fleet.getLogistics().getTotalSuppliesPerDay();
        float supplies = fleet.getCargo().getCommodityQuantity(Commodities.SUPPLIES);
        s.lowSupplies = perDay > 0f && supplies / perDay < d.lowSupplyDays;
        long left = State.get().lastUndock();
        s.docked = left != 0L && Global.getSector().getClock().getElapsedDaysSince(left) < d.dockedDays;
        return s;
    }

    // ---- Fleet effects ----

    /** Turns every fleet effect on or off for the situation. */
    public static void applyFleet(CampaignFleetAPI fleet, Situation s) {
        if (fleet == null) return;
        boolean working = Cabin.working();
        Set<String> placed = new HashSet<>(Cabin.placed());
        MutableFleetStatsAPI fs = fleet.getStats();
        for (Def d : CabinDefs.get().defs.values()) {
            boolean on = working && placed.contains(d.id) && s.ok(d.when);
            for (int i = 0; i < d.effects.size(); i++) {
                Effect e = d.effects.get(i);
                if (e.scope() == Scope.FLEET) fleetStat(fs, e, key(d, i), on);
            }
        }
    }

    static void fleetStat(MutableFleetStatsAPI fs, Effect e, String key, boolean on) {
        float a = e.amount;
        switch (e.kind) {
            case "sensor":
                if (on) fs.getSensorRangeMod().modifyPercent(key, a, DESC);
                else fs.getSensorRangeMod().unmodify(key);
                break;
            case "stealth":
                if (on) fs.getDetectedRangeMod().modifyMult(key, 1f - a / 100f, DESC);
                else fs.getDetectedRangeMod().unmodify(key);
                break;
            case "salvage":
                if (on) fs.getDynamic().getStat(Stats.SALVAGE_VALUE_MULT_FLEET_NOT_RARE).modifyFlat(key, a / 100f, DESC);
                else fs.getDynamic().getStat(Stats.SALVAGE_VALUE_MULT_FLEET_NOT_RARE).unmodify(key);
                break;
            case "battle_salvage":
                if (on) fs.getDynamic().getStat(Stats.BATTLE_SALVAGE_MULT_FLEET).modifyFlat(key, a / 100f, DESC);
                else fs.getDynamic().getStat(Stats.BATTLE_SALVAGE_MULT_FLEET).unmodify(key);
                break;
            case "ground":
                if (on) fs.getDynamic().getMod(Stats.PLANETARY_OPERATIONS_MOD).modifyPercent(key, a, DESC);
                else fs.getDynamic().getMod(Stats.PLANETARY_OPERATIONS_MOD).unmodify(key);
                break;
            case "marines":
                if (on) fs.getDynamic().getStat(Stats.PLANETARY_OPERATIONS_CASUALTIES_MULT).modifyMult(key, 1f - a / 100f, DESC);
                else fs.getDynamic().getStat(Stats.PLANETARY_OPERATIONS_CASUALTIES_MULT).unmodify(key);
                break;
            case "crew_safety":
                if (on) fs.getDynamic().getStat(Stats.NON_COMBAT_CREW_LOSS_MULT).modifyMult(key, 1f - a / 100f, DESC);
                else fs.getDynamic().getStat(Stats.NON_COMBAT_CREW_LOSS_MULT).unmodify(key);
                break;
            default:
                break;
        }
    }

    // ---- Every-ship effects (at each fleet sync) ----

    /** The every-ship effects on now, as one string: when it changes, the fleet syncs again. */
    public static String shipSignature(Situation s) {
        if (!Cabin.working()) return "";
        StringBuilder b = new StringBuilder();
        for (String id : Cabin.placed()) {
            Def d = CabinDefs.get().def(id);
            if (d == null || !s.ok(d.when)) continue;
            for (int i = 0; i < d.effects.size(); i++) {
                if (d.effects.get(i).scope() == Scope.SHIP) b.append(key(d, i)).append(';');
            }
        }
        return b.toString();
    }

    /** Called by FleetRules for every ship of the player's fleet. */
    public static void applyShip(MutableShipStatsAPI st, Situation s) {
        boolean working = Cabin.working();
        Set<String> placed = new HashSet<>(Cabin.placed());
        for (Def d : CabinDefs.get().defs.values()) {
            boolean on = working && placed.contains(d.id) && s.ok(d.when);
            for (int i = 0; i < d.effects.size(); i++) {
                Effect e = d.effects.get(i);
                if (e.scope() == Scope.SHIP) shipStat(st, e, key(d, i), on);
            }
        }
    }

    static void shipStat(MutableShipStatsAPI st, Effect e, String key, boolean on) {
        float a = e.amount;
        switch (e.kind) {
            case "supplies":
                if (on) st.getSuppliesPerMonth().modifyPercent(key, -a, DESC);
                else st.getSuppliesPerMonth().unmodify(key);
                break;
            case "fuel":
                if (on) st.getFuelUseMod().modifyPercent(key, -a, DESC);
                else st.getFuelUseMod().unmodify(key);
                break;
            case "recovery":
                if (on) st.getBaseCRRecoveryRatePercentPerDay().modifyPercent(key, a, DESC);
                else st.getBaseCRRecoveryRatePercentPerDay().unmodify(key);
                break;
            case "repair":
                if (on) st.getRepairRatePercentPerDay().modifyPercent(key, a, DESC);
                else st.getRepairRatePercentPerDay().unmodify(key);
                break;
            default:
                break;
        }
    }

    // ---- The leader ship ----

    /**
     * When the leader ship's stats are built: always-on effects on, battle ones off (a battle turns them on as their
     * moment comes).
     */
    public static void applyLeader(MutableShipStatsAPI st) {
        boolean working;
        Set<String> placed;
        try {
            if (Global.getSector() == null || Global.getSector().getPlayerFleet() == null) return;
            working = Cabin.working();
            placed = new HashSet<>(Cabin.placed());
        } catch (RuntimeException e) {
            return;
        }
        for (Def d : CabinDefs.get().defs.values()) {
            boolean on = working && placed.contains(d.id) && d.when.isEmpty();
            for (int i = 0; i < d.effects.size(); i++) {
                Effect e = d.effects.get(i);
                if (e.scope() == Scope.LEADER) leaderStat(st, e, key(d, i), on);
            }
        }
    }

    static void leaderStat(MutableShipStatsAPI st, Effect e, String key, boolean on) {
        float a = e.amount;
        float less = 1f - a / 100f;
        switch (e.kind) {
            case "speed":
                if (on) st.getMaxSpeed().modifyPercent(key, a);
                else st.getMaxSpeed().unmodify(key);
                break;
            case "range":
                if (on) {
                    st.getBallisticWeaponRangeBonus().modifyPercent(key, a);
                    st.getEnergyWeaponRangeBonus().modifyPercent(key, a);
                } else {
                    st.getBallisticWeaponRangeBonus().unmodify(key);
                    st.getEnergyWeaponRangeBonus().unmodify(key);
                }
                break;
            case "dissipation":
                if (on) st.getFluxDissipation().modifyPercent(key, a);
                else st.getFluxDissipation().unmodify(key);
                break;
            case "flux":
                if (on) st.getFluxCapacity().modifyPercent(key, a);
                else st.getFluxCapacity().unmodify(key);
                break;
            case "shield":
                if (on) st.getShieldDamageTakenMult().modifyMult(key, less);
                else st.getShieldDamageTakenMult().unmodify(key);
                break;
            case "armor":
                if (on) st.getArmorDamageTakenMult().modifyMult(key, less);
                else st.getArmorDamageTakenMult().unmodify(key);
                break;
            case "max_cr":
                if (on) st.getMaxCombatReadiness().modifyFlat(key, a / 100f, DESC);
                else st.getMaxCombatReadiness().unmodify(key);
                break;
            case "peak":
                if (on) st.getPeakCRDuration().modifyPercent(key, a);
                else st.getPeakCRDuration().unmodify(key);
                break;
            case "handling":
                if (on) {
                    st.getAcceleration().modifyPercent(key, a);
                    st.getDeceleration().modifyPercent(key, a);
                    st.getTurnAcceleration().modifyPercent(key, a);
                    st.getMaxTurnRate().modifyPercent(key, a);
                } else {
                    st.getAcceleration().unmodify(key);
                    st.getDeceleration().unmodify(key);
                    st.getTurnAcceleration().unmodify(key);
                    st.getMaxTurnRate().unmodify(key);
                }
                break;
            case "overload":
                if (on) st.getOverloadTimeMod().modifyMult(key, less);
                else st.getOverloadTimeMod().unmodify(key);
                break;
            case "emp":
                if (on) st.getEmpDamageTakenMult().modifyMult(key, less);
                else st.getEmpDamageTakenMult().unmodify(key);
                break;
            case "time":
                if (on) st.getTimeMult().modifyMult(key, 1f + a / 100f);
                else st.getTimeMult().unmodify(key);
                break;
            default:
                break;
        }
    }

    // ---- In battle ----

    private static final String OUTNUMBERED = "fz_cabin_outnumbered";
    private static final String OUTNUMBERED_AT = "fz_cabin_outnumbered_at";
    private static final String VENTING = "fz_cabin_venting";
    private static final String VENTED_LEFT = "fz_cabin_vented_left";

    /** Every frame of a battle, from the leader ship's hull mod: battle effects on while their moment lasts. */
    public static void combat(ShipAPI ship, float amount) {
        CombatEngineAPI engine = Global.getCombatEngine();
        if (engine == null || ship == null) return;
        List<String> placed;
        boolean working;
        try {
            if (Global.getSector() == null || Global.getSector().getPlayerFleet() == null) return;
            placed = Cabin.placed();
            working = Cabin.working();
        } catch (RuntimeException e) {
            return;
        }
        boolean alive = ship.isAlive() && !ship.isHulk();
        Map<String, Object> data = ship.getCustomData();
        // Vented: the 30 seconds after an overload or a vent ends.
        boolean venting = ship.getFluxTracker() != null && ship.getFluxTracker().isOverloadedOrVenting();
        float left = data.get(VENTED_LEFT) instanceof Float ? (Float) data.get(VENTED_LEFT) : 0f;
        if (venting) {
            ship.setCustomData(VENTING, Boolean.TRUE);
            left = 0f;
        } else if (Boolean.TRUE.equals(data.get(VENTING))) {
            ship.setCustomData(VENTING, Boolean.FALSE);
            left = CabinDefs.get().ventedSeconds;
        } else {
            left = Math.max(0f, left - amount);
        }
        ship.setCustomData(VENTED_LEFT, left);

        MutableShipStatsAPI st = ship.getMutableStats();
        boolean player = ship == engine.getPlayerShip();
        for (String id : placed) {
            Def d = CabinDefs.get().def(id);
            if (d == null || d.when.isEmpty() || !CabinDefs.BATTLE_WHEN.contains(d.when)) continue;
            boolean on = working && alive && moment(d.when, ship, engine, left);
            for (int i = 0; i < d.effects.size(); i++) {
                Effect e = d.effects.get(i);
                if (e.scope() != Scope.LEADER) continue;
                String key = key(d, i);
                leaderStat(st, e, key, on);
                if ("time".equals(e.kind)) {
                    // As Temporal Shell does: the battle slows for the player so the ship's faster time is felt.
                    if (on && player) engine.getTimeMult().modifyMult(key, 1f / (1f + e.amount / 100f));
                    else engine.getTimeMult().unmodify(key);
                }
            }
        }
    }

    private static boolean moment(String when, ShipAPI ship, CombatEngineAPI engine, float ventedLeft) {
        switch (when) {
            case "opening": return ship.getFullTimeDeployed() < CabinDefs.get().openingSeconds;
            case "outnumbered": return outnumbered(ship, engine);
            case "peak_out": return ship.getFullTimeDeployed() > 1f && ship.getPeakTimeRemaining() <= 0f;
            case "vented": return ventedLeft > 0f;
            default: return false;
        }
    }

    /** True while the other side has more fleet points on the field. Worked out once a second; never in the simulator. */
    private static boolean outnumbered(ShipAPI ship, CombatEngineAPI engine) {
        if (engine.isSimulation()) return false;
        Map<String, Object> data = engine.getCustomData();
        float now = engine.getTotalElapsedTime(false);
        Object at = data.get(OUTNUMBERED_AT);
        if (at instanceof Float && now - (Float) at < 1f && data.get(OUTNUMBERED) instanceof Boolean) {
            return (Boolean) data.get(OUTNUMBERED);
        }
        float ours = 0f, theirs = 0f;
        for (ShipAPI s : engine.getShips()) {
            if (s.isFighter() || !s.isAlive() || s.isHulk() || s.isStationModule()) continue;
            FleetMemberAPI m = s.getFleetMember();
            float fp = m != null ? m.getFleetPointCost() : 0f;
            if (s.getOwner() == ship.getOwner()) ours += fp;
            else if (s.getOwner() == 0 || s.getOwner() == 1) theirs += fp;
        }
        boolean out = theirs > ours;
        data.put(OUTNUMBERED, out);
        data.put(OUTNUMBERED_AT, now);
        return out;
    }
}
