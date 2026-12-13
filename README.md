# Pirate Plunder Chest Hunter

A top-down arcade game built in **Java (Swing)** for Purdue CS. You command a
pirate ship sailing across a large, randomly generated ocean world, hunting
for hidden treasure chests while dodging drifting seaweed, rocks, and
chasing enemy ships.

**What's in the game**

- A world 4× the viewable screen (3200×2400 px) with a scrolling camera and a
  live minimap (bottom-right) so you can find your way.
- **Treasure chests** — collect them by sailing over them *or* by shooting
  them with your cannon. Clear all chests to finish a level.
- **Compass power-up** (the twist) — for 3 seconds a compass in the bottom
  left points you toward the nearest chest.
- **Reef walls** — randomly generated, impassable stone (the layout is
  flood-fill validated so the chest is always reachable); seaweed, rocks,
  hearts, and enemy ships spawn on open water.
- **3 levels**, each harder: level 2 speeds up the enemies, level 3 rations
  you to 10 cannon shots.
- Enemy ships that chase you and fire back (their volleys are blocked by
  reefs, and they route around stone via BFS).

## Requirements

- **Java JDK 17 or newer** (verified on OpenJDK 25). No other dependencies —
  the game uses only the standard `java.awt` / `javax.swing` libraries.
- The JUnit 5 console runner jar
  [`junit-platform-console-standalone-1.14.3.jar`](junit-platform-console-standalone-1.14.3.jar)
  is already committed to the repo root, so nothing needs downloading.
  (If you want your own copy, grab it from
  <https://github.com/junit-team/junit5/releases/tag/r5.14.3>.)

All the hand-drawn PNG sprites live in their folders (`pirateSprite/`,
`enemyShipSprite/`, `treasureChestSprite/`, `compassSprites/`, etc.) and are
loaded relative to the working directory, so **run the commands from the
project root**.

## Build & run

From the project root:

```sh
# 1. Compile all sources into ./out
javac -d out Main.java GamePanel.java EntryPanel.java PixelSprite.java \
      FloatingSprite.java ChestSprite.java CannonballSprite.java \
      EnemyShipSprite.java EnemyBallSprite.java CompassSprite.java \
      GameLogic.java ReefGrid.java Sprite.java

# 2. Launch the game
java -cp out Main
```

The entry screen appears first; click **START** to begin a voyage
(every START press builds a fresh, randomly seeded world).

## Controls

| Key | Action |
| --- | --- |
| `W` / `A` / `S` / `D` | Sail up / left / down / right (diagonals included) |
| `←` / `→` | Mirror the ship's facing (cannon fires in the facing direction) |
| `SPACE` | Fire a cannonball (10-tick cooldown; rationed to 10 shots on level 3) |
| `HOME` button (top right) | Return to the entry screen |
| DEMO SKIP button (top right) | Skip to the next level (demo aid) |

## Run the tests

The gameplay rules live in headless classes ([`GameLogic.java`](GameLogic.java),
[`ReefGrid.java`](ReefGrid.java)) and are covered by 69 JUnit 5 tests in
[`GameLogicTest.java`](GameLogicTest.java):

```sh
# Compile the test against the JUnit jar (after building into ./out)
javac -cp "junit-platform-console-standalone-1.14.3.jar:out" -d out GameLogicTest.java

# Run the suite headlessly
java -jar junit-platform-console-standalone-1.14.3.jar execute \
     --class-path "out:junit-platform-console-standalone-1.14.3.jar" \
     --select-class GameLogicTest
```

All runs are deterministic via a seeded `Random`.

## Project layout

| File | Purpose |
| --- | --- |
| [`Main.java`](Main.java) | Entry point; card layout flips between entry and game screens |
| [`EntryPanel.java`](EntryPanel.java) | Title screen with START / instructions |
| [`GamePanel.java`](GamePanel.java) | Swing rendering, input, game loop (thin shell over the logic) |
| [`GameLogic.java`](GameLogic.java) | Headless rules engine: movement, cannon, damage, levels, spawning, camera |
| [`ReefGrid.java`](ReefGrid.java) | Reef wall grid: generation, connectivity check, BFS routing, sight lines |
| `PixelSprite` / `Sprite` | Nearest-neighbor scaled hand-drawn sprite base class |
| `FloatingSprite` | World-anchored bobbing/drift/sway entity base (seaweed, rocks, …) |
| `ChestSprite`, `CompassSprite`, `EnemyShipSprite`, `CannonballSprite`, `EnemyBallSprite` | Entity sprites |
| [`GameLogicTest.java`](GameLogicTest.java) | 69-test JUnit 5 suite over the rules engine |
| [`GAME_CHANGES.md`](GAME_CHANGES.md) | Full session-by-session change log |
| [`Decisions.md`](Decisions.md) | Design notes and decomposition table |
