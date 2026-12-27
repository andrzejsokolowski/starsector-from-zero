package fromzero;

import java.awt.Color;
import java.util.Random;

import com.fs.starfarer.api.BaseModPlugin;
import com.fs.starfarer.api.Global;

import fromzero.cabin.CabinDefs;
import fromzero.cabin.CabinWatch;
import fromzero.flotilla.Crew;
import fromzero.flotilla.Modules;
import fromzero.flotilla.Workshop;
import fromzero.frames.Catalog;
import fromzero.shop.Merchants;
import fromzero.ui.FromZeroPage;
import fromzero.yard.Yards;
import oddiszcommons.furniture.Furniture;
import oddiszcommons.manage.Manage;

/** Entry point. Every system hangs on the save state and the clock set up here. */
public class FromZeroModPlugin extends BaseModPlugin {

    public static final String MOD_ID = "from_zero";
    /** Nomad Flotilla's mod id: the two mods do the same job and cannot run together (FZ-24). */
    public static final String NOMAD_FLOTILLA = "nomadic_fleet";

    @Override
    public void onApplicationLoad() throws Exception {
        if (Global.getSettings().getModManager().isModEnabled(NOMAD_FLOTILLA)) {
            throw new RuntimeException("From Zero and Nomad Flotilla cannot be used together. Turn one of them off"
                    + " in the launcher's mod list.");
        }
        try {
            Catalog.set(Catalog.parse(Global.getSettings().getMergedJSON(Catalog.FRAMES_PATH),
                    Global.getSettings().getMergedJSON(Catalog.TRAITS_PATH)));
            Modules.set(Modules.parse(Global.getSettings().getMergedJSON(Modules.PATH),
                    Catalog.get().models.keySet()));
            fromzero.yard.Foremen.parse(Global.getSettings().getMergedJSON(fromzero.yard.Foremen.PATH));
            CabinDefs.set(CabinDefs.parse(Global.getSettings().getMergedJSON(CabinDefs.JSON),
                    Global.getSettings().getMergedSpreadsheetDataForMod("id", CabinDefs.CSV, MOD_ID)));
            // 0.10.0 (FZ-36): the research tree.
            fromzero.research.ResearchDefs.set(fromzero.research.ResearchDefs.parse(
                    Global.getSettings().getMergedJSON(fromzero.research.ResearchDefs.PATH),
                    Catalog.get().models.keySet(), Modules.get().types.keySet()));
            // 0.12.0 (FZ-67): the Omega core and its research only with Omega Core Everywhere.
            fromzero.research.ResearchDefs.get().keepMods(id -> Global.getSettings().getModManager().isModEnabled(id));
            Modules.get().cores.removeIf(c -> c.mod != null && !Global.getSettings().getModManager().isModEnabled(c.mod));
            // 0.26.0 (FZ-108): the Colonial Research Lab Module only with Vaults of Knowledge.
            Modules.get().keepMods(id -> Global.getSettings().getModManager().isModEnabled(id));
            // 0.11.0 (FZ-28): frame captains.
            fromzero.captains.CaptainDefs.set(fromzero.captains.CaptainDefs.parse(
                    Global.getSettings().getMergedJSON(fromzero.captains.CaptainDefs.PATH),
                    Catalog.get().properties.keySet(), Modules.get().families.keySet()));
            // 0.13.0 (FZ-46, FZ-64): frame fittings and captains' decisions.
            fromzero.flotilla.Upgrades.set(fromzero.flotilla.Upgrades.parse(
                    Global.getSettings().getMergedJSON(fromzero.flotilla.Upgrades.FITTINGS_PATH),
                    Global.getSettings().getMergedJSON(fromzero.flotilla.Upgrades.DECISIONS_PATH),
                    Modules.get().families.keySet()));
            // 0.21.0 (FZ-40, FZ-41): the leader ship's upgrade line; every hull on it must exist.
            fromzero.leader.Ladder.set(fromzero.leader.Ladder.parse(
                    Global.getSettings().getMergedJSON(fromzero.leader.Ladder.PATH)));
            for (fromzero.leader.Ladder.Step step : fromzero.leader.Ladder.get().steps) {
                if (Global.getSettings().getHullSpec(step.hullId) == null) {
                    throw new RuntimeException("leader.json: no hull " + step.hullId);
                }
            }
            fromzero.leader.Ladder.addTriadShields();
        } catch (Exception e) {
            throw new RuntimeException("From Zero: a file in data/config/from_zero is broken: " + e.getMessage(), e);
        }
        addPage();
        // 0.9.0 (FZ-47): furniture tooltips say what each piece does in the captain's cabin.
        Furniture.addPlace(MOD_ID + "_cabin", CabinWatch.PLACE);
        Clock.onDay(DAILY);
        // 0.21.0 (FZ-96): payroll, captains' pay and the stores only while frames and logistics are on. The cabin's month
        // end checks the ship half itself (Cabin.working).
        Clock.onTick(() -> {
            if (Settings.logisticsHalf()) Crew.economyTick();
        });
        Clock.onTick(() -> {
            if (Settings.logisticsHalf()) fromzero.captains.Captains.economyTick();
        });
        Clock.onTick(() -> {
            if (Settings.logisticsHalf()) fromzero.flotilla.ColonialLabs.economyTick();
        });
        // 0.11.0 (FZ-25): the frames' stores: people and production every economy tick, Trading Posts each month.
        Clock.onTick(() -> {
            if (Settings.logisticsHalf()) fromzero.flotilla.Stores.economyTick();
        });
        Clock.onMonth(() -> {
            if (Settings.logisticsHalf()) fromzero.flotilla.Stores.monthly();
        });
        // 0.24.0 (FZ-100, Grown modules): modules on frames age a month.
        Clock.onMonth(() -> {
            if (Settings.logisticsHalf()) fromzero.research.Perks.monthly();
        });
        // 0.28.0 (FZ-106): the Coral opens more cells.
        Clock.onMonth(() -> {
            if (Settings.logisticsHalf()) fromzero.frames.Uniques.monthly();
        });
        Clock.onMonth(CabinWatch.MONTHLY);
        // 0.13.0 (FZ-46): fittings show their hull mod's icon.
        for (fromzero.flotilla.Upgrades.Fitting ft : fromzero.flotilla.Upgrades.get().fittings.values()) {
            if (ft.hullmod == null) continue;
            try {
                Global.getSettings().loadTexture(Global.getSettings().getHullModSpec(ft.hullmod).getSpriteName());
            } catch (Exception e) {
                Global.getLogger(FromZeroModPlugin.class).warn("From Zero: no icon for fitting " + ft.id, e);
            }
        }
        // 0.5.0 (FZ-44): the game's own icons on the From Zero pages; some are only loaded by the screens that use them.
        for (String icon : GAME_ICONS) {
            try {
                Global.getSettings().loadTexture(icon);
            } catch (Exception e) {
                Global.getLogger(FromZeroModPlugin.class).warn("From Zero: no icon " + icon, e);
            }
        }
    }

