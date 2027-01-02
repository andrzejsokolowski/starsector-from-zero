# From Zero

These instructions apply to this repository, including when it is opened without the parent mod workspace.
The workspace `AGENTS.md` one folder up still governs releases, packaging, Git identity and communication.

## Venolio

Tasks, history and test lists: the **From Zero board** in the author's Venolio app (space Local files,
page Starsector mods), database `3fb76713-6f74-43da-b623-a72e4d541dc4`. Ticket ids start with FZ and are
written at the start of each ticket title. Update the board during the work. The Venolio tools
(`mcp__venolio__*`) are deferred: load them with ToolSearch first.

- **Design:** Claude Information page "From Zero: design" (decisions with dates, a Superseded list of
  rejected ideas, open points). Read it before changing how the mod plays.
- **Build plan:** Claude Information page "From Zero: build plan". Each ticket has a Version (the release
  that ships it) and a Wave (order inside a release: tickets with the same release and wave can be built
  at the same time). Blocked by and Blocking say what waits on what. Blocking is filled by hand (two way
  relations need a Venolio server), so update both sides when adding a dependency.
- **Engine notes:** Claude Information page "Game API: upgrading one ship (hull swaps, private hull
  copies, part sprites, modules)".

## What it is

One mod with two halves that share one upgrade system and one tab on the OddiszCommons Manage (Y)
screen: the leader ship (the combat ship the player starts with and flies, upgraded from tier 0) and the
flotilla (civilian frames that exist only as artwork in the tab). id `from_zero`, package `fromzero`,
staging folder `FromZero`, plain Java 17. Needs LunaLib and OddiszCommons (by id and name only).

Do not copy code from Nomad Flotilla or Project Arondight (GPL 3). Their behaviour is written up on the
Claude Information pages. Saves from 1.0.0 on must keep loading; no migrations for older ones.

## Build

`./gradlew releaseZip` compiles against the game (`starsectorPath` in gradle.properties), LunaLib and
`../OddiszCommons/jars/OddiszCommons.jar` (build OddiszCommons first), runs the checks and writes
`FromZero.zip`.

Checks: `checkNoForbiddenApis` (no java.io or reflection anywhere in the jar), `checkRuntime` (on the
game's own Java: the save state survives an XStream round trip, the clock's day number), 
`checkVersionMetadata`, `checkReleaseFiles` (BOM, art paths, LunaLib), and for a release `checkChangelog`.

## Layout

- `State` - everything the mod remembers, in sector persistent data `from_zero_state`. It is in the
  save: keep field names, new fields must work when an older save loads them as 0, false or null.
- `Clock` - transient, added on every load: `Clock.onDay` and `Clock.onMonth` hooks (month end comes
  from the economy month-end tick).
- `data/hulls/fz_leader_t0.ship` - the tier 0 leader ship, hull name Zero, sprite
  `graphics/ships/from_zero/fz_leader_t0.png` (Gemini, cut and fitted by `art-source/leader_t0/fit_hull.py`,
  art-source is gitignored). Every leader hull id starts with `fz_leader_`.
- `Leader` - given once per campaign on the first game load (`State.leaderGiven`), a daily copy of its
  variant and name (`State.leaderSnapshot`), where it is (fleet, storage, gone), Bring it back (docked at a
  market with a spaceport or station, fee = the hull at base value, at least 1,000; 0.25.1). As a
  `ColonyInteractionListener` it takes a sold leader ship off the market so only one ever exists (storage
  keeps it).
- `hullmods/LeaderCore` - hidden hull mod `fz_leader` built into every leader hull: always recoverable (as
  Reinforced Bulkheads), 0% max CR on all of them when a fleet holds more than one.
- `ui/FromZeroPage` - the From Zero tab on the OddiszCommons Manage screen (`Manage.addPage` in the mod plugin),
  with the pages Fleet, Frames, Modules, Crew, Foremen (0.6.0), Leader and Quarters (0.9.0). `ui/Canvas` is a trimmed copy of Landlordsector's: it draws and
  hit-tests its own buttons, types a line (`startTyping`), and a page that throws shows an error line instead of
  ending the game. `ui/FrameCard` draws the frame sheet and requirement lists for every screen.

0.2.0 (frames):

- `req/` - the shared requirement lists (FZ-4): `Requirements.parse` reads JSON lists (credits, commodity,
  item, storyPoints, feat, flag, level, anyOf groups of kinds that take nothing), `met`, `lines`, `pay` (all or
  nothing), `refund`. `Player` is what they read; `GamePlayer` is the real one (fleet cargo), the runtime check
  has a fake one. Bonus XP for story points: `bonusXP.fz_upgrade` in data/config/settings.json.
- `Feats` - counts in `State.feats` (FZ-5): star systems visited (`getLastPlayerVisitTimestamp() != 0`, never
  `isEnteredByPlayer`), planets surveyed (SurveyPlanetListener), battles won (reportBattleFinished), ships
  destroyed and by kind (reportPlayerEngagement: Remnant capitals, Threat, Omega, Tesseract, Dwellers).
- `frames/Catalog` reads data/config/from_zero/frames.json (properties, grade multipliers, tiers with buy and
  order requirements, models, shop, yard and improvement numbers) and frame_traits.json; a broken file stops
  the game at startup with the reason. Grades F to S+ are indexes 0 to 7. `Frame` (in the save) is an owned
  frame: model, name, traits, improvement steps. `Frames` adds, names, sells, scraps and rolls traits.
- `shop/Merchants` - frame merchants (`$fz_frameMerchant`, post `fz_frame_merchant`) on every market of size
  4+ with a spaceport, not yours; listings rolled every 60 days, top tier by market size. Foremen
  (`$fz_foreman`, post `fz_foreman`) on markets with a heavyindustry-tagged industry hire out crews (prices in
  frames.json). rules.csv `fz_*`, rule commands `FZ_OpenFrameShop`, `FZ_ForemanOptions`, `FZ_HireCrew`.
  `ui/FrameShop` is the merchant's screen.
- `yard/Yards` - orders at your colonies with Heavy Industry (tier 3, every tier with Orbital Works or a
  nanoforge) and improvements; `Job` (in the save) keeps what was paid so a job not started can be cancelled
  for everything back. The first `crews` jobs in `State.jobs` work one day a day (`Yards.daily` on the clock).
- Frame pictures: settings.json graphics category `fz_frames`, files in graphics/from_zero/frames, made with
  Gemini from `art-source/frames` (`make_ref_sheet.py`, `process_frames.py`). `checkFrameArt` (release only)
  fails while any picture in an `fz_` graphics category is missing or borrowed from the base game.

0.3.0 (the flotilla):

