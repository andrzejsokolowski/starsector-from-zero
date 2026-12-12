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
Claude Information pages. Assume a fresh save: no migrations for older saves.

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
  market with a spaceport or station, fee = hull, weapons and wings at base value, at least 1,000). As a
  `ColonyInteractionListener` it takes a sold leader ship off the market so only one ever exists (storage
  keeps it).
- `hullmods/LeaderCore` - hidden hull mod `fz_leader` built into every leader hull: always recoverable (as
  Reinforced Bulkheads), 0% max CR on all of them when a fleet holds more than one.
- `ui/FromZeroPage` - the From Zero tab on the OddiszCommons Manage screen (`Manage.addPage` in the mod plugin),
  with the pages Leader, Frames and Yard. `ui/Canvas` is a trimmed copy of Landlordsector's: it draws and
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
  (decompiled `FleetData.syncIfNeeded`). For the player's fleet it strips the Logistics hull mods (read by UI
  tag, plus `repair_gantry`) off campaign stats, multiplies civilian cargo and fuel by 0 (crew space down to
  min crew, salvage bonus 0) and combat cargo and fuel by 0.5, and adds the flotilla's space as flat bonuses on
  the leader ship (else flagship, else any combat ship), divided by the stat's multipliers so it counts in full.
- `Settings` reads LunaLib (data/config/LunaSettings.csv): `fz_crewUnit`, `fz_civilianOff`, `fz_combatHalf`,
  `fz_logisticsModsOff`.
- `FromZeroModPlugin` refuses to start next to Nomad Flotilla (`nomadic_fleet`).
- `ui/ModuleViews`: the Modules column of the Frames page and the Crew page. Module pictures: graphics
  category `fz_modules`, graphics/from_zero/modules (160 px), made in Gemini (`process_frames.py --module`).
