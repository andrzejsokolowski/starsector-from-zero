package fromzero.hullmods;

import java.util.ArrayList;
import java.util.List;

import org.apache.log4j.Logger;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.HullModFleetEffect;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.MutableStat;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.StatBonus;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Stats;
import com.fs.starfarer.api.loading.HullModSpecAPI;

import fromzero.Leader;
import fromzero.Settings;
import fromzero.flotilla.Flotilla;
import fromzero.frames.Catalog;
import fromzero.frames.Frames;

/**
 * A hidden hull mod no ship carries: the game calls {@link #onFleetSync} on every hull mod class whenever a fleet is
 * updated, after each ship's stats are rebuilt and before cargo, fuel and crew space are added up. For the player's
 * fleet only, it turns the base game's logistics down (FZ-22), adds the frames' space, fuel use, sensor profile and
 * supplies to the leader ship, or to the flagship while the leader ship is gone (FZ-21), and sets every ship to the
 * drive bubble burn (0.5.0, FZ-30).
 *
 * <p>0.5.0 (FZ-52, a read of the game and the installed mods): a flat bonus is scaled by a stat's multipliers but never
 * by its percent bonuses, so only multipliers are divided out; the skills' multipliers in {@code keepMults} stay, so
 * Bulk Transport and the like count for the frames too.
 */
public class FleetRules extends BaseHullMod implements HullModFleetEffect {

    public static final String ID = "fz_fleet_rules";
    private static final String FLOTILLA = "fz_flotilla";
    private static final String BUBBLE = "fz_bubble";
    /** 1.3.0 (FZ-81): the extra burn (engines against weight), a flat bonus on the fleet's burn. */
    public static final String EXTRA_BURN = "fz_extra_burn";
    private static final String NOA = "fz_noa";
    /** 1.14.0 (FZ-150): Ilse Moravec, on the most visible ship. */
    private static final String MORAVEC = "fz_moravec";
    /** 1.14.0 (FZ-152): Solar Shielding. */
    private static final String SOLAR = "fz_solar";
    /** 0.20.0 (FZ-34): the fleet support modules' share on every ship and on the fleet. */
    private static final String SUPPORT = "fz_support";
    /** 0.28.0 (FZ-106): the Icebreaker. */
    private static final String STORMPROOF = "fz_stormproof";
    private static final Logger LOG = Global.getLogger(FleetRules.class);
    /** The hull mods under Logistics in refit (not the ids in frames.json), read from the game once. */
    private static List<String> logisticsMods;

    /** The fleet's bubble burn the last time it was worked out, for the Fleet page. */
    public static volatile float lastBurn = -1f;
    /**
     * The last drive bubble's parts, for the Fleet page. 0.9.2: thrust from the frames, the frames'
     * weight, the slowest ship's burn and name.
     */
    public static volatile float lastFrameThrust, lastFrameWeight, lastSlowest;
    /**
     * 0.11.1: the base burn (frames.json baseBurn plus research) the last time the bubble was worked out. The only part
     * Sustained Burn doubles: never add skills or other bonuses to it on a page (1.13.1, FZ-146).
     */
    public static volatile float lastBase;
    /** 0.28.0 (FZ-115): the ships and frames that make up the fleet's sensor profile, biggest first. */
    public static volatile List<Flotilla.Profile> lastVisible = new ArrayList<>();
    public static volatile String lastSlowestName;
    /**
     * 0.13.0 (FZ-46): the ship that carries only shielded frames' cargo (and its own), so it should carry the hidden
     * Shielded Cargo Holds hull mod ({@code Upgrades.watchShield}). 0.21.0 (FZ-96): the fleet member id of the frames'
     * carrier (the leader ship, else the flagship or another combat ship), or null when no ship should have it.
     */
    public static volatile String shieldShipId;

    @Override
    public void advanceInCampaign(CampaignFleetAPI fleet) {
    }

    @Override
    public boolean withAdvanceInCampaign() {
        return false;
    }

