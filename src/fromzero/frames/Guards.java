package fromzero.frames;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignEventListener;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CargoStackAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.FleetEncounterContextPlugin.DataForEncounterSide;
import com.fs.starfarer.api.campaign.FleetEncounterContextPlugin.FleetMemberData;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.combat.BattleCreationContext;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.FleetEncounterContext;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl.FIDConfig;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl.FIDDelegate;
import com.fs.starfarer.api.impl.campaign.fleets.FleetFactoryV3;
import com.fs.starfarer.api.impl.campaign.fleets.FleetParamsV3;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Drops;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.FleetTypes;
import com.fs.starfarer.api.impl.campaign.ids.Items;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.ids.Stats;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.procgen.SalvageEntityGenDataSpec.DropData;
import com.fs.starfarer.api.impl.campaign.rulecmd.DwellerCMD;
import com.fs.starfarer.api.impl.campaign.rulecmd.DwellerCMD.DwellerStrength;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.FleetAdvanceScript;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.SalvageEntity;
import com.fs.starfarer.api.impl.combat.dweller.DwellerFIDConfig;
import com.fs.starfarer.api.impl.combat.threat.DisposableThreatFleetManager;
import com.fs.starfarer.api.impl.combat.threat.DisposableThreatFleetManager.FabricatorEscortStrength;
import com.fs.starfarer.api.impl.combat.threat.ThreatFIDConfig;
import com.fs.starfarer.api.loading.VariantSource;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import com.fs.starfarer.api.util.Misc;

/**
 * 0.28.0 (FZ-106): what guards a unique frame, and the fight, run from the frame's own dialog the way the base game runs the
 * defenses of its stations and derelicts.
 */
public final class Guards {

    public static final String PIRATES = "pirates";
    public static final String DOMAIN = "domain";
    public static final String REMNANT = "remnant";
    public static final String THREAT = "threat";
    public static final String SHROUDED = "shrouded";
    public static final String OMEGA = "omega";

    public static final Set<String> KINDS = new HashSet<>(Arrays.asList(PIRATES, DOMAIN, REMNANT, THREAT, SHROUDED, OMEGA));

    /** The guards in the entity's memory, kept for some days after a fight they came out of. */
    private static final String FLEET = "$fz_guards";
    private static final float KEEP_DAYS = 10f;
    /** On a fleet that waits in the frame's system for good ({@link #post}). */
    private static final String POSTED = "$fz_posted";

    private Guards() {
    }

    /** "Guarded by ...". */
    public static String name(String kind) {
        switch (kind) {
            case PIRATES: return "pirates";
            case DOMAIN: return "Domain drones";
            case REMNANT: return "Remnant ships";
            case THREAT: return "Threat ships";
            case SHROUDED: return "the Shrouded";
            case OMEGA: return "Omega ships";
            default: return kind;
        }
    }

    public static boolean beaten(SectorEntityToken entity) {
        return entity.getMemoryWithoutUpdate().getBoolean(Uniques.BEATEN);
    }

    /** The guards of this frame, made when the player first comes near. */
    public static CampaignFleetAPI at(SectorEntityToken entity, String kind) {
        MemoryAPI memory = entity.getMemoryWithoutUpdate();
        // Not getFleet: a save keeps the fleet's id, and right after loading only getEntity turns it back into the fleet.
        SectorEntityToken there = memory.getEntity(FLEET);
        CampaignFleetAPI fleet = there instanceof CampaignFleetAPI ? (CampaignFleetAPI) there : null;
        if (fleet != null && !fleet.isEmpty()) return fleet;
        fleet = make(kind, Misc.getRandom(Misc.getSalvageSeed(entity), 21));
        memory.set(FLEET, fleet, KEEP_DAYS);
        return fleet;
    }