- `flotilla/Modules` reads data/config/from_zero/modules.json: families (effect cargo, fuel, crew or housing),
  module types (weight, crew units for 100%, amount, crew-days of work, cost list), synergies (scope set, frame
  or fleet), housing per capacity, salary share, removal refund and the starting flotilla. `Module` (in a
  `Frame`'s `modules`) and `Build` (in `State.builds`) are in the save.
- `flotilla/Flotilla` is plain math (checked by RuntimeCheck): capacity, used weight, housing (capacity / 8
  plus Quarters), strength = assigned / crew, synergies, totals, fill, days left.
- `flotilla/Crew`: embark (units of `Settings.crewUnit()` people from cargo, within housing), disembark (spare
  only), salary (game crew salary x share) added per economy tick under Fleet as "Embarked crew payroll"
  (`custom` = MonthlyReport.CREW, no mod class in the saved report).
- `flotilla/Workshop`: builds (start needs a dock and room; spare crew does one crew-day each a day on the
  first build), cancel (before any work, full refund), remove (needs a dock, 25% of the credits back), assign,
  fill, the starting flotilla (`State.flotillaGiven`), `refreshFleet` (forces a fleet sync).
- `hullmods/FleetRules` (hidden hull mod `fz_fleet_rules`, on no ship): the game calls `onFleetSync` of every
  hull mod class after each ship's stats are rebuilt and before cargo, fuel and crew space are summed
  (decompiled `FleetData.syncIfNeeded`). For the player's fleet it takes the space and burn of the Logistics hull mods
  (read by UI tag) off campaign stats and everything `repair_gantry` does (1.9.0, before that everything both did), multiplies civilian cargo and fuel by 0 (crew space down to
  min crew, salvage bonus 0) and combat cargo and fuel by 0.5, and adds the flotilla's space as flat bonuses on
  the leader ship (else flagship, else any combat ship), divided by the stat's multipliers so it counts in full.
- `Settings` reads LunaLib (data/config/LunaSettings.csv): `fz_crewUnit`, `fz_civilianOff`, `fz_combatHalf`,
  `fz_logisticsModsOff`.
- `FromZeroModPlugin` refuses to start next to Nomad Flotilla (`nomadic_fleet`).
- `ui/ModuleViews`: the Crew page. Module pictures: graphics category `fz_modules`, graphics/from_zero/modules.

0.4.0 (the grid, the author's notes after 0.3.0 on FZ-11, FZ-13, FZ-15, FZ-18, FZ-19, FZ-20, FZ-44, FZ-45):

- `frames/Layout` - each model's grid in frames.json `grid`: `cell` and `bays` (x, y, cols, rows, optional
  `mask`), positions in pixels of the picture drawn 384 tall (`Layout.REF_HEIGHT`), so the picture files can be
  any size (640 tall from `art-source/frames/process_frames.py`). Grades are Weight, Fuel efficiency, Stealth;
  Capacity and Comfort are gone. `Frame.weight`, `fuelUse`, `profile` use frames.json `weightMult`, `useMult`,
  `fuelPerWeight`, `profilePerWeight`.
- Module shapes in modules.json `shape` (rows of # and .), every one its own mirror image, so there is no mirror
  button. `Modules.Type.cells(rot)` turns them clockwise. `Module` keeps `bay`, `x`, `y`, `rot`; `State.stock` holds
  built modules on no frame (Your modules). `flotilla/Grid` is the placement math (fits, at, touching, firstFit,
  valid). Synergy scopes: `set`, `touch` (family touching N of another family in the same bay), `fleet`.
  `Workshop.place` / `toStock` / `emptyFrame` (a sold frame's modules go to the stock) / `tidy` (on load, a module
  that no longer fits goes to the stock). Housing: cells / `cellsPerHousing`.
- `FleetRules` adds the flotilla's fuel use (fuel use mod) and sensor profile on the carrier ship.
- `ui/Canvas` hooks: `onPress` / `onRelease` (left and right), `onMouse`, `onKey`, `drawUnder` / `drawOver` (every
  frame), `hoverKey` / `hoverTip` (tooltips for things under the mouse), `drawSprite` (turned, tinted), held
  Backspace. `ui/GridView` draws a frame's picture, cells and modules at one cell size per page
  (`pageCell`: the biggest size every owned frame fits at). `ui/ModuleBoard` is the Modules page (drag and drop,
  turning, crew clicks, Build cards). `FrameCard` draws the grade badges (graphics category `fz_grades`, made by
  `tools/make_ui_art.py` with Landlordsector's grade colors) and costs as cargo icons (`costIcons`). The blue crew
  icon (`fz_ui` crew) is the game's crew02.png repainted by the same script.
- Module art: `art-source/modules/process_shapes.py` cuts a Gemini picture (green background) to the shape's cells,
  96 px a cell; prompts in `art-source/modules/shape_prompts.json`.

0.5.0 (the author's second round of notes on FZ-4, FZ-11 to FZ-20, FZ-23, FZ-30, FZ-44, FZ-45; new FZ-49 to FZ-52):

- Pages: Fleet (`ui/FleetView`), Frames (Your frames, and Order frames: the old Yard), Modules, Crew, Leader. Player text
  says "fleet" or "frames", never "flotilla" (too close to Nomad Flotilla); class names keep "Flotilla".
- Frame pictures were repainted by Gemini with square holds (masters `art-source/frames/<id>_master.png`, the 0.4.0 ones
  `_master_v1.png`). `Layout.Bay` has its own cell width and height (`cw`, `ch` or `cell` in frames.json), measured on the
  picture, because Gemini paints each hold's squares at a slightly different size. `GridView` draws one frame as large as
  its box allows (`k` = pixels per unit), each bay at its own cell size; Show hull / Show placement toggles the empty cells.
- `ModuleBoard`: tabs Your modules / Build / Queue; Build has categories (modules.json `categories`, a commodity icon each),
  a search line (the Canvas typing line, filtered on every key), pages of tiles and a detail card. Drops use
  `Workshop.placeOver` (what is under goes to the stock). No frame arrows: the Frames page's Modules button opens it.
- Module fabricators (FZ-50): family effect `fabricate`, `builds` small or medium; each fabricator on a frame works one
  build with its own crew (`Build.fab`), `Workshop.takeWaiting` hands out waiting builds. `State.blueprints` (modules) and
  `State.frameBlueprints` (frames, from frames.json `yard.startBlueprints`). Only fabricators need crew.
- Yards: no crews; each colony works its first order (`Yards.working`); `yard.bonus` by industry id (orbitalworks every
  grade +1, AoTD `triheavy` +1 and two good traits) goes into the new frame's `steps` and traits. Foremen, crews,
  improvements and scrap value are gone (State keeps `crews` and `foremen` so older saves load).
- Grades: Weight is a number (no badge); badges for fuel, stealth and the new maintenance (frames.json
  `suppliesPerWeight`), each with its per-weight number. Supplies go on the carrier's `getSuppliesPerMonth`.
- Drive bubble burn (FZ-30, `fz_bubbleBurn`): in `FleetRules.bubble`, push = ship mass (frames.json `fleet.shipMass` by hull
  size) x burn (x `tugMult` for `tugMods`) plus each frame's tier weight x `frameThrust`; mass = ships plus frame weights;
  burn = push / mass, capped at the fastest ship; every ship gets a flat `fz_bubble` mod divided by its burn multipliers.
- FZ-52 fixes from a read of the game and his mods: flats are divided by multipliers only (percent bonuses never scale a
  flat), `keepMults` (Bulk Transport and the like) are not divided out, Logistics+ tagged and listed hull mods are
  stripped, the civilian crew flat is divided by the crew multipliers.
- Console Commands (optional): `data/console/commands.csv`, classes in `fromzero.console`, compiled against
  `lw_Console.jar` (compileOnly).
- UI icons: the game's fleet-tab cargo, fuel, personnel and supplies icons, sensor profile, travel drive; loaded in
  `onApplicationLoad` (`GAME_ICONS`). `graphics/from_zero/ui/weight.png` is drawn by `tools/make_ui_art.py`.

0.6.0 (FZ-54, the author approved all 13 proposed foremen, then moved Lucky Fen to Fikenhild and Ada Kessler off Sol
Renewed's Mars, an uncolonized world):

- `yard/Foremen` copies Landlordsector's headhunters (`Finders`): data/config/from_zero/foremen.json (markets by id, then
  by name; one whose market is not in the game does not appear), people in their market's comm directory
  (`$fz_isForeman`, `$fz_foremanId`, post `fz_foreman`), rules.csv `fz_foreman_*`, `FZ_ForemanOptions` / `FZ_HireForeman`.
  `State.foremanStates` (id, person, market, hired).
- Orders: `Job.foreman` (null = the colony's yard); `Yards.queueKey` lets each foreman and each colony yard work one order
  at a time. `orderCost(model, foreman)`, `orderDays`, `steps(yardBonus, foreman)`, `foremanTraits`; a module bonus goes
  to Your modules. Order frames has Built by (`FromZeroPage.orderForeman`); the Foremen page lists cards
  (`buildForemen`, `foremanCard`).
- Portraits: Gemini, `tools/make_portraits.py` (256x256 into graphics/from_zero/portraits, masters in art-source),
  settings.json graphics `fz_foreman_portraits` keyed by foreman id.
- Old Ione (`ngpCarry`): hiring her writes saves/common `from_zero/foremen_carry.json`; `Foremen.carryIn` on a new game
  hires her again when New Game Plus - Renewed (`ngp_renewed`) is on.
- Tested in the harness with NGP; screenshots go on the ticket (the author's rule since 2026-12-13).

0.7.0 (the author's third round of notes, on FZ-11, FZ-12, FZ-15, FZ-17, FZ-18, FZ-19, FZ-23, FZ-30, FZ-44, FZ-45,
FZ-50, FZ-54; new FZ-55):

- Grades: frames.json grades are mostly F to D (B at most), five properties: weight, fuel, stealth, maintenance and the
  new `engines`. Maintenance is the frame's own supplies a month: the tier's `supplies` x `useMult[grade]`
  (`Frame.supplies(model, grade)`); modules and weight add none. Engines: tier weight x `fleet.frameThrust` x
  `engineMult[grade]` (`Frame.thrust`). Traits Tuned / Worn shift Engines.
- The Crate: bay 0 is the one cell behind the cockpit, bay 1 the 4x3 hold (13 cells). Picture from a layout sketch
  (`art-source/frames/crate_master.png`, the old one `_v05`). The Longhaul was repainted without its tanks: Gemini painted
  11 rows, so its grid is 3x11.
- Specializations (FZ-55): modules.json `specializations` by category, `specializationMinModules`;
  `Flotilla.specialization(frame)`, `specBonus`, `workRate` (a fabricator's crew-days a day). The `set` scope stays in the
  code, unused. Synergies have `flat` (Living decks on Quarters: +1 housed); `ModuleBoard.synergiesOf` lists only the
  synergies that lift a module.
- Modules page: `FrameCard.badges` and `specializationLine` on the right, no fleet block; hover tooltips list synergies
  only while Shift is held (`hoverKey` carries the Shift state); R is always this page's key (never Refit). Your modules
  are packed per category on a grid of fixed cells (`pack`: the lowest bottom over every turn), outlined so neighbours
  stay apart. `GridView.drawWork`: a working fabricator's progress bar.
- Icons: `FrameCard.statLine` draws an icon tinted in the campaign panel's color (`tint`), `Canvas.picture(..., tint)`.
  Supplies is the panel's `supplies16x.png`, sensor range `sensor_strength.png`. Order: supplies, fuel use, cargo, crew,
  fuel, sensor range, profile. A `sensor` module effect exists (no module has it) and goes on the carrier's sensor
  strength.
- Crew page (`ModuleViews`): three meters (Embarked, Free crew, Room left); idle and empty icons use
  `fz_ui crew_white` (a gray crew from `tools/make_ui_art.py`) so the tint is a clear color.
- Module art scale (FZ-19): every module prompt gets the Small Berthing as a scale reference and the rules in
  `art-source/modules/shape_prompts.json` `scale` (one section is a 10 m deck block, windows a tenth of it, no domes,
  plants or tiny people); check new art on one sheet with a frame at the same pixels per cell.
- Foremen are on vanilla markets only (the author: no The Everything Shop or Gladiator Society markets).

0.8.0 (the author's fourth round, on FZ-11, FZ-12, FZ-13, FZ-18, FZ-30, FZ-49, FZ-55; new FZ-57 after Kaysaar's look at the
screens and his forum guide "Custom UI Guide: Necessary Basics"):

- Look (FZ-57): `Canvas.palette()` reads the player's colors on every rebuild: buttons filled with `Misc.getDarkPlayerColor()`,
  edged and captioned in `getBasePlayerColor()`, toggles lit towards it, top corners cut like CutStyle.TOP; panels near black
  edged in the dark player color; tooltips black edged in the base color. `section()` is the game's own
  `addSectionHeading` (a TooltipMakerAPI element); `panelBox()` puts a dark panel behind a column. Buttons stay self-drawn
  (game buttons in custom panels can miss clicks).
- Tooltip lines starting `{i:path}` (`Canvas.iconLine`) show that icon in front.
- Set bonuses (FZ-55): modules.json `specializations[].levels`, `specializationSlack` (10% of the frame's cells, rounded up,
  may be other kinds); `Flotilla.Spec` (spec, level = 1 + size rank of the biggest module of the kind); sizes small, medium,
  large. Fleet synergies may name a `specialization` (Tank farm, Convoy: 3 such frames).
- Fleet page: `FleetRules` keeps the bubble's parts (`lastShipThrust`, `lastShipWeight`, `lastFrameThrust`,
  `lastFrameWeight`, `lastFastest`); the burn tooltip lists every fleetwide burn effect (`getFleetwideMaxBurnMod`), and the
  worst one shows in red under Burn. Vanilla `overcap_speed_penalty` (over capacity) is x0: the likely cause of his Burn 0.
- Frames page sorting (`frameSort`, `sortBest`); the Raft's picture lost two truss bands (`art-source/frames/raft_cut.png`).

0.9.0 (FZ-47, FZ-48: the Captain's Quarters remake on furniture shared through OddiszCommons 1.3.0, which this needs):

- Shared furniture: OddiszCommons `oddiszcommons.furniture.Furniture` (piece list, storage, places) and
  `FurnitureItemPlugin`. From Zero's 30 pieces are `fz_` rows in data/campaign/special_items.csv (that plugin) and in
  data/config/oddisz_commons/furniture.csv (kind). `FromZeroModPlugin` registers the cabin as a place
  (`CabinWatch.PLACE`), so every piece's tooltip says what it does in the cabin.
- `cabin/CabinDefs`: data/config/from_zero/cabin.csv (id, rarity, when, effect, amount, arg, effect2...; only rows
  with a rarity drop; the 20 `lls_` rows give Landlordsector's pieces cabin effects once that mod moves its furniture
  to the shared storage) and cabin.json (slots by leader tier, finds, occasion numbers). Effect kinds by scope (fleet,
  every ship, leader ship, month, dock, battle) and occasions (fleet: hyperspace, dark, slow, burn, no_market,
  low_supplies, docked; battle: opening, outnumbered, peak_out, vented); a broken row stops the game at startup.
- `cabin/Cabin`: slots (`State.cabin`, "" for empty, `Leader.tier()`), place / remove / tidy; works only with the
  leader ship in the fleet. `cabin/CabinEffects`: fleet stats (twice a second from `CabinWatch`), every-ship stats in
  `FleetRules.apply` (the fleet syncs again when the set changes), leader stats in `LeaderCore` (always-on at stat
  build, battle ones in `advanceInCombat`; time flow slows the battle for the player as Temporal Shell does).
  `cabin/CabinWatch`: month end (yields, officer and player XP, one message), docking (contacts and faction
  relationship with cooldowns in `State.dockGains`, `State.lastUndock`), won battles (leader CR back), market stock
  (open market, every `marketDays`, only through the trade screen's cargo update) and loot (salvage and battles, never
  Omega, Threat, Dwellers or story fleets).
- `ui/CabinBoard` is the Quarters page (7th tab, tabs 124 px): cabin picture (graphics/from_zero/cabin/cabin.jpg,
  Gemini), slots, effect lines, the storage on the right. Click a stored piece: first empty slot; drag onto a slot (a
  piece there goes back); drag a slot to the storage or right-click it: back to the storage.
- Icons: Gemini sheets of 6 on magenta, with Landlordsector's furniture icons as the style reference, cut by
  `tools/cut_furniture.py` into graphics/icons/cargo/from_zero (80x80) and art-source/furniture (256 px masters, the
  sheets and the cabin master).

0.9.1 (FZ-47 Changes, the author: "The effects are random. I like'd captains' quarters effects. But you can also make
them weaker first, and with research from From zero, they can become stronger. Match captains quarter's power level as
tier 3."):

- 50 own pieces, 5 per kind, each with the Captain's Quarters effect of its kind at its number (cabin.csv columns id,
  rarity, when, effect, amount, cap, arg, effect2...). Rarity adds exceptional (salvage and battles only). Mamick's
  piece names are not used.
- Power (other numbers since 1.6.0, see there): cabin.json `power` by furniture tier (`State.cabinTier`, 0 reads as 1): 50%, 75%,
  100% (tier 3 = Captain's Quarters), 125%, 150%. `Effect.powered` scales amounts; caps (credits, crew) never; contact
  limit and command points round up; d-mods below 1 are a chance.
- New scopes: CAPTAIN (contact limit, command points on the player's stats), MARKET (tariff refunds from
  `PlayerMarketTransaction` line tariffs, a monthly cap per piece in `State.tariffBack`, 60% of a tariff at most),
  BATTLE (crew back: crew before the battle dialog minus after, the campaign is paused in it; leader CR back the same
  way), RAID (marines back from `MarketCMD.TempData.marinesLost`), RECOVERY (`ShipRecoveryListener`: d-mods off, always
  leaving one; cargo once per `recoveryCargoDays`). Relationship takes contacts:N, trade/military/underworld:N (person
  tags) or faction:N. Leader effects may have a fleet occasion (Go Dark): they are set at fleet sync.
- Landlordsector's 20 pieces (kinds seat, appliance and the rest) have cabin effects from the same set. Landlordsector
  2.9.0 is on the shared storage, so they work in the cabin; home effects for From Zero's pieces are Landlordsector's
  work.

0.9.2 (the author's notes after 0.9.1 on FZ-47 and FZ-14; new FZ-60 to FZ-63):

- Burn (FZ-61, the author: "1000 thrust and 900 weight ... +1 burn ... 1500 thrust and 900 weight ... +6"): base burn =
  the slowest ship's burn + trunc((thrust - weight) / `fleet.burnStep`), 1 to `fleet.maxBurn`
  (`Flotilla.burnChange` / `burn`). Thrust = frame engines (tier weight x `frameThrust` x engineMult) + every ship's
  `fleet.tugThrust` by hull size. Weights in frames.json and modules.json are x10 (fuel and profile per weight /10).
  `FleetRules` keeps `lastSlowest`, `lastSlowestName`, `lastTugLines`; the Fleet page's Burn, Thrust and Weight lines
  list the parts.
- Prices (FZ-14): about x2.7 a tier (Raft 25,000 to Cradle 1,700,000), `traitPriceStep` 0.15.
- Traits (FZ-60): 20 in frame_traits.json, half good. Besides `grades` a trait may have `families` (module family id to
  a share, applied in `Flotilla.traitBonus` through `effect` and `workRate`) or `housing` (in `frameHousing`).
  `Trait.touches()` keeps two traits off the same thing. Icons: graphics category `fz_trait_icons` keyed by trait id,
  graphics/from_zero/traits (128 px), cut from Gemini sheets by `tools/cut_icons.py` (gap lines found as flat rows and
  columns), Landlordsector's trait icons as the style reference. `FrameCard.traitIcon` draws icon, green or red line,
  hover line; the merchant's list shows icons only.
- Cabin (FZ-47 Changes 2): cabin.json `spots` by furniture kind ({x, y, height} as fractions of the picture);
  `CabinBoard.drawRoom` draws each placed piece's picture at its kind's next spot, back to front, under the slots.
  Slots start at 3 (`State.cabinExtraSlots` for research). `openingSeconds` 150.
- Frame art: `tools/clean_islands.py` takes loose specks off frame pictures; `tools/recut_smooth.py` re-cuts a master
  with an opening (the Spindle).

0.10.0 (FZ-36 to FZ-39, research; the author: "let's work on that next", FZ-56's seven calls taken as recommended):

- data/config/from_zero/research.json: rings (gates: `feat` as a requirement, `studies` of an item or a `weaponTag`,
  `points`), branches, nodes (points, cost, needs in the same or an earlier ring, effects: `frames`, `blueprints`,
  `cabinTier`, `cabinSlots`, `bonus` + `amount`). `research/ResearchDefs` parses it (broken file stops the game).
- `research/Research`: `bonus(stat)` (thrust, tug, crewPay, profile, supplies, modules, research, fabricate,
  orderWeight, burn; read live where each stat is computed), the queue (`State.researchQueue`, `ResearchJob` in the
  save), `daily` on the clock (labs' points to the first entry), `cancel` (all back before any progress), `finish`
  (effects and a message), rings (`ringOpen`: the ring before open, feat met, study done in `State.studied`).
  `Research.testDone` stands in for the save in the runtime check.
- Modules: family `lab` (effect `research`, category Research), Small Lab (start blueprint), Medium Lab, Medium
  Fabricator; medium modules come from nodes. Lab synergies Quiet decks, Shaking floor, Shared archive; set bonus
  Laboratory. A module card with 3+ synergies lists their names with the lines on hover.
- `ui/ResearchBoard`: the Research tab (eighth, tabs now 116 px): queue and next ring left, grid of rings x branches in
  the middle (paged by ring when narrow), node card right. The Fleet page has a Research section.
- Art: Gemini with the Small Berthing (and for the Medium Fabricator the Small Fabricator) attached, cut by
  `art-source/modules/process_shapes.py`; masters `art-source/modules/*_master.jpg`.

0.11.0 (FZ-25 stores, FZ-28 captains, FZ-65 Landlordsector headhunters; the author's designs of 2026-12-14):

- Captains (`captains/`): captains.json (grades F to S with gradeWeights, skills Piloting / Operations / Charisma with
  per-grade `steps` on a frame property, `work` on worked modules, `stability`; traits rolled 0 to 3 by traitCounts,
  good by goodChance, never two on one thing; pay = payBase x payGrowth ^ score, fee = feeMonths of it). `Captain` in
  the save (person, three grades, traits, frameId), `Captains` (roll every refreshDays, hire while docked, assign,
  dismiss, pay in the monthly report, `gradeShift` into `Frame.grade`, `moduleBonus` into `Flotilla.traitBonus`,
  `crRecovery` in `FleetRules`). Captains page `ui/CaptainBoard`.
- Landlordsector headhunters (FZ-65): compileOnly ../Landlordsector/jars/Landlordsector.jar; only
  `compat/LandlordsectorHunters` names its classes (`Finders.hired()`, `FinderDefs.Def`), loaded only while
  landlordsector is on (`captains/Headhunters` checks and catches). A search costs their search fee and days
  (`State.captainSearches`); the captain is rolled with goodBonus = (1 - goodChance) x (1 - badTraits), the `best` ones
  with no bad traits and each grade the better of two rolls. Landlordsector itself is not changed.
- Stores (`flotilla/Stores`): one pool (`State.stores`), room from family effect `stores`; min / max per good
  (`State.stockMin` / `stockMax`); people use modules.json `stores.people` (12 : 4 : 1) every economy tick; module
  `uses` / `makes` / `tools` (production engine; short inputs or tools give a matching share; supplies to the fleet's
  cargo and fuel to its tanks only as far as there is room). Docked (`CabinWatch.reportPlayerOpenedMarket` calls
  `Stores.docked`): below the minimum bought if the market has the good (the open market's cargo is empty until its
  trade screen opens), above the maximum sold by Trading Posts (effect `trade`, a month's capacity in
  `State.soldThisMonth`, reset monthly) at `sellShare` of the market's price. Stability (display only, his call): base 5
  + captains' average Charisma - shortStability per short good. Stores page `ui/StoresBoard`.
- Start: modules.json `start.moreFrames` (a Raft with Trading Post and Small Stores), `stores.startStock` /
  `startMin`. New categories: Trade (Trading Post). Module shapes are unique per category (RuntimeCheck).
- Ten tabs at 102 px. Fixed: a module card's effect line for new effects fell through to "Room for N embarked crew".
  A new module effect needs its own line and icon in `ModuleBoard`.

0.11.1 (the author's notes after playing 0.11.0, on FZ-25, FZ-37, FZ-61; new FZ-66):

- Burn: base burn = frames.json `fleet.baseBurn` (7) + research `burn`; `Flotilla.burn(base, ...)`; `FleetRules.lastBase`.
  The slowest ship no longer counts. Fleet page rows Base burn (plus the fleetwide flat bonuses such as skills, which the
  game adds on top), Extra burn (thrust over weight), Burn (what the fleet moves at).
- Research: `Research.ringKnown` (the first `BASIC_RINGS` = 3, open rings, or LunaLib `fz_researchHidden` off). Other
  rings show "???" and research.json `hint`; a hidden next ring shows its hint and a Study button only for items you
  have. The grid keeps nodes at least 24 px and scrolls by lines (`firstLine`, wheel, ^ v) when they do not fit.
- Stores page: min and max are typed (Canvas typing line, key `st_type:min:<good>`, Enter keeps it), + and - by 10, Ctrl
  1, Shift 100; Trend column.
- Module colors: `tools/tint_module.py` tints a cut picture's light gray plates (after `process_shapes.py`): Trading
  Post D9A01C 0.7 value 0.85, labs 6E3FA8 0.75 value 0.56. Quarters are blue and Berthing white from their own art.
- Frame names: `Frames.madeName` tries 30 ship names for one of at most 28 characters, else cuts at a word.

0.12.0 (FZ-29 production modules, FZ-67 AI cores, FZ-27 stability effects, FZ-68; the author's answers of 2026-12-14):

- Production: modules.json category `production`, one family per kind (effect `produce`), five modules with `uses` / `makes`
  / `tools`, set bonus Works, synergies Fresh air, Hot metal, Fumes. Hydroponics is a start blueprint; research nodes
  m_refine, m_light (low tech), m_forge, m_crack (midline). `ModuleBoard.goodsList` / `produceLines` for cards and
  tooltips; production module cards are tight at 1280x720 (Synergies on one line when none, Weight and Crew on one line,
  crew-days on the cost row). Art: Gemini (module chat, text prompts "same style as your earlier module pictures"), cut by
  process_shapes.py, floors tinted by tools/tint_module.py for light_industry, supply_forge, refinery.
- AI cores: modules.json `cores` (uses, makes, research multipliers, optional `mod`); `Module.core` in the save;
  `flotilla/Cores` (allowed by a finished node whose effect names the core, cycle through what is in cargo, old core back
  to cargo); research effect `core`, node `mod` (`ResearchDefs.keepMods` and `Modules.cores.removeIf` at startup drop
  the Omega core and its node without omega_core_everywhere). `Flotilla.coreUses` / `coreMakes` / `coreResearch`.
  Modules page right panel "AI cores"; `GridView.drawCore` (not on small pictures).
- Stability: `Stores.work(stability)` = 1 + stabilityStep x (stability - base), into `Stores.run(..., work)` and
  `Research.pointsPerDay()`. `flotilla/Mutiny`: `State.stabilityZeroDays`, chance chancePerDay x days (max maxChance), kills
  crewLost of the embarked crew (spare first), after frameAfterDays a frameChance to wreck a random frame with its modules.
- Stores page: supplies and fuel rows "to fleet" without limits; "Production and research N%" and the mutiny risk.
- Fleet page cards: a name wider than the card takes two lines (`FleetView.nameWidth`, `SettingsAPI.computeStringWidth`).

0.13.0 (FZ-46 frame fittings, FZ-64 captains' decisions; the author: "Yes, both", 2026-12-15):

- `flotilla/Upgrades`: data/config/from_zero/fittings.json and decisions.json, one `Effect` kind for both (stats shares on
  weight, fuelUse, profile, supplies, thrust; modules, worked, families; stability; goods a month; fuel as a share of the
  tier's weight; noWreck; shielded). Plain math first (`share`, `moduleBonus`, `fuelSpace`, `stability`, `goods`), then the
  game side (fit / remove while docked, take / lift with a `lockDays` lock from `Frame.decisionTaken`). `Frame.fittings`,
  `decisions`, `decisionTaken` are in the save.
- Where it goes in: `Flotilla.frameWeight` / `fuelUse` / `profile` / `supplies` / `thrust` multiply by (1 + share),
  `traitBonus` adds `moduleBonus`, totals add fitting fuel and `shieldedCargo`; `Stores.needs` adds decisions' goods to
  people's needs (a shortage then costs stability as usual), `Stores.stability()` adds `Stores.decisions()`; `Mutiny.roll`
  never wrecks a noWreck frame.
- Fitting slots by tier (fittings.json `slots`), costs x `costGrowth` per tier above 1, `removeRefund` of the credits back.
  Decisions by the captain's Charisma grade (decisions.json `slots`): only the first that many work. A fitting a research
  node names (effect `fittings`) needs that node (`Research.fittingAllowed`); three are in the Fleet branch.
- Shielded Cargo Holds: cargo scans count a ship's whole cargo as shielded when it has the hidden base game hull mod
  `shielded_holds` (`Misc.getShieldedCargoFraction`). `FleetRules` puts the shielded frames' cargo on the leader ship and
  the rest on the flagship or another combat ship, and sets `shieldOnLeader`; `Upgrades.watchShield` (CabinWatch, twice a
  second) adds or removes the hull mod on the leader's variant. Only while the leader ship is in the fleet (0.21.0: see
  below, the carrier now).
- UI: `ui/UpgradeBoard` on the Frames page: Fittings and Decisions sections on the sheet, Add a fitting / Take a decision
  show the choices where the frame picture is (two or three columns). Fitting icons are the base game hull mods' sprites
  (loaded in `onApplicationLoad`).
- Test windows: the game scales its UI so a 1920x1080 window lays out at 1371x771 (scale 1.4); a 2688x1512 window does the
  same at scale 1.95. The decisions list is sized to fit that height.

0.14.0 (FZ-26 commerce upgrades, FZ-31 drive bubble classes; the author: "No-art option instead", 2026-12-15):

- `frames/Bubble`: frames.json `bubble` (startTier, classes with maxTier and a cost list, each with an anyOf 3 of 5 group of
  feats and level). `State.bubbleClass` (0 reads as 1). `Bubble.cannotHold(model)` is checked in `Merchants.buy`, the
  merchant's Buy button (`FrameShop`) and `Yards.cannotOrder`; owned frames are never taken away. `cannotUpgrade` / `upgrade`
  (docked). Fleet page: the class line with Upgrade in the Drive bubble section, the upgrade card in place of the frames
  (`FleetView.bubbleOpen`, `FleetView.act`).
- Trade research: research.json branch `trade`, nodes t_contacts, t_bulk (low), t_brokers, t_customs (mid), t_network
  (high); research bonus stats `tradeCap` (Flotilla.totals trade), `buyTariff` (`Stores.buyTariffMult`), `sellShare`
  (`Stores.sellShare`, added to modules.json sellShare). Selling stays below hauling the goods yourself.
- Trade log: `flotilla/TradeEntry` in `State.tradeLog`, newest first, `Stores.LOG_SIZE` 12, written by `Stores.docked`;
  the Stores page lists as many as fit (date as "Mar 3").

0.15.0 (the author's 14 notes after 0.14.0: FZ-31 Changes, new FZ-69 to FZ-73; OddiszCommons 1.4.0 has the Manage music):

- Drive bubble: frames.json `bubble.startTier` 1, steps to tiers II to V (`Bubble`); `Catalog.roman` writes tiers I to X
  everywhere. The Fleet page's right column is the bubble panel (`FleetView.bubblePanel`, `BUBBLE_W`), always shown;
  the frames sit between. Tiers VI to X come with the very large frames (FZ-73).
- Synergies: only `touch` synergies in modules.json (the author: "Synergies should be same frame only"); `desc` is one
  plain sentence and `ModuleBoard.synergyLine` writes the name in green (red when bad), a colon, the sentence.
- Modules page: `mframe_prev` / `mframe_next` at the foot of the stats panel (the 0.5.0 rule "no frame arrows" is gone).
- `Frames.withoutPrefix` takes the faction's ship prefix (ISS) off new names. `FleetView.capacityLines`: each module's
  share with its base and bonus. `FrameCard.specTip(frame, spec)` names the frame's cells and the cells other kinds may take.
- Console: FZAddCaptain [grade], FZChangeGrade <property|all> <grade> (the frame from `FromZeroPage.selectedFrameId()`),
  FZResearchAll (every node, every ring's study and feats); FZEmbark removed.

0.16.0 (FZ-72, the author: "I need large modules, large module fabricator, XL module fabricator, XL modules, more module types
later on in the research tree"; split on 2026-12-16, "Split it": XL in 0.16.1, FZ-74):

- Sizes: `Modules.sizeRank` small 0 to xl 3 (-1 for anything else, refused at startup), `sizeName` ("XL"). A fabricator builds
  up to its `builds` size and the fabricator one size up (`Modules.fabricatorBuilds`, used by `Workshop`); `buildsLine` writes
  the card line and names the next fabricator only when it exists. The Your modules packing grid is never narrower than
  the widest module.
- Ten large modules in modules.json (the production ones keep their family: Large Refinery is `refinery`), five nodes
  (m_largefab, m_largehold, m_largedeck mid; m_largelab, m_heavyworks high). The XL entries (6 modules, 4 nodes, 6 art keys)
  wait in `art-source/modules/fz74_xl_data.json`; the XL Hauler and XL Fuel Tank pictures in `art-source/modules/cut`.
- Art: Gemini free tier, text-only prompts in the module chat (`art-source/modules/fz72_prompts.json`), six pictures per
  usage window (gemini.google.com/usage shows the reset). Cut by `process_shapes.py`; labs tinted 6E3FA8 0.75 value 0.56,
  Large Quarters 4C6488 0.6 value 0.85 (blue), Large Berthing F0F0EC 0.7 value 1.25 (white).

0.16.1 (FZ-74, the XL half of FZ-72):

- The XL blocks went back from `art-source/modules/fz74_xl_data.json` (restore_xl.py in the session scratchpad: each block
  after its saved line). Six XL modules, four nodes (m_xlfab high; m_xlhold, m_xldeck, m_xllab remnant). RuntimeCheck: 35
  modules, 17 with crew, the full fabricator chain, XL gives more per cell than large.
- XL pictures from the same Gemini chat; XL Quarters and XL Berthing tinted like their large versions.

0.17.0 (FZ-32 mining, FZ-75 suction, FZ-76 organics; FZ-78 to FZ-81 from the author's 18 notes of 2026-12-16; the nanoforge,
FZ-82, is 0.18.0):

- `flotilla/Extraction`: once a day, planets within `extraction.range` (500) past their surface and asteroid belts or fields
  the fleet is in give ore and rare ore to Mining Rigs (family effect `mine`), gas giants and nebulae give volatiles to
  suction devices (`siphon`; `clouds` also in hyperspace clouds, `HyperspaceTerrainPlugin.isInClouds`). Amounts by planet
  condition in modules.json `extraction`, times each module's `Stores.scale` and `yield`, times `Stores.work()`; into the
  stores (`Stores.receive`, room-limited); each place rests in `State.extracted`. Other factions' colonies are never mined.
- AI cores in storage modules (FZ-80): cores `storage` / `storageFlat`, `Modules.isStorage`, `Flotilla.effect`
  ((room + flat) x multiplier), research bonus `storageCores`.
- Research (FZ-79): nodes have `line` (row, the same in every ring), `lore`, no `needs` (until 1.7.0); `Research.effectLines` writes
  "Unlock: ..." from effects; rings may be `either` (feat or study); studies may take a `commodity` and an `amount`.
  Cabin power = the first tier's power (100% since 1.6.0) + research `cabinPower`.
- Names: every module ends with its size letter; `Modules.sizeName` S, M, L, XL. Tab Quarters is Cabin; crew-housing
  modules stay Quarters.
- Burn (FZ-81): baseBurn 6, engineMult x0.8, Drive Field Tuning +5% each.
- Module pictures: from 0.17.0 each type gets its own look (FZ-77, the author: "Each "type" of module should have a
  distinct visual style"); prompts in `art-source/modules/fz77_samples.json`, one new Gemini chat per type.

0.17.1 (FZ-77, pictures only; Gemini Plus, so no six-a-window limit):

- Each module type has its own build, outline and colors (no shared steel rim, no "match the earlier modules"). The
  smallest size is made first in its own new chat; the bigger sizes in that same chat ("the same module, bigger", the
  shape spelled out). Masters `art-source/modules/<id>_fz77_master.jpg`, cut by `process_shapes.py` with no tint.

0.17.2 (FZ-79 Changes, the author: "Instead of fitting everything into one screen, you can just make the screen
scrollable"):

- `ResearchBoard`: nodes always `NODE_H` tall (no shrinking to fit); when the lines do not fit, the tree scrolls by lines:
  the wheel (2 lines a notch) or the scroll bar on the tree's right edge (`onPress` / `onMouse` / `onRelease`, routed by
  `FromZeroPage` for the Research page: click jumps, the thumb drags). The ^ v buttons are gone. Node gap 4 (was 8) and
  CARD_W 250 (was 270) so six ring columns fit two-line names; a name that would still need three lines takes
  `Fonts.VICTOR_10` (`wrapLines`).
- FZ-82's four Nanoforge pictures wait in `art-source/modules` (`nanoforge_*_master.jpg`, cuts in `cut/`): S 2x2, M H of 7,
  L 4x4 less corners, XL 6x4 less the middle two of the top and bottom rows.

0.18.0 (FZ-82, the fleet nanoforge; the author: "Start the nanoforge"):

- modules.json family `nanoforge` (effect `nanoforge`, category industry), four modules; `Modules.Type.nanoforge`, `costMult`
  (XL 0.75). A Nanoforge's amount is thousands of credits' worth of work a day; its rate is `Flotilla.effect` (crew strength,
  synergies, set bonus, traits, research `modules`) x 1000 x (1 + research `fabricate`).
- `production/`: `ProdJob` (in the save, `State.production`), `Item` (a known hull, weapon or wing, from the player
  faction's known lists as the game's own production lists them; stations and `fz_` hulls left out), `Production`: classes
  (weapons, wings, frigates 0; destroyers, cruisers 1; capitals 2), a Nanoforge builds every class up to its size rank;
  `takeWaiting` (a free crewed Nanoforge takes the first line it builds, else splits one unit off a busy line), `daily` on
  the clock (pay at start, several cheap units a day, deliver: ships as `<hull>_Hull` members with max CR, weapons and wings
  to cargo), `cancel` (credits for work not done back), `move`, `schedule` (timers), `costLeft`.
- Research: stat `production` (above 0 opens the page), nodes m_nanoforge (high), m_nanoforge_m (remnant), m_nanoforge_l
  (omega), m_nanoforge_xl (shrouded, a Shrouded Mantle), all on Modules line 12.
- `ui/ProductionBoard`: Production tab after Research (11 tabs step 96), filters, sortable table with icons (hull, turret and
  wing sprites, loaded on first use), scroll bar like the Research page, order card, queue with timers and totals.

0.18.1 (FZ-85, FZ-86, FZ-35; the author's notes of 2026-12-18):

- Modules page (`ModuleBoard`): `categoryRow` serves Build and Your modules (one shared choice). The frame picture is drawn
  every frame in `drawUnder` (`GridView.drawPicture`), at `GridView.at(..., zoom, panX, panY)`; `Canvas.clipOn` / `clipOff`
  (GL scissor in screen pixels, UI units times getScreenScaleMult) keep it in its area. Wheel over it zooms toward the cursor
  (1 to 5), a press on an empty spot pans without a rebuild, Fit resets; a new frame resets.
- Fittings: one slot on every tier (fittings.json `slots`). Effect `dock` (the Dock Hangar): `Upgrades.watchDock` (twice a
  second from CabinWatch) takes the base game's `req_spaceport` tag off every hull mod spec while a frame carries one (the
  refit screen asks `canBeAddedOrRemovedNow`, which reads that tag) and puts it back when none does.
- Category "extraction" is named Gathering. Art picker artifact for FZ-77: `art-source/gallery/build_gallery.py`.

0.18.2 (FZ-77, pictures and two renames; the author graded samples round by round on 2026-12-18):

- Module art rule: ONE big structure per module that fills its footprint (never a grid of small units), a dark steel
  frame along the outline with faint seams on the section lines, a few medium-sized parts, nothing inside shown, each
  category in its own color. Prompts in `art-source/modules/fz77_v3_prompts.json` (`base4`, `round3`, `hauler_redo`,
  `sizePrompt`): the smallest size in a new Gemini chat, the other sizes in that same chat (`sizeChats`).
- Masters `art-source/modules/<id>_<round>_master.jpg` (v3 Module Fab S, v4 Fuel Tank XL and Stores S, v5 the eleven
  third-round types, v6b Hauler S, v7 every other size), cut by `process_shapes.py` with no tint. Labs, Berthing S/M/L
  and Nanoforges keep their pictures.
- Player text: Fabricator is Module Fab, Mining Rig is Mining Drone Bay; ids, families and art keys are unchanged.

0.18.3 (FZ-85 Changes, FZ-88, FZ-81 Changes; the author's notes of 2026-12-19):

- `ModuleBoard`: every tab or category switch sets `stockScroll` to 0, and the stock list clamps it to its new length.
- Reinforced Bulkheads (fitting effect `noWreck`) is gone, code and data: six fittings; any frame can be wrecked by a mutiny.
- `Settings.burnCap(max)`: with Uncapped Burn (`uncapped_burn`) on and its `ucb_player` on, the bubble's top burn is its
  `ucb_maxBurn` (0: no limit) instead of frames.json maxBurn; read from LunaLib by that mod's id, no compile dependency.

0.18.4 (FZ-81 Changes, the author picked "Ratio-based burn" on 2026-12-19, after "With just 4 ships, I am able to go
into +38 burn"):

- Extra burn: `Flotilla.burnChange(thrust, weight, perDoubling, most)` = perDoubling x log2(thrust / weight), whole levels
  toward 0, within +-most (frames.json fleet `burnPerDoubling` 4, `maxExtraBurn` 4); no weight 0, no thrust -most. It no
  longer grows with fleet size (the old thrust MINUS weight over `burnStep` did).
- Base burn: `Flotilla.bubbleBase(tier)` = `baseBurn` 8 + `bubbleBurn` 1 for each drive bubble tier above I, plus research
  `burn`; `FleetRules` uses `Bubble.now()`. The bubble panel, its upgrade card, the upgrade message, the Fleet page
  tooltips, the Engines grade tooltip and the LunaLib `fz_bubbleBurn` text say so.

0.18.5 (FZ-81 Changes 2, the author: "the vanilla game limits the burn of higher tier frreighters and stuff to 6. With
skills and militarized civilian ships/augmented drive field that can go up to 10"):

- frames.json fleet: `baseBurn` 6, `bubbleBurn` 0, `burnPerDoubling` 2, `maxExtraBurn` 2. From Zero's own burn is 4 to 8,
  9 with the +1 research node; skills come on top. Vanilla freighters: Atlas and Prometheus 6, Colossus 7, small ones 8-9.
- With `bubbleBurn` 0 the bubble panel, upgrade card, upgrade message and base-burn tooltip leave burn out.

0.18.6 (FZ-89, the author: "can you stop using the "ring" nomenclature for research? These are clearly research tiers."):

- Player text, tickets and chat say research tier (low tech, midline, high tech, Remnant, Threat, Omega, Shrouded), never
  ring: the Research tab's "Every tier is open.", FZResearchAll's reply and help line, the LunaLib `fz_researchHidden` text.
- Ids, JSON keys (`rings`, `ring`), code names (`ringOpen`, `rings`) and the startup errors for a broken research.json keep
  "ring". Frame descriptions that call hull parts rings (Trellis, Spindle, Ark) are not research and stay.

0.18.7 (FZ-69, FZ-70 Changes and FZ-92, from the harness checks of 2026-12-19):

- An owned frame's grade is always `Frame.grade(property)` (captain included); the static `Frame.grade(model, traits, steps,
  property)` is only for a model with no frame (merchant, Order frames). `FrameCard.gradeOf` picks one for the sheet and the
  grade tooltips.
- `FZChangeGrade` steps one at a time until the grade is the target: a grade held at F or S+ hides how far past it the sum is.
- Synergy names are unique: `living` (Berthing touching Quarters) is Living quarters, `mess` (Quarters touching Berthing)
  Living decks.
- Text from data, not fixed sentences: the Fittings tooltip reads the frame's slot count, the set bonus tooltip lists every
  module size (`Modules.sizeCount`, `sizeLetter`). Study names with a count go through `Research.counted` ("3 Alpha Cores").
  `FZAddFrame` calls `Workshop.refreshFleet()`.

0.19.0 (FZ-87, FZ-90, FZ-91; the author graded every picture round by round on 2026-12-19, "they all look good now, build
it"):

- Frame tier = research tier, and each frame wears that tier's look: I low tech, II midline, III high tech, IV Remnant,
  V Threat, VI Shrouded, VII Omega (research tiers: Shrouded is the 6th, Omega the 7th and last, "almost exactly 4
  tesseracts on the map"). Three frames a tier: two and a plus frame (`plus: true`, `Catalog.tierName` writes III+), an
  upgraded one unlocked by the NEXT tier's "Tier N frames" node (sold since 1.5.0). 20 frames: Raft, Crate, Spindle (I+); Barge,
  Trellis, Caravel (II+); Hulk, Clipper, Galleon (III+); Carrack, Longhaul (4x16), Bulwark (IV+); Ark, Cradle, Reliquary
  (V+); Leviathan, Maw, Chimera (VI+); Argosy, Trident. The Argosy is the ultimate frame: 224 cells, S/A/A/S/S+, engines
  over weight 5.0 empty.
- One cell size per frame: every bay has the frame's `cell`, no `cw`/`ch` (RuntimeCheck). Pictures were made by Gemini
  from the frame's own picture in grey with its holds re-gridded (or a sketch for new frames), then the grid was fitted to
  the painted decks (session scripts `fz90_regrid.py`, `fz91_fit.py`, `fz95_wire.py`); masters in
  `art-source/frames/<id>_fz87_master.jpg`.
- Shop: merchants sell tiers I to III (`maxTierBySize`), tier IV (`aiMarketTier`) only where AI cores are not illegal
  (`Merchants.aiCoresLegal`: independents, pirates and free ports such as Tri-Tachyon's Eochu Bres and Tibicena; Culann
  bans them). Plus frames are listed since 1.5.0.
- Orders: a tier with `"credits": false` (V to VII) takes no credits, only materials: Threat Processing Units (V),
  Shrouded Substrate (VI), Fractal Fragments (VII). The drive bubble has steps to VI and VII; yards order up to VII.
- Fractal Fragment (`fz_fractal_fragment`, data/campaign/commodities.csv, `nonecon`, icon
  graphics/icons/cargo/fz_fractal_fragment.png): `Feats` counts each Omega ship destroyed or disabled into
  `frames/Fragments` (frames.json `fragments`: a hull id first, so the Tesseract, a CRUISER in the base game, gives 10;
  else by hull size), and `CabinWatch.reportAboutToShowLootToPlayer` puts them on the next loot screen.
- Harness note: console `nuke` / `applyDamage` kills of Omega ships did not count as kills (the fleet kept both ships), so
  the drop path was checked by calling the kill counter in the test game.

0.19.1 (FZ-91 Changes, the author: "give the player X amount per tesseract (or any other modded omega-like ships) ...
Threat ships should have an A rating by default, shrouded shps a B"):

- `Fragments.killed(member, faction)` for every ship `Feats` counts: Omega-type when the hull has a tag in frames.json
  `fragments.tags` (omega: the base game, OMEGAslaught, Jaydee's Laplacian, ...), its base hull id is in `fragments.hulls`
  (jdp_penrose has no omega tag) or the fleet's faction is in `fragments.factions`. Amount: fleet points /
  `perFleetPoints` (4), 1 to `max` (100): Tesseract 10, Facet 5, Shard 3, Penrose 60.
- Stealth: Threat frames A, Shrouded frames B. The most grade steps a frame can get (best frame trait, yard bonus and a
  foreman together, Light alloys, captain skill at S and best trait): weight 5, fuel 5, stealth 4, maintenance 5, engines 3,
  so both Omega frames can reach S on everything (RuntimeCheck). No S++: S+ stays the top grade.

0.19.2 (FZ-93, the author: "frames that have 4000 weight have an insane amount of sensor detectability?"; FZ-91 Changes 2,
"an omega frame should be more detectible/the same as a threat frame ... make them tradeoff that stealth in another way"):

- Sensor profile: `Frame.profile(model, grade)` = the tier's `profile` in frames.json `tiers` (I 60, II 120, III 180, IV to
  VII 300, like the base game's Buffalo, Colossus and Atlas) x `useMult[Stealth grade]`; weight, cargo and modules add none.
  `Flotilla.totals` adds only the `profileFrames` (5) largest frame profiles, as the game counts a fleet's five largest ship
  profiles (300 plus those five: ten Atlases are 1,800, the same as five). `Totals.profileOf` / `profileCounted` feed the
  Fleet page tooltip. The badge under Stealth shows the frame's profile.
- Omega frames (Argosy, Trident) stealth B; Threat frames keep A and pay in supplies: Maintenance Ark E, Cradle F,
  Reliquary E.

0.19.3 (FZ-94, the author: "research that reduces/improves previous frames retroactively ... threat camoflage can make tier
2 frames way stealthier than the threat ships itself"; "Threat camouflage only"):

- Research effect `grade` + `steps` + `maxTier` (`ResearchDefs.Effect`): grade steps on a frame property for every frame up
  to that tier. `Research.gradeSteps(model, property)` is read live in the static `Frame.grade`, so owned frames, merchant
  listings and Order frames all show it. `Research.gradeLine` writes the node's line from the data.
- Node `f_camo` Threat camouflage (Fleet branch, Threat research tier, line 5 next to Baffled drives): tier I and II frames
  Stealth +4 (Raft 60 to 30, Barge 156 to 90; the Ark stays 225).

0.19.4 (FZ-95, found in the FZ-94 test; the author: "Fix the tooltips"):

- `FrameCard.badgeNumber` multiplies Stealth, Maintenance and Engines by `researchMult` (research `profile`, `supplies`,
  `thrust`); `gradeLines` adds `researchLine` ("Research: -20%: sensor profile 72.") after the grade's own number. The
  fittings line ("With them: ...") is `Flotilla.profile` / `supplies` / `thrust`, which already include research.

0.20.0 (FZ-84, FZ-34; the author: "Start 0.20.0"):

- Stability: `Stores.stability()` adds `Stores.entertainment()` (Entertainment Decks, family effect `stability`) and
  `Stores.crewStability(embarked)` (modules.json `stores.crewStability`, 0.1 a unit). The Stores page's tooltip lists both;
  the Crew page's Embarked meter says what the crew costs.
- Fleet support (category `support`, set bonus Tender): Radar Array (effect `sensor`, the old unused one), Maintenance Bay
  (`maintenance`), Fuel Recycler (`recycle`), Salvage Bay (`salvage`, synergy Salvage line), Fuel Mixer (`mixture`, M and XL).
  `Flotilla.totals` sums them and holds each at modules.json `support` (`Modules.supportMax`, `Totals.*Capped`), then takes
  maintenance off `supplies`, recycle off `fuelUse` and puts mixture on `thrust`. `FleetRules` puts maintenance and recycle
  as multipliers (id `fz_support`) on every ship's supplies a month and fuel use (the frames' flat is divided by them, so
  it is not cut twice) and salvage as flats on the fleet's `SALVAGE_VALUE_MULT_FLEET_NOT_RARE` and `BATTLE_SALVAGE_MULT_FLEET`
  (the Salvaging skill's stats; the salvage screen lists "Salvage bays").
- Category Entertainment (set bonus Liner). Research: Modules line 13 (decks), Fleet lines 6 to 10 (support).
- UI: Fleet page section Fleet support (limits in the tooltip), Thrust tooltip line for Fuel Mixers; Modules page block
  "Whole fleet"; `ModuleBoard.effectLine` / `effectIcon` for the five new effects.
- Pictures: prompts in `art-source/modules/fz34_prompts.json` (base4 + footprint + look; other sizes with sizePrompt in the
  same Gemini chat), cut by `process_shapes.py` with no tint. Masters `art-source/modules/<art>_fz34_master.jpg`.

0.20.1 (FZ-34 Changes, the author: "can we not cap these values for fleet support, but make diminishing returns?"):

- No limits: modules.json `supportFull` (was `support`) is where each effect stops counting in full, set at half the 0.20.0
  limits (sensor 400, maintenance 25, recycle 25, mixture 25, salvage 50). `Modules.diminish`: past it a bonus is
  full x (1 + ln(sum / full)) and a cut is 100 - (100 - full)^2 / (100 - 2 full + sum), never 100%; both keep the slope at
  the point, so no module counts more than the one before. `Totals.*Sum` keep the sums (`*Capped` are gone); the Fleet
  page tooltips show "-35.9% from -37.7% (less past -25%)".

0.21.0 (FZ-96, the author: "I want each one to be toggleable off in lunasettings ... I dont want to make them dependant in
100%"):

- LunaLib `fz_shipHalf` (Leader ship) and `fz_logisticsHalf` (Frames and logistics), both on by default, read once per load
  (`Settings.readHalves` first in onGameLoad, cached in `Settings.shipHalf()` / `logisticsHalf()`). A half that is off does
  nothing and is hidden; nothing leaves `State`, so it carries on when turned on again. Shared, always on: `Feats`,
  Fractal Fragments, `State`.
- Ship half: `Leader.install` returns at once (no Zero on a new game, a Zero already in the save is a normal ship),
  `Cabin.working()` is false (every cabin effect and the cabin's month end), no furniture in markets or loot, no cabin
  lines in furniture tooltips, the daily snapshot stops. `LeaderCore` is unchanged.
- Logistics half: the daily, economy-tick and month-end hooks of frames, crew, captains, stores, research, production,
  yards, mutiny and extraction return; merchants and foremen not hired stay in `State` with their comm directory entries
  hidden (`Merchants.setHidden`, `Foremen.setHidden`); no start flotilla; `FleetRules.apply` sets only the cabin's
  every-ship effects (ship stats are built anew before every sync, so civilian hulls and logistics hull mods work as in
  the base game) and takes the fleet's salvage share off; Dock Hangar off; every console command says "Frames and
  logistics are off in LunaLib." (`console/Off`).
- Pages: `FromZeroPage.shown(ship, logistics, production)`; both off, `Manage.removePage` on load (added back by the next
  load with a half on).
- Shielded Cargo Holds: `FleetRules.shieldShipId` is the frames' carrier (`FleetRules.carrier`: the leader ship while the
  ship half is on, else the flagship, else any combat ship). `Upgrades.watchShield` puts the hidden hull mod on that ship
  (a stock variant is copied first, then the fleet syncs again) with the variant tag `fz_shielded_holds`, and takes it off
  every other fleet ship with that tag (or the leader ship).

0.21.0 (FZ-40 to FZ-42, the leader ship's line; the author's onion, 2026-12-20: "I want to keep adding "Layers" on top of
the low-tech hound-like leader ... It's like an onion in layers", then "Build"):

- data/config/from_zero/leader.json: 14 hulls fz_leader_t0 (Zero) to fz_leader_t13 (Alpha Omega), era per hull (low
  tech one step, every later research tier two), a cost list per step (credits, commodities, items and an anyOf 3 of 5 group
  of feats and level, like the drive bubble; no research), rename (Alpha Omega). leader/Ladder parses it at startup
  (every hull must exist), stepName writes "Midline II". leader/Upgrade: docked, the hull is swapped under the same
  fleet member (setHullSpecAPI on a REFIT clone of the variant); weapons that do not fit the new hull's slot of the same
  id go to cargo first (a weapon in a slot the hull lacks crashes the game); officer, name, CR, hull mods and S-mods stay.
- Mounts in points (small 1, medium 3, large 9): 1, 2, 3, 5, 6, 8, 13, 26, 48 (Threat I 2/8/6, the author: "Look at all the free real estate on that ship"), 52, 65, 78 (Shrouded II 6/6/6), 85, 91
  (Alpha Omega 7/7/7); RuntimeCheck checkLeaderLine reads them from the .ship files. Slot types follow the era: low and
  midline ballistic (one midline missile), high tech energy, Remnant energy and synergy, Threat composite, Shrouded synergy,
  Omega universal. Sizes: frigate to Midline II, destroyer High tech, cruiser Remnant and Threat I, capital from Threat II.
- Era bonuses stack: Remnant fz_phase_skimmer on F (data/shipsystems, the base game's DISPLACER with 5 charges, one every
  5 s, range 500); Threat fz_era_threat (leader/EraThreat: after 3 s without damage, 1% hull and 3% armor a second);
  Shrouded fz_era_shrouded (+25% top speed, +50% handling); Omega fz_hex_shields and fz_temporal.
- Hex Shields (leader/HexShields, the author: like Triad Shields, always on, drawn like Halo's MJOLNIR shielding): a hex
  grid of plates over the hull (getExactBounds orig segments), a DamageTakenModifier on hull hits only (the normal
  shield still takes what it blocks): the plate under the hit takes it at shield rates by type, the hull none; a broken
  plate is down 15 s; recharge after 4 s without hits, 25 s from empty at zero flux, five times slower at full flux; no flux.
  Drawn by a layered rendering plugin (additive orange outlines, a flash and sparks where hit, red as it weakens). Studied
  from Triad Shields' behaviour, none of its code.
- Temporal Shell on its own key (leader/TemporalKey): right click is the shield, F the Phase Skimmer, LunaLib
  fz_temporalKey (Keycode, Left Alt 56, the key MagicLib subsystems use too). Read with Keyboard.isKeyDown only while
  the player pilots the ship (engine.isUIAutopilotOn() is true then); states in, active, out, cooldown (1, 8, 2, 12 s);
  time x3 at full effect (ship time mult, and the engine's 1/x for the player ship), 15% of base flux as soft flux; a small
  AI otherwise; the HUD line through maintainStatusForPlayerShip.
- Leader page: ui/LeaderBoard (the ship now, the next step with its cost and Upgrade, the whole line along the bottom).
  Cabin slots by tier: 14 entries in cabin.json.
- Sprites: art-source/leader/onion.py (style sheets of base game sprites by era, a canvas with the previous hull's Gemini
  master scaled smoothly at the new hull's scale, the cut: green away, mirrored left half, scaled to the hull's height),
  prompts in prompts.py, masters in art-source/leader/masters. hulls.py writes ship_data.csv rows, descriptions, codex
  variants and the .ship files (slots from `mounts.py` LAYOUTS: the author's mount rules of 2026-12-20, turrets inside the casing, hardpoints on edges and at the front, big guns in the open middle, point defense at the back and sides; engines on the painted nozzles where `ENGINE_SPOTS` has them, else along the back edge; bounds from the outline). Mounts are painted into the sprite: magenta marks at the layout spots on the master, then a Gemini edit turns them into solid dark sockets; masters are cut with soft edges (`onion.soft_resize`, premultiplied alpha); `onion.cut_green` keys only green joined to the border or nearly pure green, so a pale green sheen on Omega plates stays solid. Test command `FZLeaderStep [n]` puts the leader ship on any step (`Upgrade.jumpTo`). Never paste
  the small game sprite into a canvas: blown up it comes back blocky next to the new shell (the author: "why is there such
  a big difference in pixelation?").

0.21.1 (FZ-41 Changes, the author: "the tempioral shell system is displaying on the left instead of to the right bottom of the weapon
selection. Check how exotica tech does it. Display it like that."):

- Temporal Shell is a MagicLib subsystem (`leader/TemporalSubsystem` extends `org.magiclib.subsystems.MagicSubsystem`), the framework
  Exotica Technologies uses: MagicLib runs the states, flux cost and AI hook and draws it in the SUBSYSTEMS panel by the weapon
  groups. `TemporalKey` (the hull mod) holds the numbers and the key and adds the subsystem once per ship in combat. The key is
  ours (LunaLib `fz_temporalKey`), set as the subsystem's own key, so MagicLib gives other subsystems the next free keys.
- MagicLib is a dependency (mod_info by id and name, compileOnly from the game's mods folder).

0.21.2 (FZ-97, the author: "put some more detailing work into the omega ships. Take a look at the tesseract"; "make a small sprite
for the energy hexshields, showing orange hexes"):

- Omega I and Alpha Omega masters got a Gemini detail pass with the base game's Tesseract (`omega/omega_cruiser.png`) as the
  reference: panel lines, dark inserts, pastel sheen. A detail pass can move sockets: check the slots against the sprite
  (every hull's slots drawn from its .ship) and move a slot onto its socket in `mounts.py` when it drifts.
- Hex Shields icons from `art-source/leader/hex_icon.py`: `graphics/hullmods/fz_hex_shields.png` (32x32, like the base game's
  hull mod icons) and `graphics/icons/hullsys/fz_hex_shields.png` (64x64 white glyph the HUD tints), the HUD one loaded in
  `onApplicationLoad` (GAME_ICONS).
- `Upgrade.swap` removes the old hull's built-in mods the new hull lacks (only reachable going down with FZLeaderStep). D-mods
  stay through a swap and the game draws its own damage decals on the new hull.

0.21.3 (FZ-41 Changes 2, the author's notes on the feats and cost table of 2026-12-20):

- No player level in any cost list (leader.json, the drive bubble in frames.json); Requirement.Level stays in the code,
  unused. Star systems only up to 40 (RuntimeCheck). Leader steps 1 to 5: any 3 of 4 (systems, surveys, battles, kills).
  From Remnant I the special kills are top-level lines (always required), plus any 2 of 3 on the Remnant steps; from
  Threat I battles and kills are required too. Drive bubble: tiers II to IV any 3 of 4, V to VII any 2 of surveys,
  battles, kills.
- New feats (Feats.countShip, per fleet member destroyed or disabled): remnant_nexus (hull remnant_station2),
  threat_fabricators (fabricator_unit), dweller_maws (shrouded_maw). Remnant capitals leave stations out. Omega
  shards (ShardSpawner) are spawned into combat and tied back to their parent with getShardToOriginalShipMap, so a
  Tesseract counts once, not per shard.
- Threat I costs 1 fragment_fabricator (the base game's Fragment Fabricator) instead of 2 Threat Processing Units.
- Renames (in art-source/leader/hulls.py, then python hulls.py csv and ship <id>): t8 Crucible, t9 Behemoth, t11
  Cocytus. Test command FZFulfilNextShipFeats raises every feat of the next step (groups included) to what it asks.

0.21.4 (FZ-41 Changes 3, the author: "i like paying with sub-alpha cores and colony items / never story points / a radiant
for remnant II is cool / At the gates completed for a big tier ship"):

- Cost kind `ship` (`Requirement.Ship`, `{"ship": "radiant", "count": 1}`, base hull id): `Player.ships` counts fleet ships
  of that base hull, never the flagship or the leader ship; paying gives up the most damaged first, and their weapons,
  wings and an AI core captain go to cargo (`GamePlayer.giveUpShips`). Not allowed inside a group (it pays).
- Story points are refused by the parser ("From Zero never costs story points"); `Requirement.StoryPoints`, the `Player`
  story point methods and settings.json `bonusXP.fz_upgrade` are gone.
- leader.json: gamma cores 2 / 4 on High tech I / II, beta cores 2 / 4 / 6 / 8 on Remnant I to Threat II (no alpha cores,
  RuntimeCheck), a colony item a step from Remnant I, a Radiant on Remnant II, `$gaATG_missionCompleted` (set by the base
  game's At the Gates, `GAAtTheGates`) on Alpha Omega. `FZFulfilNextShipFeats` sets flags too.
- Omega kills: `CombatEngine.doEndOfCombatProcessing` puts a split Omega ship back into the surviving fleet while any of
  its shards is still deployed, so a parent counts once, and only when none of its shards survive. Kills made in the
  harness (console nuke, or applyDamage then endcombat) never count: the enemy fleet keeps the ships.
- Writing this file from PowerShell: a backtick before a letter inside double quotes is an escape (`a` bell, `b`
  backspace, `f` form feed), which ate code quotes in the 0.21.0 and 0.21.3 sections. Write from Python or a file.

0.21.5 (FZ-41 Changes 4, the author: "Why make colony items everywhere? The threat needed its own item. Also, please remove
cores from threat ships, leave them only in high tech and remnant ones. You took what I said too literally."):

- leader.json: colony items only on Remnant I (Combat Drone Replicator) and Remnant II (Cryoarithmetic Engine). From
  Threat I on, no AI cores and only the era's own items: Fragment Fabricator, Threat Processing Units, Shrouded
  Substrate, Fractal Fragments (RuntimeCheck). Gamma cores on High tech, beta cores on Remnant.
- An idea he likes ("sub-alpha cores and colony items") is a preference, not an order to put it on every step: where
  an era already has its own item, keep that item.

0.21.6 (FZ-41 Changes 5, the author: "is 'the line' at the bottom visible without unlocking the next tier? It shouldn't
be. Additionally, each ship should have it's own specific preset name, aside from it's class"):

- `LeaderBoard`: the bottom strip is "Your line so far", only steps 0 to the current one (the next shows in the Next
  panel); each tooltip names the step's ship.
- leader.json: every step has a `rename` (RuntimeCheck: all set, all different, the last "Alpha Omega"); `Leader.build`
  names a new Zero with step 0's (Origin). Names by era: low and midline workmanlike, high tech light, Remnant
  "Cogito" / "Ergo Sum", Threat "Von Neumann" / "Great Filter", Shrouded Dante's "Dis" / "Judecca" (with the hulls
  Malebolge and Cocytus), Omega I "Higgs" (his ask: particle physics).
- The Codex lists all 14 leader hulls on purpose (the author, 2026-12-20: "Leave the Codex"): no `codex_unlockable`
  tag or HIDE_IN_CODEX hint.

0.21.7 (FZ-41 Changes 6, the author on the Next panel: "replace wth real name", "REMOVE this line, replace name by default"):

- `LeaderBoard`: the Next panel shows the next step's `rename` in gold on top (as the left panel shows the ship's name),
  the facts under it; the "Your ship takes the name" line is gone. The Upgrade tooltip no longer says the name stays.

0.21.8 (the author's ten notes from play, 2026-12-21: grids "Misalignment with grid. Check all frames", build times, start
loadout, the specialization tooltip, embarked crew room, icons, Tier I research, hidden research text):

- Frame grids were refitted to the painted seams between deck tiles (session script `fz98_fit.py`: one square cell per
  frame, each bay its own offset, score = how dark the grid lines run against their surroundings, a bay's outer edge
  weighs 0.3 so a hold's rim does not pull the cell size). The 0.19.0 fit matched whole hold areas and was up to 10% off.
  The Argosy's tiles were painted 10% wider than tall: its picture was narrowed to 477x640 (backup in the session
  scratchpad) and its holds follow the painting: core 10x11, top arm 4x7, bottom arm 4x6, 242 cells (RuntimeCheck).
- modules.json `work` by size: S x0.5, M x2/3, L x5/6, XL as before (the author: "half of what it is now, leave as is
  for XL, and make a gradient for M and L").
- Start: the Raft holds two Small Haulers (rot 0 at 0,0 and rot 2 at 0,1), Small Stores and two Small Fuel Tanks, from his
  picture of his own Raft; `start.stock` (module ids) puts built modules in Your modules: the Trading Post. Start
  embarked 3. research.json `startDone` nodes are researched in a new game (`Research.giveStart`, from
  `Workshop.giveStart`): Tier I frames.
- Housing: modules.json `cellsPerHousing` 0 (frames house nobody by themselves; above 0 it is one per that many cells),
  so room is Quarters, Living decks and the Spacious / Cramped traits (the author: "9 possible embarked crew, while
  having only 1 quarters (S) module ... I should have 3").
- `FrameCard.specTip`: the frame's bonus, three short rules, the levels once when every kind shares them, one line a
  kind. Set bonus names: liner is Funship, tender is Support (ids unchanged).
- Icons: `tools/make_ui_art.py` draws `graphics/from_zero/ui/stability.png` (a balance) and `cargo.png` (three crates);
  `FrameCard.CARGO_ICON` and `STABILITY_ICON`; a category `icon` with a / is a picture path (Storage, Entertainment).
- `ResearchBoard.LOCKED`: a hidden node's card and tooltip say "Research the appropriate Era to unlock this research."
- Waiting on the author's Gemini sign-in: a new XL Fuel Tank picture (the L and XL tanks are one picture; he asked for
  "a big circular globule"; the 3x7 footprint stays so the Clipper, Longhaul, Leviathan, Maw and Trident keep taking
  it) and a new Entertainment Deck (L) (its master is a near-square with small notches, so the plus-shaped cut slices
  the top and bottom domes). Sketches: `fz98_sketch.py` in the session scratchpad.

0.21.9 (FZ-77 Changes of 2026-12-21, the two pictures 0.21.8 waited on):

- Gemini with the image tool switched on (Tools > Create image; plain chat answered "I seem to be encountering an error"),
  a layout sketch (grey cells on green, `fz98_sketch.py`) plus the same family's smaller module as the style picture, the
  format picked to fit (9:16 tall, 1:1 square). Masters `art-source/modules/xl_tank_fz98_master.jpg`, `ent_l_fz98_master.jpg`.
- Gemini still draws a little off the sketch, so each was fitted before `process_shapes.py`: the XL tank came out wider
  than 3x7, so only the machinery bays above and below the globe were stretched (`fz98_tank_fit.py`, the globe stays
  round); the deck's plus arms covered 41% instead of 50%, so it was warped piecewise (middle band x1.21, corner bands
  x0.85, `fz98_ent_fit.py`). The fitted inputs are kept as `*_fz98_fitted.png`.

0.21.10 (FZ-77 Changes 2, the author: "the new XL tank is clearly smaller than the cylindrical one - You could have changed
the shape to be more circular too"):

- `xl_tank` shape `.###.` / `#####` x3 / `.###.` (21 cells as before): a round footprint for a round tank. It needs a 5 by 5
  hold, so the Clipper, Longhaul, Maw and Trident no longer take it. Picture: Gemini, the round sketch plus the 0.21.9
  globe as the style picture; notches warped onto the 20% / 80% cell lines (`fz98_ent_fit.py <in> 0.2 <out>`); master
  `xl_tank_fz98b_master.jpg`. Lesson: when a picture's subject is round, change the footprint to match instead of
  squeezing it into the old one.

0.22.0 (the author's 31 notes of 2026-12-21 on FZ-41, FZ-81, FZ-84, FZ-91, FZ-93, FZ-97, FZ-98, all quoted on FZ-99, plus
"no Mk. II names", "The ship's name was supposed to be Zero", a frame limit "Starting out with 4, upgradable to 8"):

- Writing: no flavour lines anywhere; descriptions read like a manual (frames.json model `desc` is empty and not shown,
  research.json `lore` was rewritten line by line). Ordinary words ("Amount"); one place explains a thing.
- Burn: `Flotilla.burnChange(thrust, weight, steps, maxLoss)`; frames.json fleet `burnSteps` [1.2, 1.65, 2, 2.5, 3, 4] give
  +1 to +6, the same ratios below 1 give -1 to `maxBurnLoss` (3). `burnPerDoubling` / `maxExtraBurn` are gone.
  `FrameCard.fleetBurnLine` (Engines tooltip, Modules page) reads FleetRules' last thrust and weight.
- Frame limit: frames.json fleet `frameLimit` 4 + research bonus `frames` (nodes h_cap1 to h_cap4, Hulls line 1).
  `Frames.limit`, `counted` (owned plus orders), `cannotAdd`; checked by `Merchants.buy`, the merchant's Buy button and
  `Yards.cannotOrder`. The Frames tab shows n/limit.
- Yard speed: frames.json yard `speed` by industry id (the best one at the colony counts); `Yards.orderDays(model, foreman,
  yard)`. hegeheavy and aotd_macro_industrial_complex count as advanced industries.
- `Frames.add` and `Frames.remove` call `Workshop.refreshFleet()` (when a sector exists), so supplies and fuel follow at
  once (the author: frames added did not change maintenance or the fuel marker).
- Stability: research bonus `stability` (f_welfare1, f_welfare2, Fleet line 11). `StoresBoard.stabilityLines()` is shared by
  the Stores page and the Crew page's new Stability meter. Charisma: captains.json charisma `work` and `stability` per
  grade; `Captains.work` = Operations + Charisma; `Stores.charisma()` sums all captains.
- Production: `ProductionBoard.codexId` (CodexDataV2 ship, weapon or fighter entry) and `Global.getSettings().showCodex`;
  `TooltipMakerAPI.setCodexEntryId` does not work on Canvas tooltips. Item tooltips list stats (`LeaderBoard.facts` for
  hulls, `WeaponAPI.DerivedWeaponStatsAPI` for weapons). Wrapped card lines are measured (`autoSizeToWidth`).
- Leader: `State.leaderTop` keeps the highest step reached; `Upgrade.top`, `next` (after the top), `cannotPick`, `pick` (docked,
  free). LeaderBoard's strip lists steps 0 to top; click one (`ld_pick:i`).
- Hex Shields is gone (class, icons, hull mod row, t12/t13 built-ins). `Ladder.addTriadShields` adds Triad Shields
  (`niko_triadShields`, hull mod `TS_triadShieldsHullmod`, a MagicLib subsystem the AI switches on, key Y) as a built-in to the
  Omega step hulls at app load, only when that mod is enabled. Checked in a harness battle: the skinshield took Heavy Mauler
  shells with no hull damage. Raw `applyDamage` calls with no projectile get past it.
- Leader hulls (art-source/leader/hulls.py, then `python hulls.py csv`): Sledge, Nimbus, Sentinel replace the Mk. II names;
  leader.json step 0 `rename` is Zero. Phase Skimmer: SHIP_SYSTEM row in descriptions.csv. `TemporalSubsystem.getBriefText`
  returns null (MagicLib hides the brief).
- Alpha Omega sprite: four painted sockets with no slot were cloned over from nearby hull (session script
  `fz99_ao_fill.py`, the old sprite kept in the session scratchpad). Check every hull's slots against its sprite
  (`hulls.py preview <id>`) after any art pass.
- Console: FZLeaderStep was renamed FZSetLeaderLevel (class, commands.csv row).

0.23.0 (the author's notes after 0.22.0, on FZ-99 and FZ-91):

- Research locks buying (the author: "So a player can just outright purchase a tier IV frame at game start? Preposterous"):
  `Merchants.locked(model)` is null once the model is in `State.frameBlueprints` (the "Tier N frames" node, `Research.frameNode`),
  checked by `Merchants.buy` and the merchant's Buy button. `FrameShop` still lists locked frames ("Unable to operate yet" in the
  row) and draws `Canvas.cautionTape` (a yellow band with slanted black stripes, `Canvas.poly`) across the picture in drawUnder,
  the words as a label on it. The node's Unlock line says buy and build.
- Tugs are gone (the author: "Remove the tug stuff completely"): no `tugThrust`, `tugMods`, research stat `tug` or node `f_tug`;
  Tow Cables are stripped with the other logistics hull mods; `FleetRules.lastShipThrust` / `lastTugLines` are gone. Thrust is
  the frames' engines (and Fuel Mixers) only.
- Nanoforges one cell bigger each way (the author: "resize them by +1 diagonally ... physically resized without a sprite
  change"): S 3x3 (9), M 4x4 H (12), L 5x5 less corners (21), XL 7x5 less the middle three of the top and bottom rows (29).
  Pictures stretched piece by piece so edge strips keep their size and the notches stay on cell lines (session script
  `fz100_forges.py`, old pictures in the session scratchpad). The XL no longer fits the Caravel, Longhaul, Leviathan and Maw.
- Frame scores by tier (the author: "see how the frame scores don't exactly line up linearly? the longhaul at tier IV is close to
  the Spindle (1+)"): grades refitted so each tier level (I, I+, II ... VII) scores above the one before, about 4 points a step up
  to IV+ (session scripts `fz100_score_b.py`, `fz100_table.py`: score = size 40% + efficiency, stealth, maintenance and empty
  thrust/weight 15% each). Kept: Raft, Crate (the start numbers), Argosy and Trident; the Cradle keeps its three S+ but its
  engines went B to D so the Reliquary (V+) can sit above it. RuntimeCheck caps: tiers I-II C (maintenance free), I-IV B,
  tier V A, the V+ frame S.
- Drive bubble text: "your fleet can hold frames up to tier N" (research decides which frames).

0.24.0 (FZ-100, the author: "what can we make for research for the higher tiers? They're a little bit empty", then his pick of
11 from the proposal, "Silent hulls can be split into two bonuses"):

- `research/Perks`: research effects that are rules, each a bonus stat in research.json (`ResearchDefs.STATS`):
  `buildRefund` (Workshop.refund on a finished build, into the stores), `remoteTrade` (light-years; `Perks.daily` on the
  7th/14th/21st/28th sells at `Perks.courierMarket()` through `Stores.courierSale`, at the docked price: the author "at full
  price, otherwise it's a straight nerf"), `hostileTrade` (`Stores.docked` sells, but does not buy, at hostile markets; the
  couriers may pick them), `silentHulls` (FleetRules adds no frame profile while Go Dark is on), `silentDrive` (Go Dark calls
  `fleet.goSlowOneFrame()`, so the fleet moves at half its slowest ship's burn: the ships get twice the bubble's burn while
  it is on), `phaseHolds` (in hyperspace the bubble weighs only `Flotilla.frameWeight`), `grown` (share a month,
  `Perks.GROWN_MAX` 0.2, `Module.months` counted by `Perks.monthly`, reset by `Workshop.place` / `toStock`), `abyss`
  (modules.json extraction `abyss` / `abyssDays`, `Misc.isInAbyss`), `rations` (people's food and domestic goods),
  `blackHolds` (every frame's cargo shielded in `Flotilla.totals`), `coreUp` (`Modules.effectiveCore`: the next core in the
  cores list), `buildSpeed` (2: `Flotilla.workRate` x3, `Yards.orderDays` /3, new orders only).
- `Perks.watch()` (CabinWatch, twice a second) refreshes the fleet when Go Dark or hyperspace changes and a node reads it.
- Nodes: Threat m_recfab, t_couriers, f_silent; Shrouded f_silentdrive, m_grown, m_abyss, f_rations, f_blackholds, t_ghost;
  Omega h_phase, m_tesseract, m_timefold. Costs: Threat Processing Units, Shrouded Substrate, Fractal Fragments.
- Harness note: the test game runs between tool calls, so a fleet moved into the abyss by code drifts or dies to storms;
  move it and check in the same call.

0.25.0 (FZ-101, the author's pick of 14 midgame nodes, 2026-12-21: "DO NOT DO PICKET DRONES - that's a pain in the ass!"):

- Bonus stats (`ResearchDefs.STATS`): fieldRefits (`Upgrades.cannotFit` / `cannotRemove` skip "Requires dock."), droneCrews
  (`Perks.crewNeeded(type)`: crew - 1, never under 1, used by `Flotilla.strength`, totals, fill, `Workshop.assign`, the
  Modules page and `GridView.drawCrew`), overflow (`Perks.overflowMult`: the game's `overcap_speed_penalty` is 2 - r with r the
  worst of cargo, fuel, crew and ship count over their maximum; `fz_overflow` multiplies it back up to what cargo /
  (1 + allowance) would give, and never past the fuel, crew or ship ratio), officerSchool (`Perks.monthly` every 6 months,
  `Perks.officerSchool`: the lowest skill +1 grade up to C = `SCHOOL_MAX` 3), autonomous (`Perks.autonomousIn(frame)`: its
  crewed module with the most crew, strength 1 with none), discipline (`Perks.disciplined`: `Mutiny.daily` returns while a
  module that takes cores holds one), coreRecovery (`Perks.killed` from `Feats.countShip`: Remnant only, a Salvage Bay
  aboard; gamma 25%, beta 6%, alpha 1.5% a kill, x1.5 destroyer, x2 cruiser, x3 capital; `Perks.coresIntoLoot` on the next
  loot screen), parallel (`Research.parallel(second, points x bonus)`), twinAssembly (`Workshop.takeWaiting` gives a Module
  Fab two builds, `Workshop.share` 0.6 each), scrapConvert (`Workshop.scrap` / `scrapValue`: the build cost's metals and heavy
  machinery, into the stores, the rest to cargo; `ModuleBoard` arms on the first right click and scraps on the second),
  harvest (Mining Drone Bay sources rest days x (1 - harvest), at most 0.9 cut), forgeFeedback (`Production.rate` x (1 +
  bonus) while `Production.metalsAboveMin()`), sentries (`Perks.sentryNow()`: fleet speed under 1; `FleetRules` adds no frame
  profile, `Perks.watch` refreshes the fleet when it changes). Self-calibrating drives is a `grade` effect (engines +1, up to
  tier IV).
- `Workshop.trimCrew()` (daily and in `fillAll`) puts crew a module no longer needs back to spare.
- Scrap converters was proposed as "metals instead of 25% of the credits back on removal", but modules taken off a frame go
  to Your modules whole, nothing is refunded; so it is a scrap action on Your modules.
- Not built: Picket drones (the author's no), Survey drones, Price watch, Vat crews (not picked).

0.25.1 (FZ-103: faults 1 to 13 of the review on FZ-102; 14 to 31 there are balance and ideas the author has not picked):

- `Leader.inStorage()` also looks at markets outside the economy (an abandoned station's market is only on its entity).
  `Leader.bare` is what Bring it back builds from: no weapons, wings or hull mods with a required item, because scuttling and
  losing a ship already give those back. The fee is the hull's base value.
- `Upgrade.swap` returns what it took off as text. Order over the ordnance points: capacitors, vents, hull mods (not built-in,
  permanent or S-mods), wings without a bay, the cheapest weapons, the last wings. Vent and capacitor limits come from
  `characters.SkillsChangeRemoveVentsCapsEffect`; items of removed hull mods through `HullModItemManager`.
- `Cabin.slots()` counts from the best design reached (`Upgrade.top`). `FleetRules.carrier` never puts the frames' numbers on a
  mothballed ship while there is another one: the game counts a mothballed ship's space as 0.
- `Workshop.handOut(builds, able, room)` is the whole rule for who builds what; only Module Fabs with a work rate above 0 are
  able. `Workshop.overflow` / `whereTo` are shared by scrap and the Recursive fabs refund. `Workshop.place` refuses a module
  that is neither in a frame nor in the stock (one scrapped while held).
- `Stores.docked` sells, then buys, then logs once (`sell`, `logTrade`).
- `Yards.stopped(job)`: the colony is gone, not the player's or without Heavy Industry. Only then can a started order be
  cancelled.
- `Captains.step(all, before, c, to)`: every press starts again from the frames before the first press (`CaptainBoard.movedFrom`),
  then the two swap.
- `Flotilla.frameHousing` may be negative (Cramped); `totals` floors the fleet's sum at 0.
- Lists that can outgrow the page show "1 to 5 of 9: scroll" and move with the wheel (`ModuleBoard`: AI cores, queue;
  `FromZeroPage`: colonies, orders).
- Cleared on every load: `Perks.clear`, `Production.clear`, `Extraction.clear` (statics that belong to one save).
- Halves: Core recovery needs Frames and logistics; Fractal Fragments either half, since the leader line costs them too;
  `Research.shown("cabin")` hides the Cabin branch without the leader ship.

0.26.0 (FZ-104 rare modules, FZ-105 derelict frames, FZ-107 Drug Lab, FZ-108 Colonial Research Lab Module; the author's picks
from the idea list of 2026-12-22):

- Rare modules (`rare` in modules.json): never in the Build list, no blueprint, no research, `Modules.fabricatorBuilds` false,
  not scrapped. The author: "I want rare modules to be unique - No possibility of making them yourself. They should have
  improved effects, efficiency or the same effects but at a smaller landprint." Eight have `like` (the module whose work they
  do, `likeCount` of them; `forges` for the Nanoforge class): RuntimeCheck compares each with it (same work, fewer cells, less
  weight, never more crew), `ModuleBoard.likeLine` writes the tooltip line. Six have a rule in `flotilla/Rares`.
- Finds: modules.json `finds` (chance and weights by place or wreck), `flotilla/RareFinds`, always through a loot screen.
  Items: `flotilla/ModuleItem` (special_items.csv `fz_rare_<id>`, one icon each; any other module is the plate icon with its
  grid picture). Right-click in the cargo puts it into Your modules.
- Derelict frames: `frames/Derelicts` (placed once a campaign, damage as grade steps, costs in frames.json),
  `frames/DerelictEntity` (custom entity drawn as the frame), `ui/DerelictScreen`, `FZ_DerelictFrame` in rules.csv. Repair
  needs a dock (or Field refits) and the tier's frames research.
- Drug Lab: `Stores.minersWork` (Mining Drone Bay crews use drugs, modules.json `stores.miners`; half the yield without).
- Colonial Research Lab Module: `mod` aotd_vok hides the module and its node without Vaults of Knowledge. Only
  `compat/VokResearch` names that mod's classes. A running cost is one flat amount (`ColonialLabs.UPKEEP` for each lab with
  crew at work), never a formula: the author asked for that.
- Pictures: Gemini, one chat a module: a footprint sketch plus a style sheet (ships of the enemy that made it) for the grid
  picture, then the icon in the same chat with nine base game item icons attached ("a 3D object seen in perspective from the
  front left and slightly above", else it stands the top-down picture upright). `art-source/modules/despill.py` takes the
  magenta background's pink off an icon with no purple of its own.

0.26.1 (FZ-109):

- Your modules lays out every module and group name (`ModuleBoard.Shown.y` counts from the top of the list's contents,
  `stockY` adds the scroll) and `drawUnder` cuts them to the list with `clipOn`. A label that has to be cut can't be one of
  the panel's components, since the game draws those itself: make it with `createLabel` and draw it with `Canvas.drawLabel`.

0.27.0 (FZ-110 balance, FZ-111 improvements, FZ-112 small things, FZ-113 foremen; the author's picks from the review on
FZ-102). His balance rule: "tough at the beginning, insane at the very end".

- Frame prices: `orderWorth` per tier in frames.json is what the tier's order goods are worth, `orderMult` 1.3 (more goods)
  for Reliquary and Chimera. `Frames.orderWorth(model)` adds the credits of tiers I to IV (V to VII take goods only); a frame
  sells for `sellFraction` 0.22 of it. Change the goods and `orderWorth` together. Derelicts take shares of the order goods:
  `fixShare` 0.2, `stripShare` 0.1.
- Production (modules.json): base numbers about break-even on unlock, then cores, the Works set bonus, the colony item and
  the seven nodes multiply. Stats in `ResearchDefs`: works, worksUses, worksLines, worksLevel, worksCrew, worksTwice,
  colonyItems. The machinery a module needs in the stores counts the module as built, without the bonuses.
- `flotilla/ColonyItems`: `Module.item`, families and strength in modules.json `colonyItems`; the best one on a frame counts
  for every module of its families there (`ColonyItems.makes`). `Extraction` uses it for the bore and the dynamo.
- `yard/Foremen.Fab`, `runner(fab)`, `fabOf(foreman)`: a hired foreman without a frame order runs one Module Fab (`fab` in foremen.json). Any order given to
  the foreman sends the Module Fab back to its crew. Bonuses are settled when a module is finished: refunds go to the stores
  (`Workshop.refund`), weight and strength stay on the module (`Module.weightShare`, `amountShare`, `builtBy`).
- `Yards.takeOver`: an order with `Job.replaces` moves modules, crew and captain when the new frame arrives; what does not
  fit goes to Your modules, and the old frame is sold.
- `req/GamePlayer` pays from the cargo, then from the stores down to the minimum. `Stores.docked` also trades at the
  player's own colonies, tariff 0. `Stores.rateNow()` is what is really made; `Stores.newlyStopped` decides the messages.
- `Workshop.moveUp(list, e, top)` is the ^ of all three queues. Text that shares a row with a ^ must fit on one line.
- `FleetRules`: the game has no cargo or fuel stat for a fleet or a player, so the frames' space sits on one ship. A civilian
  carrier loses its own space as a flat number, never by a multiplier that would also remove the frames'.
- `Workshop.housed(move)`: a move that would leave embarked crew without quarters is undone (`Workshop.refused` is the text).
  `Workshop.cellKeys` keeps the months of a module put back on its own cells. `Upgrade.cannotPick`: a damaged leader ship
  has to be repaired first. `Extraction` skips planets that are not fully surveyed.
- Rejected: a list of places to mine ("probably bloat").

0.27.1 (FZ-110 Changes; the author: "okay 1 mil per month at the very end is too insane. I was hoping it would be like ~100k
at most"):

- The late bonuses multiply each other, so each one is small: cores make 0, 5, 10 and 15% more (they still save goods), colony
  items 10%, Works 10 to 35%, Production lines at most 10%, Fractal works only the biggest production module of a frame
  (of the fleet since 0.27.2). The large modules make about a fifth more per cell than the small ones.
- Measured on example fleets, credits a month after goods, crew, pay and supplies: early -2,251, early-mid -638, late-mid
  27,362, late (one production Argosy with Alpha Cores, 102 crew) 94,872; 107,000 with Omega Core Everywhere, where Tesseract
  logic makes an Alpha Core work as an Omega Core. Measure these again after any change to production.
- Not limited in 0.27.1: more production Argosies and gathering. See 0.27.2.

0.27.2 (FZ-110 Changes; the author, about five production Argosies at 629,000 a month and an Argosy of Omega Suction Devices at
1,140,000: "Cut both"):

- `Stores.running(cells)`: the whole fleet runs modules.json `productionCells` (180) of working production modules; with more, all
  of them slow down to match, in `run`, `productionRates` and the module's text. The late example runs 171.
- `Perks.fractal(frames)`: one doubled module for the whole fleet. With one a frame, seven frames of one forge each made 138,000.
- `Extraction.visit`: a place gives the whole fleet at most `extraction.most` by good (600 ore, 250 rare ore, 50 volatiles, 50
  organics: about 12,500 credits a visit); clouds and the abyss rest 30 days like every other place.
- Measured, credits a month: the four example fleets as in 0.27.1 (-2,251, -638, 27,362, 94,872); 14 Supply Forges (L) on one
  Argosy 103,356; five production Argosies 66,383; a forge and a refinery on each of seven Argosies 83,966; the late
  fleet with the best possible captain 127,511. Clouds give any number of Suction Devices 12,500 a month, and flying from
  giant to giant is cheap (the late fleet uses 49 fuel a light-year), so the limit is set by about ten places a month.

0.27.3 (FZ-104 Changes 3; the author: "can we make the special modules unique? All of them, and rarer, too"):

- The rare modules are called unique in player text; the code and ids keep `rare`. Each exists once a campaign:
  `State.uniques()` lists those that turned up (in a loot screen, or aboard a derelict frame) and `RareFinds.taken()` adds what the
  player holds. Everything that gives one must go through `RareFinds.roll` with `taken()`, or `RareFinds.claim`.
- `RareFinds.offer(loot)` marks the ones in a loot screen; `watch()` (CabinWatch) frees those the player did not take. The game's
  loot screen shows a copy, pile by pile: the loot cargo itself never changes, so ask what the player holds.
- Chances about a third of 0.26.0's, Omega ships half (about four Tesseracts exist). Measured in a fresh sector: every ruin and
  station 3.7 of the six that can be there, half of them 2.1, the 8 Remnant battlestations 1.1 of two, four Tesseracts 0.4 of two.
- The Antimatter Tank is the Compressed Fuel Tank (`compressed_tank`): the author, "the tanks in starsector already hold
  antimatter fuel by default".

0.28.0 (FZ-106 unique frames, FZ-114 texts, FZ-115 to FZ-117):

- Unique frames (FZ-106): six, one a tier from II to VII, each once a campaign; the author wants no more without being asked first.
  Models in frames.json with a `unique` block (rule, amount, guard, place). `frames/Uniques` has the rules, places, leads and
  home, `frames/Guards` the six guard groups and the fight run from the frame's own dialog, `frames/UniqueFrameIntel` the Intel
  entries, `abilities/GoHomeAbility` Go home (data/campaign/abilities.csv).
- Places: Stowaway, Icebreaker and Patchwork in normal systems. Hidden enemies never show up in normal space before the abyss:
  the Carousel is rolled in Threat systems of the abyss (`Uniques.arrived`, 1 in 4, +15% after a miss) and the Coral's system
  (Reef) appears deep in the abyss, both only once `$foundOneslaught` is set. The Boomerang is in the Outback, a hidden system
  that is always at the same spot (`frames/Hideouts`), without jump-points: Transverse Jump only.
- Threat systems delete themselves (`AbyssalLocationDespawner`); `Uniques.beaten` stops that once the Carousel's guards are gone.
- Bounties: data/config/modFiles/magicBounty_data.json, opened by the sector flag `$fz_bounty_<id>`, aimed at the guard fleet in
  `$fz_guards_<id>` (`existing_target_memkey`). MagicBounty never offers one whose fleet is gone.
- After a load `getFleet(key)` does not give a saved fleet back, `getEntity(key)` does. Every fleet needs a name that is not
  empty: other mods read its first letter.
- Pictures: a layout sketch plus a style sheet, one Gemini chat a frame, masters `art-source/frames/<id>_fz106_master.jpg`.
  Pale green sheen on Omega plates has to stay solid: only green joined to the border is background. A frame in space is
  scaled by its longer side (`DerelictEntity`), since the Boomerang is wider than tall.
- Texts (FZ-114; the author: "Stability +1" is better than "Raises stability by 1", "I didn't tell you to make everything more
  complicated with full sentences - I just asked you to speak english"): an effect is a name and a number ("Labs: +25%
  research."), a description is one short phrase, everything else is what a person would say. Never a clipped line that states the
  code's condition ("There is only one."). `FrameCard.statLine` measures its text and returns the height it took;
  `ModuleBoard.DETAIL_H` is 338.
- Sensor profile (FZ-115): ships and frames are one list and the 5 biggest (`maxSensorShips`) count, on top of the 300 every fleet
  has. `FleetRules.sensorProfile` puts what that adds over the ships alone on the ship with the biggest profile. Silent hulls and
  Swarm sentries leave the frames out. `profileFrames` and `Totals.profile` are gone.
- Diminishing (FZ-116): `Flotilla.lift(bonuses)` is used for everything one module does: in full up to modules.json `bonusFull`
  (+100%), then 1 + ln(sum). A new source of module bonuses goes into `Flotilla.bonuses`. Furniture kinds in `CabinDefs.CUTS` count
  in full up to cabin.json `cutFull` (50%), and several pieces multiply; there are no hard limits any more. Scrap gives the build
  cost less what already came back (`Module.metalsBack`, `machineryBack`), so building and scrapping never pays.
- Example fleets, credits a month: -2,251, -638, 27,362, and the late one 81,328 with new modules, 94,567 after two years on
  their frame (94,872 before). The numbers under 0.27.1 and 0.27.2 are with modules two years old.
- Lucky Fen (FZ-117): foremen.json `coin` 0.2 better or `coinBad` 0.3 worse. Quarters are left out.

1.0.0 (FZ-118): 0.28.0 renumbered, no other change. The author plays his full campaign from here on: every update has to load
the saves of 1.0.0 (new `State` fields must work as 0, false or null, saved classes and fields keep their names).

1.0.1 (FZ-121, the author: "I would like captains to be hireable from the captain screen, but assigned from a small portrait on
each frame under the frames menu. Just like you assign captains to ships in the base game"):

- `CaptainBoard.portrait` draws a frame's captain as a button: at the end of each row of Your frames and next to the grade
  badges of the frame's sheet. No captain: the base game's `misc` / `default_portrait` in the player's color, as on the fleet screen.
- `CaptainBoard.picker` lists the hired captains where the frame's picture is, while `UpgradeBoard.picking` is
  `CaptainBoard.PICKING`. The Captains page only hires and dismisses; a new captain has no frame (the base game does the same).
- `Captains.command` swaps two captains when both have a frame, as the base game's officer picker does (decompiled
  `coreui/t.actionPerformed`). `assign` stays for a frame that replaces another one and for FZAddCaptain. The arrows are gone.
- No saved class changed.

1.0.2 (FZ-122, the author: "I need ESC to close down different modals and screens, for example the frame merchant, the captain
select should go back to the frames, etc. For all screens"):

- `Canvas.onEscape` gets every Escape that isn't typed into a line. True means something closed and the key is used up; false
  leaves it to the screen around it (the Manage screen closes, as the base game's tabs do). `FrameShop` and `DerelictScreen`
  leave on it.
- `FromZeroPage.back` goes back one step: what the mouse holds (`ModuleBoard`, `CabinBoard`), a click that waits for its second
  one (Sell, Destroy, a fitting's Remove, Dismiss, scrapping), the open list (`UpgradeBoard.picking`), then the page a button led
  away from (`trail`). A button that opens another page goes through `jump`, which adds to the trail; the tabs clear it. A new
  list, window or "click again" has to be added to its board's `onEscape`.
- A click that waits for its second one ends when a page opens (`disarm`), and a scrap also with any button.
- Dialogs: the Leave option gets Escape with `SetShortcut` in rules.csv or `setShortcut` in code. Without it a dialog has no Escape.
- To hold the mouse button in a test game: set `MOUSE_HELD` and add to `MOUSE_EVENTS` of `sst.agent.Input` with `game_exec`,
  then `game_mouse move`.

1.1.0 (FZ-123, the author graded a list of 27 synergies and took all but VIP lounge and Corner office: never add those two;
FZ-124, the author: "Getting a random drop of a mantle bore of fullerene spool is... RNG dependent, and the early game is brutal
... stacking metals into the mid tier, and ... rare metals into the high tier"):

- modules.json `synergies`: `desc` holds `{n}`, filled by `ModuleBoard.gives` with the number after research. `touchingRule`: a
  unique module by its rule instead of a family. `through`: the neighbor must itself be next to that family (Full chain). Scope
  `alone`: nothing next to it (Clear signal). Same frame only, as before.
- Research stats `synergies` (a share added to every good synergy) and `corners` (good synergies reach over a corner). Bad
  synergies never get stronger and never reach over a corner; a corner doesn't break Clear signal. Flat ones are floored to whole
  units (`Flotilla.plus`): Living decks +1 is +2 with both nodes. `Flotilla.partners` returns good or bad for the outlines.
- A synergy stays hidden in tooltips until you know every module it needs. With three or more, the module card shows names only.
- research.json ring `stock`: goods that open the tier, kept in `State.ringStock` (null in older saves). `Research.addStock` takes
  them from the cargo, then what the stores can spare; the last unit opens the tier at once. Not while a study for that tier is
  in the queue. The items' studies keep their points. Later tiers have no `stock`: they open with feats.
- `Research.bonus` is cached by the researched list and its size: in test code change the size and call it once between two sets.
- Example fleets, credits a month: -2,251, -638, 28,219 (Handshake), and the late one 81,651 with both nodes. The late fleet laid
  out for the most synergies, with helper modules, two years old and with both nodes: 109,594.

1.1.1 (FZ-124, the author: "lower it to 2500 then"): High tech's `stock` is 2,500 transplutonics (about 500,000 credits).
`Research.ringOpen` also counts a tier whose goods are all in, so lowering an amount opens it in a save that already paid that much.

1.2.0 (FZ-125, the author: "Right now building every module by hand takes so much time its unreal", then "Just make frame
merchants sell modules normally, but hike up the price 25%"): frame merchants sell modules.

- modules.json `merchants`: how many, the largest size by market size, what is never sold, `priceMult`. Only modules the player has
  the blueprint for. Prices are the build cost with the goods at base price, times `priceMult`.
- `Shop.modules` is null in saves from before 1.2.0 and in a new game before the first blueprints; `Merchants.update` rolls it then.
  A sold-out merchant has an empty list, which stays empty until the next stock.
- Never add damaged modules or repairs for them: built, seen in the test game and rejected by the author ("lets ditch the whole
  repair thing").

1.3.0 (FZ-81 Changes 4, the author: "One +1 base burn in midline" and "make the weight stuff from engines vs weight count "on top",
and not disturb the base burn ... sustained burn which now does 6x2 = 12 -1 = 11 burn"):

- The ships get the base burn; the extra burn (`Flotilla.burnChange`) is a flat bonus on the fleet's burn, `FleetRules.EXTRA_BURN`.
  The game's sum is (slowest ship + percent bonuses + flat bonuses) x multipliers. Sustained Burn is +100%, so it doubles the base
  only; Navigation and the like are flat too. Anything that adds up flat bonuses for "Base burn" has to leave `EXTRA_BURN` out.
- Go Dark and moving slowly go by the slowest ship, so by half the base burn. Silent drive still gives the ships twice the whole
  burn, extra burn included, and the flat bonus is off meanwhile.
- `f_burn` (Midline) and `f_abyss` (Shrouded) are base burn +1 each and share a row.

1.4.0 (FZ-126, the author: "I want research labs to accept AI cores at the start, but these cores are "eaten" after some time ... All
burn out after 3 months of research", then "I dont want to make alpha cores overpowered in research" and "Lower of the two"):

- Labs take every core without research (`Cores.allowed(Module)`); core integration nodes are for production modules only.
- modules.json cores: `research` (a share of what the lab makes a day with every other bonus) and `researchMax` (the most research a day
  one core adds); the lower one counts. `Research.labPerDay` is a lab without its core, `Flotilla.coreResearch` what the core adds.
  `Totals.research` leaves the cores out; use `Research.pointsPerDay` for the real number.
- `Module.coreDays` (save): days of research the core has worked. `Cores.burn` runs once a day from `Research.daily`, only when something
  in the queue got points and only for labs that make research; at `labCoreDays` (90) the core is gone, with a campaign message.
- A used core (`Cores.used`) never goes back to the cargo, or it would be as good as new: `Cores.set` and scrapping drop it, and the
  Modules page asks for a second click (`ModuleBoard.coreArmed`).
- A Nexus Relay's core that works in a lab wears down too (`Rares.coreHolder`), one day however many labs use it.

1.4.1:

- FZ-127, the author: "Make furniture less common ... Cut the drop rates by 60%": the four chances in cabin.json `finds` are 40% of what
  they were. The rarity weights stay. Landlordsector got the same cut for its own furniture.
- FZ-126, the author: "Just a notification "{} ai core has burned out" and it's auto-removed from the module": `Cores.burn` returns the
  ids that burned out, `Cores.burnedTexts` makes one line for each kind of core.

1.5.0:

- FZ-128, the author: "I want them to sell + frames ... I want frame merchants to have a bigger selection of frames - It's possible to never
  find a crate, only rafts": `Merchants.stock` lists one of every frame up to `maxTier(market)`, + frames too, unique ones never. No more
  random count (`baseListings` is gone). `Shop.everyFrame` (save) is false in older saves: `Merchants.update` adds the missing frames
  at once and keeps the first listing of each model.
- `FrameShop` rows are two lines high when 12 rows don't fit (1920x1080 at the game's default UI scale).
- `Catalog.sold(model)`: whether any merchant sells it; the frame research text (`Research.effectLines`) uses it.
- FZ-129, the author: "the raft... suuuucks ... maybe giving it a smaller stealth profile would be better?": Raft Stealth C to A. A second
  exception to "no tier I or II frame above C", next to the Spindle.

1.6.0:

- FZ-130, the author: "Start out each item at 100% power, lower the power a little bit, and increase the ceiling instead ... I want to avoid
  floats instead of integers": cabin.csv amounts are the numbers at 100%, whole ones only (anything else stops the game at startup), about 60%
  of what they were. Research `cabinPower` 0.5, 0.5, 1, 1, 2 makes 600%. `Effect.powered` rounds, at least 1.
- cabin.json `growth`: goods, contacts, command points and d-mods grow half as fast (350% at 600% power). All eight goods pieces together
  are about 31,000 credits a month at the start and 108,000 with every node, before tariffs. At full growth it would be 185,000.
- The author's numbers for goods at 100% and "at least like 20k minimum" for tariff refunds are in RuntimeCheck.
- `CabinWatch.month` gives only the goods there is room for (`room`), like `Stores.run`: 100 fuel on full tanks stopped the fleet at burn 0.
- Strip light: an effect for the leader ship in battle must never wait for something on the campaign map (`FLEET_WHEN`; RuntimeCheck).
- FZ-131, the author about the Colony item sockets card: "i have no idea what this means". A node that unlocks a rule says what you do, with
  what, and what you get. `Research.itemLines` lists the items from modules.json; the + on the Modules page names its item too.

1.7.0:

- FZ-132, the author: "do I need to research hauler M to get hauler L research available? It should be, if it's not." This takes back a part of
  FZ-79 ("research cannot have requirements", said about cabin furniture power). Rule: `needs` in research.json is only for the same thing in a
  bigger size, a higher tier or a higher level (44 nodes). Bonuses that add up (the Cabin and Trade branches, Assembly drones and the like) need
  nothing. Nothing may need a node with a `mod`, since `keepMods` would take it out too. RuntimeCheck `checkResearchSteps` holds all of this.
- `Research.missing(node)` is the text while a step is neither researched nor queued; the card, the tooltip and the Research button show it.
- `Research.waitsFor(entry)` looks only at entries ahead of it in the queue, so a later step queued alone before 1.7.0 goes on. A step that waits
  can't be moved to the front of the queue.
- `Research.dependents(entry)`: what is cancelled with it, never one that has progress. The x tooltip names them.

1.7.1:

- FZ-133, the author, about "Operations D ... +5%": "Shouldn't it be balanced for C?", with his numbers. captains.json Operations `work` is
  -15, -10, -5, 0, 5, 15, 25% from F to S (E was not in his list). Charisma was centered on C already and is unchanged, and so are the `steps`
  (fuel efficiency and maintenance grades), where D still does the same as C.
- `Captains.work(c, skill)` is one skill's own share, for its tooltip; `Captains.work(c)` is both together, for the modules.

1.7.2:

- FZ-134, the author: "delete E grade" (captains only; frames keep theirs). A save keeps a captain's grade as its place in captains.json `grades`,
  so E's place stays with `gradeWeights` 0, which means no captain has it. Never take a place out of a list by grade, or every saved captain
  moves up one. `CaptainDefs.settle(grade)` gives the next grade in use, `letters()` the ones in use.
- `Captains.settle` turns an E into a D on every load, for hired captains and those for hire. E's share of the rolls went to D.

1.8.0:

- FZ-135, the author, who had the Tier II frames research and couldn't buy a Barge: "Remove the drive bubble thing, only make the research the one
  thing keeping you from buying/building tier 2 frames." `Bubble`, frames.json `bubble` and `bubbleBurn` and the Fleet page's right column are gone
  (the 0.14.0 to 0.22.0 notes above about drive bubble classes, tiers and upgrades are history). What stops a purchase now: `Merchants.locked`
  (research), the frame limit, the price. An order also needs a yard that builds that tier.
- `State.bubbleClass` stays, unused: saves have it, and a save doesn't load when a field in it is missing from the class. RuntimeCheck holds it.
- Derelict and unique frames had no tier check in 1.8.0, as the drive bubble was the only one (see 1.8.1).
- One gate per thing: a second gate under another name reads as a bug.

1.8.1:

- FZ-136, the author on frames found in space: "Require the research". `Derelicts.locked(model)` is checked before the frame limit and the goods.
  A derelict needs the node that unlocks its model at a merchant (a plus frame: the next tier's), a unique frame its tier's node
  (`Catalog.researchedAs`). The screen, the text after the guards and the Intel entry all show it. Frames already in a fleet stay.

1.8.2:

- FZ-137, the author's leader ship said "Crew understrength" with 643 crew aboard and 517 needed. The game's order in a fleet sync: ship stats, crew
  handed out by `getMinCrew`, `onFleetSync` (FleetRules), then combat readiness from the crew. `strip` on Efficiency Overhaul raised the needed
  crew after the crew was handed out. `FleetRules.recrew` hands it out again whenever stripping changed what a ship needs.
- Anything in `onFleetSync` that changes a ship's needed crew has to set `recrew` too.

1.9.0:

- FZ-138, the author: "a button that switches the focus from metals to rare metals and vice versa". modules.json `altUses` / `altMakes` are a type's
  second goods (both refineries), `Module.alt` (saved) says which are on, `Module.uses()` / `makes()` give the ones in use: read those, not
  `type.uses` / `type.makes`, for a built module. The amounts add the same value a month either way (RuntimeCheck holds it within 5%).
- `Tick.stopped` and `ran` and the saved `productionStopped` are keyed by `Stores.kind`: the type id, with "+alt" for a module that is switched over,
  so one refinery without ore is said to have stopped while another works.
- FZ-139, the author: "I thought only the "extra space" are removed, like extra berthing, extra storage". `FleetRules.stripSpace` takes back only the
  cargo, fuel and crew space of a hull mod under Logistics, what that space cost (supplies, crew, fuel, sensor profile) and burn, as the fleet's burn
  comes from the frames. `strip` (everything outside combat) is left for frames.json `logisticsMods`: the Salvage Gantry and tow gear.
- The Build card (`ModuleBoard.detail`) has a fixed height: a longer line can push the cost onto the Build buttons. Mining Drone Bay (M) and Omega
  Suction Device (L) are the longest, with next to no room left. A line's third part is a shorter text for the card, its fourth the hover.

1.10.0:

- FZ-140, rules for Rule Book - Renewed 2.6.0 (its Oddisz's Mods tab). `RuleHooks` reads numbers from sector memory `$fz_rb_*`; a key that isn't
  there changes nothing. The names are the whole contract with that mod and never change. Any new code that reads a cost, a time, crew, research points,
  stability or an output has to go through the same method as the old code (`Type.cost()` / `work()`, `Node.cost()`, `Step.cost()`, `Yards.orderCost` /
  `orderDays`, `Perks.crewNeeded`, `Frames.limit`), never the raw field, or a rule misses it.
- `RuleHooks.test` stands in for the sector in RuntimeCheck (`checkRules`). `RuleWatch` refreshes the fleet when rules change and gives Trust Fund's
  frame once (`State.ruleFrameGiven`): it works without its research and without room in the frame limit.
- Selling never pays more because of a rule (`RuleHooks.worth` is at most 1).
- `Milestones` sets `$fz_ach_*` for data/config/achievements_renewed/achievements.csv. No code link to Achievements - Renewed. Never rename an `fz_*`
  achievement: finished ones are kept by id, and Rule Book's golden levels name them.

1.11.0:

- FZ-142, the author: "I want piloting to affect: fuel efficiency, stealth. Operations to be: Module production speed, module fabrication speed,
  Charisma to be research labs, stability, crew and berthing module efficiency." captains.json skills: `properties` (grade steps on the frame's
  grades), `effects` (name, unit, families, share by grade) and `stability`. Replaces every older note about Operations and maintenance or a work
  share for all worked modules. C is 0 everywhere and each grade beats the one below (RuntimeCheck), so Piloting's fuel and stealth steps differ.
- Quarters get Charisma per frame, `Captains.housing`, to the nearest whole crew. `moduleBonus` leaves them out: per module it would round away.
- A new module family needs a place in captains.json `effects` if a skill should work on it.
- FZ-141: page order on the From Zero tab is `FromZeroPage.Mode`, Research first. It still opens on Fleet the first time.
- FZ-143: `ModuleBoard.size` is the Build tab's size filter (a size rank, -1 for all), next to the search. Your modules has none.

1.12.0:

- FZ-144, the author: "I have a "hub" planet where I drop off all of my stuff, 10k metals etc, so I should be able to queue research directly from
  that, without having to pick up and move to inventory". `GamePlayer.storageMarket()` / `storage()`: the Storage submarket of the market whose dialog
  is open, only when the player has access to it and the port didn't turn the fleet away (`$tradeMode` NONE on the entity). `commodity`, `held` and `items` count it; paying takes from it first, then the cargo, then the
  frames' stores. Never read the fleet's cargo for a cost: go through `GamePlayer`. The pages say it with `where()`, `stored()` and `goesTo()`.
- What a payment took out of a storage is a `req/Taken` on the job (`Build`, `ResearchJob`, yard `Job`, all saved, null when nothing came from
  one). Pay inside `GamePlayer.pay(...)`, give back inside `giveBack(taken, ...)`: those goods go back to that storage and never into the cargo, or
  queueing at the hub and cancelling elsewhere would move goods for free. `Taken.entityId` is for abandoned stations, which aren't in the economy.
- `Module.coreFrom` / `itemFrom` are transient: only so that clicking through the cores at a hub doesn't leave them all in the cargo.
- Not covered: goods that came back when a build finished or was scrapped go to the stores and the cargo as before; Vaults of Knowledge research
  (`compat/VokResearch`) still takes its databanks from the cargo.

1.13.0:

- FZ-145, the author: "mining takes up most of my stores space, and I don't have an easy way to get rid of it without a trading post". His stores were
  full of ore and had no food, since `Stores.docked` buys only what there is room for. `Stores.gather` puts mined goods away: up to the good's maximum,
  never into the room other goods below their minimum need (`Stores.missing`), the rest of a good with a maximum to the cargo hold.
- `Stores.spill` (daily, before `Extraction`) moves what is above a maximum to the cargo hold, production's goods too. Neither does it while
  `Stores.selling()`: a crewed Trading Post keeps those goods for sale.
- This replaces "goods never cross between the stores and the cargo" of 2026-12-12 for goods above a maximum. Still nothing is moved by hand.
- Production doesn't leave that room free: a module without inputs (Organics Farm) can still fill the stores when its good has no maximum.

1.13.1:

- FZ-146, the author: "Base burn is increased by sustained burn, and that +1 from skills etc is not." The Fleet page's Base burn is `FleetRules.lastBase` and
  nothing else (6 plus research). Extra burn is everything flat on the fleet's burn: `Flotilla.burnChange` plus `FleetRules.otherBurn` (Navigation, Emergency
  Burn, ...), each by its name in the tooltip. This replaces "Base burn (plus the fleetwide flat bonuses such as skills)" of 0.11.1. Display only.

1.13.2:

- FZ-147: `Research.dropPointless` (daily, and when the Research page opens) ends a study whose tier is already open (its feat, or a rule) and gives
  back what it took, whatever its progress. Cancelling by hand still gives nothing back after progress.

1.13.3:

- Speed only, no numbers changed: the totals, every module's effect and the 38 production items came out the same as in 1.13.2 on a fleet of 28 frames
  and 544 modules. `Flotilla`'s totals find the modules once and reuse them, `Production.Offer` and the module views do the same for one drawing of a page.
- `Perks.unmanned(f, m, auto)` takes the automation the caller already has: don't look it up again for each module.

1.14.0:

- FZ-150, the author: "I want to get rid of captains. I want to convert foremen into captains." 13 captains, each on one world, hired once in the comm
  directory there; no random captains, skills, grades, pay or Foremen page. Everything above about foremen, Piloting, Operations, Charisma, headhunters and
  captain traits is history. Colonies build frames alone.
- Every captain has a "Piloted Frame effect" (only the frame they command) and a "Fleet-wide effect" (every frame, while they command any). These two names are
  the author's. Texts, prices and numbers: captains.json; the rules: `captains/Captains.java`, one method for each thing an effect touches. RuntimeCheck compares
  the numbers in the texts with `numbers`. Another captain needs a constant, its methods and a portrait, not a new kind of data.
- A captain's message goes through `Captains.say`: the game runs campaign messages through String.format, so a bare % in one breaks it.
- FZ-152: fittings sit next to the captain's portrait, one a frame, two with Scrapjaw Nyx. Dual-Purpose Decks give `Flotilla.specializations` a second set
  bonus: read that list, not only the first. Solar Shielding is added up over the frames (30% each) on every ship's `CORONA_EFFECT_MULT`.
- FZ-153: frames.json `frameLimit` 3, h_cap0 in Low tech adds one, 8 at most. Four projects (`captain` effects) only work on frames with a captain.
- FZ-155: Core cooling I, II, III: lab cores last 180 days, 360 days, for good (`Cores.labCoreDays`, `Cores.last`).
- FZ-149: colony items make 50% more (Corrupted Nanoforge 20%), the author's numbers. Example fleets, credits a month: -2,251, -638, 34,479 and the late one
  133,579 without captains, about 172,000 to 200,000 with eight of them. That is above his old "~100k at most", and he chose to keep it (2027-01-01, "Keep the income"): these
  numbers are the new limit. Measure again after any change to production, and ask him before going past them.
- A list that grows needs a look in the test game at its full length: the fittings list with 12 entries and the longest captain's text both ran out of their
  boxes. Fittings scroll (`UpgradeBoard.scroll`); captain cards are `CARD_H` high, room for five lines.
- Speed: `Frame.grade` works out only the grade asked for, unless Old Ione has commanded the frame for a year.

1.15.0:

- FZ-157: Rule Book - Renewed's Diploma Mill and Top of the Class write `$fz_rb_captain_mult` (0, 0.5, 0.75, 1.25, 1.5 or 2). `Captains.power()` is that number
  and `Captains.n` gives every number of an effect as strong as it is now: read numbers through it, never `Def.n`. At 0 `commands` and `fleetWide` say no.
- A new effect or captain has to work and read right at all of those. Texts in captains.json take numbers as `{key}` or `{key%}` (`Captains.word`), and
  `less`, `more`, `most` hold another wording where the normal one can't say it. Show `Def.pilot()` and `Def.fleet()`, never the raw text. To read all of them:
  set FZ_CAPTAIN_TEXTS=1 and run `gradlew checkRuntime`.
- What can't get stronger stays: Rusk's Module Fabs already need no crew. Nyx's sizes and fittings and Kessler's levels are whole numbers, never under 1.
- Crew a module on a frame needs is `Perks.crewNeeded(frame, module)`; the one with only a type is for types and modules in the stock.

1.16.0:

- FZ-156: six captains from other mods, two each from UAF, Domain Phase Lab and Sephira Conclave. `mod` in captains.json keeps them out of the game without
  that mod. `faction` and `minRel` are the relationship they ask for before they can be hired.
- A captain from another mod is painted from that mod's own portraits, never the base game's (the author's rule). Sephira Conclave people are masked or
  helmeted, in its realistic look, not its anime one. Compare the new picture with the mod's own at 128 px: one came out as a near-copy and was thrown away.
- Isaura's extra good trait is stored on the order (`Job.goodTraits`) when it's placed. Frames built at colonies have no random bad traits.
- Income with the late example fleet and eight captains stays under the limit: 199,242 a month at most (Varro with Hana among the other seven).

1.16.1:

- FZ-156: the author found 66 with the Conclave too much and asked for 33, and for Isaura and Caspian to be a bit stronger: an Alpha Core on Isaura's frame
  (Beta at 0.75, Gamma at 0.5 of the captain rule), and 100% and 50% for Caspian.
- `Rares.captainCore` also stands in for a core as good as Isaura's, so an Alpha Core in a lab on that frame doesn't wear down. An Omega Core still works and wears.
- Income, late example fleet: Caspian 156,449 a month with seven others, 173,160 after a win; Isaura 146,875 and 164,815. Trying every captain on every
  frame, one after another, the best is 199,717 after a win, with neither of them in it: the limit holds.

2.0.0:

- FZ-158, the author: "a scrollable list instead of up/down thing ... hover over the skills to find out what it does ... icons for the skills that they
  have and have dedicated slots". `CaptainBoard.Bar` scrolls both lists (the Captains page and the one on the Frames page) by whole rows. A card shows no effect
  text: `slot` puts it in the tooltip, for hired captains with `now(c)`.
- Skill icons: settings.json graphics `fz_captain_skills`, `<captain id>_pilot` and `_fleet`, 72 px files in graphics/from_zero/skills. Blue for the Piloted Frame
  effect, green for the Fleet-wide effect, in the look of the base game's skill icons. RuntimeCheck fails when one is missing: a new captain needs two.
- Small icons are painted as one sheet and cut (the author's idea, against Gemini's limit): a 3x3 layout with magenta gaps, an approved icon and a sheet of the base
  game's icons attached. Sheets in art-source/skills.