    @Override
    public boolean withOnFleetSync() {
        return true;
    }

    @Override
    public void onFleetSync(CampaignFleetAPI fleet) {
        if (fleet == null || !fleet.isPlayerFleet()) return;
        try {
            apply(fleet);
        } catch (RuntimeException e) {
            LOG.error("From Zero: the fleet rules could not be applied", e);
        }
    }

    private static List<String> logisticsMods() {
        if (logisticsMods == null) {
            Catalog c = Catalog.get();
            List<String> out = new ArrayList<>();
            for (HullModSpecAPI s : Global.getSettings().getAllHullModSpecs()) {
                for (String tag : c.logisticsTags) {
                    if (s.hasUITag(tag)) {
                        out.add(s.getId());
                        break;
                    }
                }
            }
            out.removeAll(c.logisticsMods);
            logisticsMods = out;
        }
        return logisticsMods;
    }

    private static void apply(CampaignFleetAPI fleet) {
        // 0.21.0 (FZ-96): with frames and logistics turned off only the cabin's every-ship effects are set here. Ship
        // stats are built anew before every fleet sync, so the base game's numbers are back; the fleet's own salvage share
        // is taken off below.
        boolean logistics = Settings.logisticsHalf();
        boolean civOff = Settings.civilianOff();
        boolean half = Settings.combatHalf();
        boolean modsOff = Settings.logisticsModsOff();
        FleetMemberAPI carrier = carrier(fleet);
        List<FleetMemberAPI> members = fleet.getFleetData().getMembersListCopy();
        // 0.13.0 (FZ-46): cargo scans count a ship's whole cargo as shielded when it has the Shielded Cargo Holds hull
        // mod. So the leader ship carries the shielded frames' cargo, and another combat ship the rest. 0.21.0 (FZ-96):
        // with no leader ship in the fleet, the carrier (the flagship or another combat ship) does it the same way.
        Flotilla.Totals totals = logistics ? Flotilla.totals(Frames.owned()) : null;
        FleetMemberAPI rest = null;
        boolean shield = false;
        if (totals != null && carrier != null && !isCivilian(carrier) && totals.shieldedCargo > 0f) {
            rest = second(fleet, carrier);
            shield = rest != null || totals.shieldedCargo >= totals.cargo;
        }
        shieldShipId = shield ? carrier.getId() : null;
        float carrierCargo = totals == null ? 0f : rest != null ? totals.shieldedCargo : totals.cargo;
        // 0.9.0 (FZ-47): the captain's cabin's every-ship effects, for what the fleet is doing now.
        fromzero.cabin.CabinEffects.Situation now = fromzero.cabin.CabinEffects.now(fleet);
        boolean stormproof = logistics && fromzero.frames.Uniques.on(fromzero.frames.Uniques.STORMPROOF);
        float solar = totals == null ? 1f : fromzero.flotilla.Upgrades.get().solar(Frames.owned());
        boolean recrew = false;
        for (FleetMemberAPI m : members) {
            if (m.isFighterWing()) continue;
            MutableShipStatsAPI s = m.getStats();
            fromzero.cabin.CabinEffects.applyShip(s, now);
            s.getCargoMod().unmodify(ID);
            s.getFuelMod().unmodify(ID);
            s.getMaxCrewMod().unmodify(ID);
            s.getCargoMod().unmodify(FLOTILLA);
            s.getFuelMod().unmodify(FLOTILLA);
            s.getMaxCrewMod().unmodify(FLOTILLA);
            s.getFuelUseMod().unmodify(FLOTILLA);
            s.getSensorProfile().unmodify(FLOTILLA);
            s.getSuppliesPerMonth().unmodify(FLOTILLA);
            s.getSensorStrength().unmodify(FLOTILLA);
            s.getMaxBurnLevel().unmodify(BUBBLE);
            s.getDynamic().getMod(Stats.SALVAGE_VALUE_MULT_MOD).unmodify(ID);
            // 0.20.0 (FZ-34): Maintenance Bays and Fuel Recyclers on every ship. The frames' own share is already
            // smaller in the totals, and addFrames divides this multiplier out of it, so it is not taken twice.
            s.getSuppliesPerMonth().unmodify(SUPPORT);
            s.getFuelUseMod().unmodify(SUPPORT);
            s.getSensorProfile().unmodify(MORAVEC);
            s.getDynamic().getStat(Stats.CORONA_EFFECT_MULT).unmodify(SOLAR);
            s.getDynamic().getStat(Stats.CORONA_EFFECT_MULT).unmodify(STORMPROOF);
            // 0.21.0 (FZ-96): frames and logistics off: nothing of From Zero's own on the ship.
            if (totals == null) continue;
            if (totals.maintenance > 0f) {
                s.getSuppliesPerMonth().modifyMult(SUPPORT, 1f - totals.maintenance / 100f, "Maintenance bays (From Zero)");
            }
            if (totals.recycle > 0f) {
                s.getFuelUseMod().modifyMult(SUPPORT, 1f - totals.recycle / 100f, "Fuel recyclers (From Zero)");
            }
            // Storms, coronas and pulsar beams all go by this one number.
            if (stormproof) s.getDynamic().getStat(Stats.CORONA_EFFECT_MULT).modifyMult(STORMPROOF, 0f, "Icebreaker");
            if (solar < 1f) s.getDynamic().getStat(Stats.CORONA_EFFECT_MULT).modifyMult(SOLAR, solar, "Solar Shielding on frames");

            if (modsOff) {
                float needed = m.getMinCrew();
                if (m.getVariant() != null) {
                    for (String id : logisticsMods()) if (m.getVariant().hasHullMod(id)) stripSpace(s, id);
                    for (String id : Catalog.get().logisticsMods) if (m.getVariant().hasHullMod(id)) strip(s, id);
                }
                if (m.getMinCrew() != needed) recrew = true;
            }
            boolean civilian = isCivilian(m);
            if (civilian && civOff) {
                if (m == carrier) {
                    // 0.27.0 (FZ-112): with only civilian ships in the fleet one of them carries the frames' space. Times
                    // 0 would take that space too, so its own is taken off as a flat amount.
                    takeOwn(s.getCargoMod(), m.getCargoCapacity());
                    takeOwn(s.getFuelMod(), m.getFuelCapacity());
                } else {
                    s.getCargoMod().modifyMult(ID, 0f, "Civilian hull (From Zero)");
                    s.getFuelMod().modifyMult(ID, 0f, "Civilian hull (From Zero)");
                }
                // No spare berths: room for its own crew only. Crew multipliers (Bulk Transport) scale the flat too.
                float extra = m.getMaxCrew() - m.getMinCrew();
                float crewMult = mult(s.getMaxCrewMod(), false);
                if (extra > 0 && crewMult > 0) {
                    s.getMaxCrewMod().modifyFlat(ID, -extra / crewMult, "Civilian hull (From Zero)");
                }
                s.getDynamic().getMod(Stats.SALVAGE_VALUE_MULT_MOD).modifyMult(ID, 0f);
            } else if (!civilian && half) {
                s.getCargoMod().modifyMult(ID, 0.5f, "Combat hull (From Zero)");
                s.getFuelMod().modifyMult(ID, 0.5f, "Combat hull (From Zero)");
            }
            // 0.27.0 (FZ-110, Overflow holds): the room it opened for cargo over capacity (Perks.watch).
            // 1.14.0 (FZ-150): and the room Dell Iyer saves on metals and ore.
            float open = fromzero.research.Perks.overflowRoom() + fromzero.captains.Captains.metalRoom();
            if (m == carrier) addFrames(s, totals, carrierCargo + (rest == null ? open : 0f));
            if (m == rest) addCargo(s, totals.cargo - totals.shieldedCargo + open);
        }
        if (recrew) recrew(fleet, members);
        salvage(fleet, totals == null ? 0f : totals.salvage);
        lastVisible = totals == null ? new ArrayList<>() : sensorProfile(members);
        // 1.16.0 (FZ-156): Noa Hayami. Part of the extra burn, by her name, like Navigation.
        int noa = logistics ? fromzero.captains.Captains.extraBurn() : 0;
        StatBonus fleetwide = fleet.getStats().getFleetwideMaxBurnMod();
        if (noa == 0) fleetwide.unmodify(NOA);
        else fleetwide.modifyFlat(NOA, noa, "Noa Hayami");
        if (totals != null && Settings.bubbleBurn()) {
            bubble(fleet, members, totals);
        } else {
            lastBurn = -1f;
            fleet.getStats().getFleetwideMaxBurnMod().unmodify(EXTRA_BURN);
        }
    }