    /**
     * Guards that are a real fleet in the frame's system, so a bounty can be put on them (MagicBounty finds them by {@code key}
     * in their memory). Hidden, as the base game hides the fleet of a colony's battlestation: they are met at the frame.
     */
    static CampaignFleetAPI post(SectorEntityToken entity, SectorEntityToken around, String kind, String key, Random random) {
        CampaignFleetAPI fleet = make(kind, random);
        entity.getContainingLocation().addEntity(fleet);
        fleet.setLocation(around.getLocation().x, around.getLocation().y);
        fleet.setHidden(true);
        fleet.setDoNotAdvanceAI(true);
        fleet.addAssignment(FleetAssignment.ORBIT_PASSIVE, around, 1000000f);
        fleet.getMemoryWithoutUpdate().set(key, true);
        fleet.getMemoryWithoutUpdate().set(POSTED, true);
        fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_NO_SHIP_RECOVERY, true);
        entity.getMemoryWithoutUpdate().set(FLEET, fleet);
        return fleet;
    }

    // ---- The fleets ----

    static CampaignFleetAPI make(String kind, Random random) {
        CampaignFleetAPI fleet;
        switch (kind) {
            case DOMAIN:
                fleet = patrol(Factions.DERELICT, 60f, random);
                fleet.getFleetData().addFleetMember("guardian_Standard");
                break;
            case REMNANT:
                fleet = patrol(Factions.REMNANTS, 200f, random);
                // Two hundred points nearly always bring a Radiant; a few more tries make it sure.
                for (int i = 0; i < 12 && !has(fleet, "radiant"); i++) fleet = patrol(Factions.REMNANTS, 200f, random);
                break;
            case THREAT:
                fleet = DisposableThreatFleetManager.createThreatFleet(2, 0, 0, FabricatorEscortStrength.HIGH, random);
                break;
            case SHROUDED:
                fleet = DwellerCMD.createDwellerFleet(DwellerStrength.EXTREME, random);
                break;
            case OMEGA:
                fleet = omega(random);
                break;
            default:
                fleet = patrol(Factions.PIRATES, 60f, random);
        }
        // Other mods read a beaten fleet's name: with an empty one JaydeeProficiencies crashes after the battle.
        if (fleet.getFullName().trim().isEmpty()) fleet.setName("Guards");
        fleet.getFleetData().sort();
        fleet.getFleetData().setSyncNeeded();
        fleet.getFleetData().syncIfNeeded();
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            m.getRepairTracker().setCR(m.getRepairTracker().getMaxCR());
        }
        return fleet;
    }

    private static boolean has(CampaignFleetAPI fleet, String hull) {
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            if (hull.equals(m.getHullSpec().getBaseHullId())) return true;
        }
        return false;
    }

    private static CampaignFleetAPI patrol(String faction, float points, Random random) {
        FleetParamsV3 p = new FleetParamsV3(null, faction, 1f, FleetTypes.PATROL_LARGE, points, 0f, 0f, 0f, 0f, 0f, 0f);
        p.random = random;
        CampaignFleetAPI fleet = FleetFactoryV3.createFleet(p);
        fleet.inflateIfNeeded();
        return fleet;
    }

    /**
     * Three Tesseracts, each with an Omega core. With Jaydee Piracy one of them is a Penrose (the author: "if jaydeepiracy is
     * installed, you can switch the encounter to 1 penrose and 2 tesseracts to make it way harder").
     */
    private static CampaignFleetAPI omega(Random random) {
        CampaignFleetAPI fleet = Global.getFactory().createEmptyFleet(Factions.OMEGA, "Omega Guards", true);
        List<String> variants = new ArrayList<>(Arrays.asList("tesseract_Attack", "tesseract_Attack2", "tesseract_Strike",
                "tesseract_Disruptor"));
        boolean penrose = Global.getSettings().getModManager().isModEnabled("jaydeepiracy")
                && Global.getSettings().doesVariantExist(PENROSE);
        for (int i = 0; i < 3; i++) {
            String variant = i == 0 && penrose ? PENROSE : variants.remove(random.nextInt(variants.size()));
            FleetMemberAPI m = fleet.getFleetData().addFleetMember(variant);
            PersonAPI core = Misc.getAICoreOfficerPlugin(Commodities.OMEGA_CORE).createPerson(Commodities.OMEGA_CORE,
                    Factions.OMEGA, random);
            m.setCaptain(core);
            if (i == 0) fleet.setCommander(core);
            ShipVariantAPI v = m.getVariant().clone();
            v.setSource(VariantSource.REFIT);
            v.addTag(Tags.SHIP_LIMITED_TOOLTIP);
            v.addTag(Tags.VARIANT_CONSISTENT_WEAPON_DROPS);
            m.setVariant(v, false, false);
        }
        return fleet;
    }

    private static final String PENROSE = "jdp_penrose_Omega";

    // ---- The fight ----

    /** Opens the encounter with the guards; {@code won} runs in the frame's own dialog once they are all beaten. */
    public static void fight(InteractionDialogAPI dialog, SectorEntityToken entity, String kind, Runnable won) {
        CampaignFleetAPI guards = at(entity, kind);
        boolean posted = guards.getMemoryWithoutUpdate().getBoolean(POSTED);
        FIDConfig config = new FIDConfig();
        config.leaveAlwaysAvailable = true;
        config.showCommLinkOption = false;
        config.showEngageText = false;
        config.showFleetAttitude = false;
        config.showTransponderStatus = false;
        config.showWarningDialogWhenNotHostile = false;
        config.alwaysAttackVsAttack = true;
        config.impactsAllyReputation = false;
        config.impactsEnemyReputation = false;
        config.pullInAllies = false;
        config.pullInEnemies = false;
        config.pullInStations = false;
        config.lootCredits = PIRATES.equals(kind);
        config.firstTimeEngageOptionText = "Engage the guards";
        config.afterFirstTimeEngageOptionText = "Re-engage the guards";
        config.noSalvageLeaveOptionText = "Continue";
        config.dismissOnLeave = false;
        config.printXPToDialog = true;
        config.salvageRandom = Misc.getRandom(Misc.getSalvageSeed(entity), 75);
        FleetInteractionDialogPluginImpl plugin = new FleetInteractionDialogPluginImpl(config);
        InteractionDialogPlugin before = dialog.getPlugin();
        // The Threat and the Shrouded keep the base game's own battle setup (and the Threat its loot).
        FIDDelegate game = THREAT.equals(kind) ? new ThreatFIDConfig().createConfig().delegate
                : SHROUDED.equals(kind) ? new DwellerFIDConfig().createConfig().delegate : null;
        if (SHROUDED.equals(kind)) {
            for (String key : new String[] {"$encounteredDweller", "$encounteredMonster", "$encounteredWeird"}) {
                Global.getSector().getPlayerMemoryWithoutUpdate().set(key, true);
            }
        }
        config.delegate = new FIDDelegate() {
            @Override
            public void battleContextCreated(InteractionDialogAPI d, BattleCreationContext bcc) {
                if (game != null) {
                    game.battleContextCreated(d, bcc);
                    return;
                }
                bcc.aiRetreatAllowed = false;
                bcc.objectivesAllowed = false;
                bcc.enemyDeployAll = true;
            }

            @Override
            public void postPlayerSalvageGeneration(InteractionDialogAPI d, FleetEncounterContext context, CargoAPI salvage) {
                if (game != null) game.postPlayerSalvageGeneration(d, context, salvage);
                loot(kind, context, salvage, config.salvageRandom);
            }

            @Override
            public void notifyLeave(InteractionDialogAPI d) {
                if (!posted) {
                    guards.getMemoryWithoutUpdate().clear();
                    guards.clearAssignments();
                    guards.deflate();
                }
                d.setPlugin(before);
                d.setInteractionTarget(entity);
                FleetEncounterContext context = plugin.getContext() instanceof FleetEncounterContext
                        ? (FleetEncounterContext) plugin.getContext() : null;
                if (context != null && context.didPlayerWinEncounterOutright()) {
                    entity.removeScriptsOfClass(FleetAdvanceScript.class);
                    entity.getMemoryWithoutUpdate().unset(FLEET);
                    entity.getMemoryWithoutUpdate().set(Uniques.BEATEN, true);
                    if (posted) guards.despawn(CampaignEventListener.FleetDespawnReason.DESTROYED_BY_BATTLE, null);
                    won.run();
                    return;
                }
                if (posted) {
                    d.dismiss();
                    return;
                }
                // Those that are left keep their losses for some days.
                if (context != null && context.isEngagedInHostilities() && !entity.hasScriptOfClass(FleetAdvanceScript.class)) {
                    guards.setDoNotAdvanceAI(true);
                    guards.setContainingLocation(entity.getContainingLocation());
                    guards.setLocation(1000000f, 1000000f);
                    entity.addScript(new FleetAdvanceScript(guards));
                }
                entity.getMemoryWithoutUpdate().expire(FLEET, KEEP_DAYS);
                d.dismiss();
            }
        };
        dialog.setInteractionTarget(guards);
        dialog.setPlugin(plugin);
        plugin.init(dialog);
    }

    /** What the base game's own guards leave: AI cores, Omega weapons, Shrouded Substrate. */
    private static void loot(String kind, FleetEncounterContext context, CargoAPI salvage, Random random) {
        DataForEncounterSide winner = context.getWinnerData();
        if (winner == null) return;
        float share = context.computePlayerContribFraction();
        List<DropData> drops = new ArrayList<>();
        float least = 0f;
        float most = 0f;
        for (FleetMemberData data : winner.getEnemyCasualties()) {
            FleetMemberAPI m = data.getMember();
            if (m == null) continue;
            if (OMEGA.equals(kind)) {
                // At least one of each weapon the Tesseracts carried, as at a Coronal Hypershunt.
                for (String slot : m.getVariant().getNonBuiltInWeaponSlots()) {
                    String weapon = m.getVariant().getWeaponId(slot);
                    if (weapon == null || salvage.getNumWeapons(weapon) > 0) continue;
                    WeaponSpecAPI spec = Global.getSettings().getWeaponSpec(weapon);
                    if (!spec.hasTag(Tags.NO_DROP)) salvage.addWeapons(weapon, 1);
                }
            }
            if ((OMEGA.equals(kind) || DOMAIN.equals(kind)) && random.nextFloat() < share) {
                DropData drop = new DropData();
                drop.value = -1;
                drop.chances = m.isCapital() ? 2 : 1;
                drop.group = m.isCapital() || m.isCruiser() ? Drops.AI_CORES3 : m.isDestroyer() ? Drops.AI_CORES2 : Drops.AI_CORES1;
                drops.add(drop);
            }
            if (SHROUDED.equals(kind) && m.getHullSpec().hasTag(Tags.DWELLER)) {
                float[] n = Misc.getFloatArray("substrate_" + m.getHullSpec().getHullId());
                if (n == null) n = Misc.getFloatArray("substrate_" + m.getHullSpec().getHullSize().name());
                if (n == null) continue;
                least += n[0];
                most += n[1];
            }
        }
        if (SHROUDED.equals(kind)) {
            float mult = Misc.isExtended() ? Global.getSettings().getFloat("ext_substrateDropFraction") : 1f;
            int substrate = Math.round((least + (most - least) * random.nextFloat()) * mult);
            if (substrate > 0) {
                salvage.addItems(CargoAPI.CargoItemType.SPECIAL, new SpecialItemData(Items.SHROUDED_SUBSTRATE, null), substrate);
            }
        }
        if (drops.isEmpty()) return;
        float mult = Global.getSector().getPlayerFleet().getStats().getDynamic().getValue(Stats.BATTLE_SALVAGE_MULT_FLEET)
                + context.getSalvageValueModPlayerShips();
        CargoAPI extra = SalvageEntity.generateSalvage(random, mult, 1f, 1f, 1f, new ArrayList<DropData>(), drops);
        for (CargoStackAPI stack : extra.getStacksCopy()) salvage.addFromStack(stack);
    }
}
