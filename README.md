# From Zero

A Starsector mod. You start every game with your own tier 0 leader ship: one small gun, no shield and
weak engines. Only one exists, and it is never gone for good.

Next to it you build a flotilla of civilian frames: bought from frame merchants in comm directories, or
built by frame-wright crews at your colonies with Heavy Industry, and improved one grade at a time. Each frame
is a grid of square cells; modules (haulers, fuel tanks, berthing, quarters) are shaped pieces you drag onto
it and turn, run by embarked crew, with bonuses for modules that touch. The flotilla carries your fleet's
cargo, fuel and crew instead of freighters, tankers and liners: your civilian ships carry nothing and your
combat ships half (LunaLib switches), and its weight burns fuel and shows on sensors. All of it lives on the
From Zero tab of the Manage (Y) screen.

Needs Starsector 0.98.5a, LunaLib and OddiszCommons. Cannot be used together with Nomad Flotilla.

## Building

`./gradlew releaseZip` builds against the game set in `gradle.properties` (`starsectorPath`) and
`../OddiszCommons/jars/OddiszCommons.jar`, runs the checks and writes `FromZero.zip`.

## License

CC0 1.0 Universal, see `LICENSE`.