    /**
     * 1.8.2 (FZ-137): the game hands out the crew before the fleet rules run, by what each ship needs with its logistics
     * hull mods on. A ship with Efficiency Overhaul got 80% of its crew that way and stayed understrength however much
     * crew the fleet had. So once those hull mods are off, the crew is handed out again, the way the game does it. The
     * game works out combat readiness from the crew after this.
     */
    private static void recrew(CampaignFleetAPI fleet, List<FleetMemberAPI> members) {
        List<FleetMemberAPI> ships = new ArrayList<>();
        for (FleetMemberAPI m : members) if (!m.isMothballed()) ships.add(m);
        float[] needed = new float[ships.size()];
        for (int i = 0; i < needed.length; i++) needed[i] = ships.get(i).getMinCrew();
        float[] given = crewShares(fleet.getCargo().getCrew(), needed);
        for (int i = 0; i < given.length; i++) ships.get(i).getCrewComposition().setCrew(given[i]);
    }

    /** What each ship gets of the crew aboard: all it needs, or the same share of it on every ship when there is too little. */
    public static float[] crewShares(float crew, float[] needed) {
        float total = 0f;
        for (float n : needed) total += n;
        float share = total <= 0f ? 0f : Math.min(1f, crew / total);
        float[] out = new float[needed.length];
        for (int i = 0; i < needed.length; i++) {
            out[i] = Math.min(crew, Math.round(needed[i] * share));
            crew -= out[i];
        }
        return out;
    }