    private static void addPage() {
        Manage.addPage(MOD_ID, FromZeroPage.TAB_NAME, new Color(200, 170, 80), new FromZeroPage());
    }

    private static final String[] GAME_ICONS = {
            "graphics/ui/icons/fleettab/cargo_24x16.png",
            "graphics/ui/icons/fleettab/fuel_24x16.png",
            "graphics/ui/icons/fleettab/personnel_24x16.png",
            "graphics/ui/icons/fleettab/supplies_24x16.png",
            "graphics/icons/campaign/sensor_profile.png",
            "graphics/icons/abilities/travel_drive.png",
            "graphics/ui/icons/fleettab/supplies16x.png",
            "graphics/icons/campaign/sensor_strength.png",
            "graphics/icons/hullsys/burn_drive.png"};

    /** 0.28.0 (FZ-106): the Boomerang's system, before the game makes the random stars around it. */
    @Override
    public void onNewGame() {
        fromzero.frames.Hideouts.outback();
    }

    @Override
    public void onGameLoad(boolean newGame) {
        // 0.21.0 (FZ-96): the two halves are read once per load. A half that is off does nothing and is hidden; nothing is
        // taken out of the save, so it carries on when it is turned on again.
        Settings.readHalves();
        boolean ship = Settings.shipHalf();
        boolean logistics = Settings.logisticsHalf();
        State state = State.get();
        // 1.7.2 (FZ-134): no captain has an E anymore.
        fromzero.captains.Captains.settle(state.captains());
        fromzero.captains.Captains.settle(state.captainsForHire());
        Clock.install();
        Leader.install();
        Feats.install();
        fromzero.frames.Fragments.clear();
        fromzero.research.Perks.clear();
        fromzero.production.Production.clear();
        fromzero.flotilla.Extraction.clear();
        fromzero.flotilla.RareFinds.clear();
        RuleWatch.clear();
        fromzero.flotilla.ColonialLabs.clear();
        if (logistics) {
            Merchants.update(new Random());
            fromzero.yard.Foremen.place(new Random());
            if (newGame) fromzero.yard.Foremen.carryIn();
            Workshop.tidy();
            Workshop.giveStart();
            // 1.2.0 (FZ-125): the merchants' first modules, now that the first blueprints are known.
            Merchants.update(new Random());
            // 0.26.0 (FZ-105): the derelict frames adrift in the Sector.
            fromzero.frames.Derelicts.place(new Random());
            // 0.28.0 (FZ-106): and the unique ones, under guard.
            fromzero.frames.Uniques.place(new Random());
        }
        // Frame merchants and foremen leave the comm directories while the half is off, and come back with it.
        Merchants.setHidden(!logistics);
        fromzero.yard.Foremen.setHidden(!logistics);
        CabinWatch.install();
        // Both halves off: no From Zero tab on the Manage screen (added back when a half is on again).
        if (!ship && !logistics) Manage.removePage(MOD_ID);
        else if (!Manage.hasPage(MOD_ID)) addPage();
        // The fleet rules follow the halves at once (with frames and logistics off, the base game's numbers come back).
        Workshop.refreshFleet();
    }

