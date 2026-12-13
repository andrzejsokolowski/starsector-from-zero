# From Zero

A Starsector mod. You start every game with your own tier 0 leader ship: one small gun, no shield and
weak engines. Only one exists, and it is never gone for good.

Next to it you build a fleet of civilian frames: bought from frame merchants in comm directories, or
ordered at your colonies with Heavy Industry (Orbital Works builds better ones), by the colony's yard or by frame-wright foremen you hire, each with a bonus of their own. Each frame is a grid of
square cells painted on its picture; modules (haulers, fuel tanks, berthing, quarters, module fabricators)
are shaped pieces you build at a fabricator, drag onto a frame and turn, with bonuses for modules that touch and for frames given to one kind of module.
The frames carry your fleet's cargo, fuel and crew instead of freighters, tankers and liners: your civilian
ships carry nothing and your combat ships half (LunaLib switches); their weight burns fuel and shows on
sensors, and every frame costs supplies by its own maintenance. The fleet moves at the burn of its shared drive bubble: tugs push it, weight
slows it. All of it lives on the From Zero tab of the Manage (Y) screen; Console Commands gets a few FZ test
commands.

Needs Starsector 0.98.5a, LunaLib and OddiszCommons. Cannot be used together with Nomad Flotilla.

## Building

`./gradlew releaseZip` builds against the game set in `gradle.properties` (`starsectorPath`) and
`../OddiszCommons/jars/OddiszCommons.jar`, runs the checks and writes `FromZero.zip`.

## License

CC0 1.0 Universal, see `LICENSE`.