    /**
     * 0.20.0 (FZ-34): Salvage Bays, as the Salvaging skill does it: a flat share on the fleet's salvage from derelicts
     * and debris (listed by name on the salvage screen) and on its battle salvage.
     */
    private static void salvage(CampaignFleetAPI fleet, float percent) {
        com.fs.starfarer.api.combat.MutableStat rest = fleet.getStats().getDynamic().getStat(Stats.SALVAGE_VALUE_MULT_FLEET_NOT_RARE);
        com.fs.starfarer.api.combat.MutableStat battle = fleet.getStats().getDynamic().getStat(Stats.BATTLE_SALVAGE_MULT_FLEET);
        rest.unmodify(SUPPORT);
        battle.unmodify(SUPPORT);
        if (percent > 0f) {
            rest.modifyFlat(SUPPORT, percent / 100f, "Salvage bays");
            battle.modifyFlat(SUPPORT, percent / 100f, "Salvage bays");
        }
    }

    /**
     * 0.28.0 (FZ-115, the author: "Sensor detection = 5 biggest ships OR frames"): the game adds up the profiles of a
     * fleet's 5 biggest ships. The frames join that list here: what they add over the ships alone goes on the ship with
     * the biggest profile, which always counts. Silent hulls (while Go Dark is on) and Swarm sentries (while the fleet
     * stands still) leave the frames out, so only the ships count. Returns what counts, for the Fleet page.
     */
    private static List<Flotilla.Profile> sensorProfile(List<FleetMemberAPI> members) {
        int most = Global.getSettings().getInt("maxSensorShips");
        List<Flotilla.Profile> ships = new ArrayList<>();
        List<FleetMemberAPI> of = new ArrayList<>();
        for (FleetMemberAPI m : members) {
            if (m.isFighterWing()) continue;
            ships.add(new Flotilla.Profile(m.getShipName(), m.getStats().getSensorProfile().getModifiedValue(), false));
            of.add(m);
        }
        int top = biggest(ships, of);
        // 1.14.0 (FZ-150): the most visible ship counts with Ilse Moravec's frame's profile, when that is smaller.
        float quiet = fromzero.captains.Captains.shipProfile(Frames.owned());
        if (top >= 0 && quiet >= 0f && quiet < ships.get(top).value) {
            MutableStat s = of.get(top).getStats().getSensorProfile();
            s.modifyFlat(MORAVEC, (quiet - s.getModifiedValue()) / mult(s), "Ilse Moravec");
            ships.set(top, new Flotilla.Profile(ships.get(top).name, quiet, false));
            top = biggest(ships, of);
        }
        boolean hidden = fromzero.research.Perks.silentNow() || fromzero.research.Perks.sentryNow();
        List<Flotilla.Profile> none = new ArrayList<>();
        List<Flotilla.Profile> seen = Flotilla.mostVisible(ships, hidden ? none : Flotilla.profiles(Frames.owned()), most);
        float extra = Flotilla.sum(seen) - Flotilla.sum(Flotilla.mostVisible(ships, none, most));
        if (extra > 0f && top >= 0) {
            MutableStat s = of.get(top).getStats().getSensorProfile();
            s.modifyFlat(FLOTILLA, extra / mult(s), "Frames");
        }
        return seen;
    }