    @Override
    public void beforeGameSave() {
        fromzero.flotilla.ColonialLabs.beforeSave();
    }

    private static final Clock.Daily DAILY = () -> {
        if (Settings.shipHalf()) Leader.snapshot();
        Feats.scan();
        // 1.10.0 (FZ-140): From Zero's achievements.
        Milestones.scan();
        // 0.21.0 (FZ-96): everything below is the frames and logistics half.
        if (!Settings.logisticsHalf()) return;
        Merchants.update(new Random());
        fromzero.yard.Foremen.place(new Random());
        Yards.daily();
        Workshop.daily();
        // 0.18.0 (FZ-82): Nanoforges work the Production queue.
        fromzero.production.Production.daily();
        fromzero.research.Research.daily();
        // 0.28.0 (FZ-106): the Coral's system and the bounties on the unique frames' guards.
        fromzero.frames.Uniques.daily();
        fromzero.captains.Captains.daily();
        fromzero.captains.Headhunters.daily();
        // 0.12.0 (FZ-27): mutinies while stability is at 0.
        fromzero.flotilla.Mutiny.daily();
        // 1.13.0 (FZ-145): goods above their maximum go to the cargo hold, before mining needs the room.
        fromzero.flotilla.Stores.spill();
        // 0.17.0 (FZ-32, FZ-75): mining and suction near the fleet.
        fromzero.flotilla.Extraction.daily();
        // 0.24.0 (FZ-100, Swarm couriers): Trading Posts sell weekly at the nearest market in range.
        fromzero.research.Perks.daily();
    };
}
