# From Zero

A Starsector mod. You start the game with one small ship of your own: a single gun, no shield and weak
engines. Over the campaign you turn it into a capital ship, and you build the fleet that keeps it flying.

![A frame and its modules](screenshots/1-modules.jpg)

## Your leader ship

It's the ship you fly. There are 14 designs, each built around the last one. An upgrade costs credits and
materials, and you also need to have won battles, explored star systems and so on. If you lose the ship, you
can pay to get it back. It has a captain's cabin that you can furnish, and every piece gives you a bonus.

![The leader ship in a battle](screenshots/2-battle.jpg)

## Frames instead of freighters

Freighters, tankers and liners don't carry anything with this mod, and combat ships carry half. Your cargo,
fuel and crew go on frames: big civilian hulls that travel with your fleet and stay out of battles. Each frame
is a grid that you fill with modules, and some modules work better next to each other. You start with two small
frames and can have up to eight.

![Eight frames](screenshots/3-fleet.jpg)

## What your fleet can make

- **Goods:** food, metals, supplies, fuel, domestic goods and drugs
- **Raw materials:** ore, transplutonic ore and volatiles from planets, asteroid belts and nebulae
- **Modules:** over 60 different ones for your frames
- **Research:** over 130 projects, using points from your labs
- **Ships, weapons and fighters:** anything you have the blueprint for, once you have a Nanoforge

Many modules need crew, and the crew needs food. There are also 13 captains you can hire around the Sector, each
with one effect for the frame they command and one for your whole fleet. United Aurora Federation, Domain Phase Lab
and Sephira Conclave each add two more.

More pictures are in [screenshots](screenshots).

## What you need

Starsector 0.98.5a, LunaLib, OddiszCommons and MagicLib. It doesn't work together with Nomad Flotilla.

Everything is on the From Zero tab of the Manage screen (Y). In LunaLib you can turn off the leader ship or
the frames, and change how much civilian and combat ships carry. With Console Commands installed you also get
a few FZ commands for testing.

## Building

`./gradlew releaseZip` builds against the game set in `gradle.properties` (`starsectorPath`) and
`../OddiszCommons/jars/OddiszCommons.jar`, runs the checks and writes `FromZero.zip`.

## License

CC0 1.0 Universal, see `LICENSE`.