    /** The ship with the biggest profile whose profile can be changed, or -1. */
    private static int biggest(List<Flotilla.Profile> ships, List<FleetMemberAPI> of) {
        int top = -1;
        for (int i = 0; i < ships.size(); i++) {
            if ((top < 0 || ships.get(i).value > ships.get(top).value) && mult(of.get(i).getStats().getSensorProfile()) > 0f) top = i;
        }
        return top;
    }

    /**
     * The frames' space, fuel use, sensor range and supplies on the carrier, counted in full. {@code cargo} is the
     * frames' cargo it carries (0.13.0: all of it, or only the shielded frames' when another ship takes the rest).
     */
    private static void addFrames(MutableShipStatsAPI s, Flotilla.Totals t, float cargo) {
        float fuelMult = mult(s.getFuelMod(), true);
        float crewMult = mult(s.getMaxCrewMod(), true);
        addCargo(s, cargo);
        if (t.fuel > 0 && fuelMult > 0) s.getFuelMod().modifyFlat(FLOTILLA, t.fuel / fuelMult, "Frames");
        if (t.crew > 0 && crewMult > 0) s.getMaxCrewMod().modifyFlat(FLOTILLA, t.crew / crewMult, "Frames");
        // The fleet adds up every ship's fuel use and supplies, so the carrier's share counts in full.
        float useMult = mult(s.getFuelUseMod(), true);
        if (t.fuelUse > 0 && useMult > 0) s.getFuelUseMod().modifyFlat(FLOTILLA, t.fuelUse / useMult, "Frames");
        float supplyMult = mult(s.getSuppliesPerMonth());
        if (t.supplies > 0 && supplyMult > 0) {
            s.getSuppliesPerMonth().modifyFlat(FLOTILLA, t.supplies / supplyMult, "Frames");
        }
        // 0.7.0: sensor range from modules (none has it yet). The fleet's range follows its best sensor strengths.
        float sensorMult = mult(s.getSensorStrength());
        if (t.sensor > 0 && sensorMult > 0) s.getSensorStrength().modifyFlat(FLOTILLA, t.sensor / sensorMult, "Frames");
    }

    /** 0.27.0: a civilian ship's own space off it as a flat amount, so what the frames add to it stays. */
    private static void takeOwn(StatBonus b, float own) {
        float k = mult(b, false);
        if (own > 0f && k > 0f) b.modifyFlat(ID, -own / k, "Civilian hull (From Zero)");
    }

    /** Frames' cargo as a flat bonus on a ship, counted in full. */
    private static void addCargo(MutableShipStatsAPI s, float cargo) {
        float cargoMult = mult(s.getCargoMod(), true);
        if (cargo > 0 && cargoMult > 0) s.getCargoMod().modifyFlat(FLOTILLA, cargo / cargoMult, "Frames");
    }

    /**
     * 0.13.0 (FZ-46): the ship that carries the frames' unshielded cargo while the leader ship carries the shielded:
     * the flagship, else any combat ship but the leader, or null. 0.21.0 (FZ-96): {@code leader} is the carrier, the
     * flagship or a combat ship when there is no leader ship.
     */
    private static FleetMemberAPI second(CampaignFleetAPI fleet, FleetMemberAPI leader) {
        FleetMemberAPI flag = fleet.getFlagship();
        if (flag != null && flag != leader && !flag.isFighterWing() && !isCivilian(flag) && !flag.isMothballed()) return flag;
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            if (m != leader && !m.isFighterWing() && !isCivilian(m) && !m.isMothballed()) return m;
        }
        return null;
    }

    /**
     * Drive bubble burn. 0.9.2 (FZ-61, the author: "thrust and weight as a multiple of one another ... 1000 thrust and 900
     * weight, then you essentially have +1 burn"): the base burn (0.11.1: 7 plus research), plus 1 for every 100 thrust over weight, minus
     * 1 for every 100 weight over thrust. Thrust comes from the frames' engines, weight from the frames and
     * their modules. 1.3.0 (FZ-81, the author: "make the weight stuff from engines vs weight count on top, and not disturb
     * the base burn"): every ship is set to the base burn, and the extra burn is a flat bonus on the whole fleet. The game
     * adds up (ships' burn + percent bonuses + flat bonuses) x multipliers, so Sustained Burn (+100%) doubles the base burn
     * only: base 6 and extra -1 is 6 x 2 - 1 = 11.
     */
    private static void bubble(CampaignFleetAPI fleet, List<FleetMemberAPI> members, Flotilla.Totals t) {
        Catalog c = Catalog.get();
        float slowest = Float.MAX_VALUE;
        String slowestName = null;
        List<FleetMemberAPI> ships = new ArrayList<>();
        for (FleetMemberAPI m : members) {
            if (m.isFighterWing() || m.getHullSpec() == null) continue;
            float burn = m.getStats().getMaxBurnLevel().getModifiedValue();
            if (burn <= 0f) continue;
            if (burn < slowest) {
                slowest = burn;
                slowestName = m.getShipName() + " (" + m.getHullSpec().getHullName() + ")";
            }
            ships.add(m);
        }
        // 0.24.0 (FZ-100, Phase holds): in hyperspace only the frames themselves weigh anything.
        float weight = t.weight;
        if (fromzero.research.Perks.phaseNow()) {
            weight = 0f;
            for (fromzero.frames.Frame f : Frames.owned()) weight += Flotilla.frameWeight(f);
        }
        // Kept for the Fleet page, which spells the sum out.
        lastFrameThrust = t.thrust;
        lastFrameWeight = weight;
        lastSlowest = slowest == Float.MAX_VALUE ? 0f : slowest;
        lastSlowestName = slowestName;
        StatBonus fleetBurn = fleet.getStats().getFleetwideMaxBurnMod();
        if (ships.isEmpty()) {
            lastBurn = -1f;
            fleetBurn.unmodify(EXTRA_BURN);
            return;
        }
        // 0.11.1 (FZ-61 Changes, the author: "have another row that would say base burn, and the second one would say ...
        // extra burn ... can you make the base burn 7"): base burn (frames.json baseBurn plus research such as Abyssal
        // drive) plus the extra burn from thrust over weight. Skills and other fleetwide effects come on top in the game.
        // 0.18.4 (FZ-81, "Ratio-based burn"): the extra burn is thrust divided by weight.
        float base = c.baseBurn + fromzero.research.Research.bonus("burn");
        lastBase = base;
        float cap = fromzero.Settings.burnCap(c.maxBurn);
        int extra = Flotilla.burnChange(t.thrust, weight, c.burnSteps, c.maxBurnLoss);
        float b = Flotilla.burn(base, t.thrust, weight, c.burnSteps, c.maxBurnLoss, cap);
        lastBurn = b;
        // 0.24.0 (FZ-100, Silent drive): Go Dark moves a fleet at half its ships' burn, so the ships get twice the
        // bubble's burn (extra burn too) while it is on and the fleet keeps the full burn, still slow-moving.
        boolean silent = fromzero.research.Perks.silentDriveNow();
        float ship = silent ? b * 2f : Math.max(1f, Math.min(cap, base));
        if (silent || extra == 0) fleetBurn.unmodify(EXTRA_BURN);
        else fleetBurn.modifyFlat(EXTRA_BURN, extra, extra > 0 ? "Frame engines" : "Frame weight");
        for (FleetMemberAPI m : ships) {
            MutableStat burn = m.getStats().getMaxBurnLevel();
            float k = mult(burn);
            if (k <= 0f) continue;
            float cur = burn.getModifiedValue();
            if (Math.abs(ship - cur) > 0.001f) burn.modifyFlat(BUBBLE, (ship - cur) / k, "Drive bubble");
        }
    }

    /**
     * 1.13.1 (FZ-146, the author: "Base burn is increased by sustained burn, and that +1 from skills etc is not"): the flat
     * bonuses on the fleet's burn that don't come from the frames, such as Navigation. They belong to the extra burn.
     */
    public static float otherBurn(StatBonus fleetBurn) {
        float sum = 0f;
        for (java.util.Map.Entry<String, MutableStat.StatMod> e : fleetBurn.getFlatBonuses().entrySet()) {
            if (!EXTRA_BURN.equals(e.getKey())) sum += e.getValue().getValue();
        }
        return sum;
    }

    /**
     * The factor a flat bonus on this stat is scaled by: the product of its multipliers (percent bonuses never scale a
     * flat bonus). With {@code keepSkills}, the multipliers listed in frames.json keepMults are left out, so they scale
     * the frames' share too.
     */
    private static float mult(StatBonus b, boolean keepSkills) {
        float m = 1f;
        for (java.util.Map.Entry<String, MutableStat.StatMod> e : b.getMultBonuses().entrySet()) {
            if (keepSkills && kept(e.getKey())) continue;
            m *= e.getValue().getValue();
        }
        return m;
    }

    private static float mult(MutableStat s) {
        float m = 1f;
        for (MutableStat.StatMod mod : s.getMultMods().values()) m *= mod.getValue();
        return m;
    }

    private static boolean kept(String modId) {
        if (modId == null) return false;
        for (String k : Catalog.get().keepMults) if (modId.startsWith(k)) return true;
        return false;
    }

    /**
     * The leader ship carries the frames' space (the game only adds up the space of ships, a fleet has none of its own);
     * while it is gone, the flagship does, or any combat ship, and a civilian one only when there is no other (0.27.0,
     * FZ-112: it loses its own space, not the frames'). 0.21.0 (FZ-96): with the leader ship turned
     * off in LunaLib, a leader ship left in the fleet is a ship like any other. 0.25.1 (FZ-103): never a mothballed
     * ship while there is another: the game counts no cargo, fuel or crew space on one.
     */
    public static FleetMemberAPI carrier(CampaignFleetAPI fleet) {
        List<FleetMemberAPI> all = new ArrayList<>();
        List<FleetMemberAPI> mothballed = new ArrayList<>();
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            if (!m.isFighterWing()) (m.isMothballed() ? mothballed : all).add(m);
        }
        if (Settings.shipHalf()) for (FleetMemberAPI m : all) if (Leader.isLeader(m)) return m;
        FleetMemberAPI flag = fleet.getFlagship();
        if (flag != null && all.contains(flag) && !isCivilian(flag)) return flag;
        for (FleetMemberAPI m : all) if (!isCivilian(m)) return m;
        if (!all.isEmpty()) return all.get(0);
        return mothballed.isEmpty() ? null : mothballed.get(0);
    }

    private static boolean isCivilian(FleetMemberAPI m) {
        ShipHullSpecAPI h = m.getHullSpec();
        return h != null && h.getHints().contains(ShipHullSpecAPI.ShipTypeHints.CIVILIAN);
    }

    /**
     * 1.9.0 (FZ-139, the author: "I thought only the "extra space" are removed, like extra berthing, extra storage"): takes
     * back the cargo, fuel and crew space a logistics hull mod gave the ship, and its burn, since the fleet's burn comes
     * from the frames. One that gave space also gives back what it cost for it (more supplies, crew or fuel, a bigger
     * sensor profile). Everything else it does stays as in the base game.
     */
    public static void stripSpace(MutableShipStatsAPI s, String id) {
        s.getMaxBurnLevel().unmodify(id);
        boolean gave = false;
        for (StatBonus b : new StatBonus[] {s.getCargoMod(), s.getFuelMod(), s.getMaxCrewMod()}) gave |= side(b, id) > 0;
        if (!gave) return;
        s.getCargoMod().unmodify(id);
        s.getFuelMod().unmodify(id);
        s.getMaxCrewMod().unmodify(id);
        if (side(s.getMinCrewMod(), id) > 0) s.getMinCrewMod().unmodify(id);
        if (side(s.getFuelUseMod(), id) > 0) s.getFuelUseMod().unmodify(id);
        if (side(s.getSuppliesPerMonth(), id) > 0) s.getSuppliesPerMonth().unmodify(id);
        if (side(s.getSensorProfile(), id) > 0) s.getSensorProfile().unmodify(id);
    }

    /** Above 0 when the hull mod raises the stat, below 0 when it lowers it, 0 when it leaves it alone. */
    private static int side(StatBonus b, String id) {
        return side(b.getFlatBonus(id), b.getPercentBonus(id), b.getMultBonus(id));
    }

    private static int side(MutableStat s, String id) {
        return side(s.getFlatStatMod(id), s.getPercentStatMod(id), s.getMultStatMod(id));
    }

    private static int side(MutableStat.StatMod flat, MutableStat.StatMod percent, MutableStat.StatMod mult) {
        float v = (flat == null ? 0f : Math.signum(flat.getValue())) + (percent == null ? 0f : Math.signum(percent.getValue()))
                + (mult == null ? 0f : Math.signum(mult.getValue() - 1f));
        return (int) Math.signum(v);
    }

    /** Takes back everything a hull mod in frames.json logisticsMods (salvage and tow gear) did to the ship outside combat. */
    private static void strip(MutableShipStatsAPI s, String id) {
        s.getCargoMod().unmodify(id);
        s.getFuelMod().unmodify(id);
        s.getMaxCrewMod().unmodify(id);
        s.getMinCrewMod().unmodify(id);
        s.getFuelUseMod().unmodify(id);
        s.getSuppliesPerMonth().unmodify(id);
        s.getMaxBurnLevel().unmodify(id);
        s.getSensorStrength().unmodify(id);
        s.getSensorProfile().unmodify(id);
        s.getBaseCRRecoveryRatePercentPerDay().unmodify(id);
        s.getRepairRatePercentPerDay().unmodify(id);
        s.getDynamic().getMod(Stats.SALVAGE_VALUE_MULT_MOD).unmodify(id);
        s.getDynamic().getMod(Stats.getSurveyCostReductionId(Commodities.HEAVY_MACHINERY)).unmodify(id);
        s.getDynamic().getMod(Stats.getSurveyCostReductionId(Commodities.SUPPLIES)).unmodify(id);
        s.getDynamic().getMod(Stats.FIGHTER_PILOTS_RECOVERED_MOD).unmodify(id);
        s.getDynamic().getStat(Stats.CORONA_EFFECT_MULT).unmodify(id);
    }
}
