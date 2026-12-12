# Pirate Plunder Chest Hunter — Change Log (Entry Screen + Skeleton Rewrite)

## ⚠️ SUPERSEDED (December 11, 2026) — Top-down ocean rewrite

Sections 1–7 below describe the original "catch falling treasure" design and
are now **out of date** except where noted. The latest session changed:

### 1. Controls: WASD + arrow flip + SPACE cannon

- **W/A/S/D** sail the ship in any direction (diagonals included) at
  `SHIP_SPEED = 6` px/tick, clamped to the **map** edges (not the screen).
- **LEFT/RIGHT arrows do NOT move the ship** — they mirror the hull art along
  its vertical axis (`PixelSprite.setFlipped(boolean)`). The sprite draw now
  applies an `AffineTransform` scale(−1, 1) about the sprite center, keeping
  nearest-neighbor pixel scaling. Facing persists until the other arrow is
  pressed (default = facing right, unflipped).
- **SPACE** (on `keyPressed`, with a `FIRE_COOLDOWN_TICKS = 10` gate):
  - plays the `pirateSpriteShoot` animation **once** as a one-shot:
    `resetFrame()` rewinds to frame 0, and the firing frames stay on screen
    for `SHOOT_ANIM_TICKS = 12` ticks (3 frames × 4 ticks/frame) before the
    normal `pirateSprite` animation returns. The catch-a-chest flash is gone.
  - spawns a `CannonballSprite` at the cannon's muzzle
    (`ship.x ± width*0.32`, side chosen by the flip state) that flies
    horizontally at `CANNONBALL_SPEED = 14` px/tick in the facing direction.

### 2. Top-down ocean — nothing falls from the sky anymore

- The side-view water line, seabed strip, and all downward motion are gone.
- `FallingSprite.java` was **deleted** and replaced by `FloatingSprite.java`:
  a `PixelSprite` anchored in **world coordinates** that bobs in place and
  drifts slowly (seaweed) with an added `bounce(worldW, worldH, margin)`
  helper so hazards ricochet off the map edge instead of leaving.
- `ChestSprite` no longer falls: constructor is now `(x, y, size)` — no `vy`,
  no `update()`/`isOffScreen()`; it just bobs where it floats.
- `GamePanel.drawOcean()` paints a top-down sea: deep blue base
  (`#0e4a7c`), translucent swell bands, and a lattice of rippling surface
  glints, all anchored in world space so they scroll with the camera.
- Rocks/seaweed are static or slow-drifting obstacles you sail into; hearts
  and compasses bob on the surface. Hazards still cost a life (shield and
  invulnerability blinking unchanged); chests are +10 whether collected by
  sailing over them **or shot with a cannonball** (bullets also destroy
  hazards).

### 3. The map is 4× the viewable area (camera scrolling)

- `WORLD_MULT = 4` → world is `4*panelW × 4*panelH` px (3200×2400 at default
  800×600). The panel size is read live, so resizing grows the map too.
- The `GamePanel` keeps a camera `(camX, camY)`: the ship stays centered and
  the camera is clamped to `[0, worldW − viewW] × [0, worldH − viewH]`, so
  you see map edges at the borders. All entities store **world** coords;
  drawing converts with `toScreenX/Y` (a simple minus-camera translation —
  `Graphics2D` itself is never transformed).
- Because of this, `PixelSprite.draw()` **no longer writes back** the passed
  xx/yy into `this.x/this.y` — the sprite's fields hold world position and
  the arguments are the screen position. (Section 5's bullet about write-back
  is obsolete.)
- `seedWorld()` waits until the panel has a real size (`worldSeeded` flag
  checked in `update()`): 40 scenery sprites (rocks/seaweed, static, scale
  3–4), 14 chests, 22 hazards, 6 power-ups scattered over the whole map,
  ship starts at world center. Ongoing spawns are capped
  (`MAX_CHESTS 16`, `MAX_HAZARDS 40`, `MAX_POWERUPS 8`); chests spawn within
  ~1.5 screens of the ship so the huge map stays findable.
- Scenery patches are frozen on their first frame via the new
  `PixelSprite.setAnimate(false)` flag (no frame cycling for static decor).
- **Minimap** (`drawMinimap`, bottom-right, 160 px wide): whole world
  scaled down with chest dots (gold), hazard dots (red), the view rectangle
  (white outline) and the ship dot — navigation aid for the 4× map.
- `resetGame()` re-seeds the world, recenters the ship, clears cannonballs.

### File inventory now

| File | Status |
| --- | --- |
| `GamePanel.java` | **Rewritten** (top-down, camera, WASD/flip/SPACE) |
| `PixelSprite.java` | **Extended**: `setFlipped/isFlipped`, `resetFrame`, flip transform in `draw`, no position write-back |
| `CannonballSprite.java` | **New** — straight-line projectile w/ smoke streak |
| `FloatingSprite.java` | **New** — replaces `FallingSprite.java` (deleted) |
| `ChestSprite.java` | **Rewritten** — stationary bobbing chest, screen-space draw |
| `Main.java`, `EntryPanel.java`, `Sprite.java` | Unchanged |

### Build & run (updated command)

```
javac -d out Main.java GamePanel.java EntryPanel.java PixelSprite.java FloatingSprite.java ChestSprite.java CannonballSprite.java Sprite.java
java -cp out Main
```

Verified this session: compiles clean (only the pre-existing `serial`
lint warnings); an 8-second GUI launch produced no exceptions.

---

## ⚓ Session 2 (December 11, 2026) — bobbing, one hidden chest, seaweed slow-down

### 1. Ship bobbing

- `PixelSprite` bob amplitude now scales with sprite height
  (`max(3, scaledH * 0.06)` ≈ 8px for the 128px ship, step 0.11) instead of a
  fixed 3px.
- The ship (and firing) sprites were constructed with `bobbing=false`; they are
  now `true`, so the hull visibly rocks on the swell while sailing.

### 2. Water line is scattered, not a grid

- `drawOcean`'s glint lattice (64px grid with modulo jitter) is gone. `seedWorld`
  now fills a `glints` list of ~`worldW*worldH/13000` entries
  `{worldX, worldY, length, phase}` at fully random positions; each white dash
  ripples on its own sine phase with random length/position drift.

### 3. One hidden treasure chest with a sprite + opening animation

- New PNG asset folder **`chestSprite/`** (6 frames, 32×32, `sprite_chest0..5`):
  closed chest → 4 lid-raising frames → open chest with gold and sparkles.
- `ChestSprite` **rewritten to extend `PixelSprite`** (loads `chestSprite/`,
  bobs, frozen closed frame until touched). `startOpening()` plays the lid
  one-shot at 4 ticks/frame, holds the open frame 40 ticks, then
  `isOpenedAndDone()` lets the panel retire it. Chest is `scale 3` → 96px,
  matching the old `CHEST_SIZE`.
- `seedWorld` places **exactly one** chest at a random corner zone (6–18% or
  82–94% of world in each axis, i.e. far from the center start), plus 3 static
  rock patches nearby to camouflage it. All chest respawning removed.
  Touching or shooting it = `startOpening()` + **+100** score (once).
- Minimap deliberately **does not** show the chest (it is the hidden goal);
  hazards/seaweed dots remain.
- `PixelSprite` gained `setFrameIndex(int)` for one-shot animations.

### 4. Hull flips with A/D

- Pixel inspection proved the unflipped hull art **faces LEFT** (cannon/sail
  tip lean left, muzzle flash in `pirateSpriteShoot` fires left). So:
  `A`/LEFT → `setFlipped(false)`, `D`/RIGHT → `setFlipped(true)` (flip now
  happens on horizontal sailing, arrows kept as bonus).

### 5. Cannonball fixes

- Direction was backwards (`dir = flipped ? -1 : 1` with left-facing art): now
  `dir = flipped ? +1 : -1` so the ball leaves the visible muzzle.
- Speed `14 → 9` px/tick.
- `CannonballSprite.draw` no longer writes screen coords back into `x/y` (the
  old write-back corrupted world position every repaint, and with the camera
  moving it could teleport/cull the ball early). Removal now happens when the
  ball crosses the **screen** edges (`±40`), so it stays visible until the
  screen edge (or world edge first).

### 6. Seaweed on intervals, slows the ship 4s

- Seaweed removed from `hazards`/`addRandomHazard`; new `seaweeds` list +
  `addRandomSeaweed`. One frond sprouts at a random world spot every
  `SEAWEED_SPAWN_TICKS=60` ticks (~4s, +0–30 jitter), cap `MAX_SEAWEED=12`,
  plus 4 seeded at start. They drift/bounce like before, are drawn, are
  shootable (cleared by cannonballs), and show as green minimap dots.
- Touching seaweed sets `slowTicks = SLOW_TICKS = 63` ticks (~4s):
  ship speed × `SLOW_FACTOR = 0.35`, green wisp overlay on the hull, and a
  "SEAWEED SLOWED Ns" HUD line (below the shield line). No life lost.

### 7. Constants removed/changed

- Removed: `MAX_CHESTS`, `CHEST_SIZE` (→ `CHEST_SCALE = 3`).
- Added: `SLOW_FACTOR=0.35`, `SLOW_TICKS=63`, `CHEST_SCALE=3`,
  `MAX_SEAWEED=12`, `SEAWEED_SPAWN_TICKS=60`. `CANNONBALL_SPEED=9`.
- New fields: `seaweeds`, `glints`, `slowTicks`, `spawnTimer`.

### 8. Verification this session

- Clean compile of all 7 sources; 10-second GUI launch, zero exceptions.
- Headless logic test (`/tmp/LogicTest.java`, package-private access):
  chest one-shot open sequence timing, ship bob travel ≈14px, cannonball
  negative-vx travel — all passing.

## the task asked of AI
scrap the code that is the main game right now, create a new game similar structure to that example, and use the sprites in the folders in the code. use the entry screen BG as the first screen that a user sees. place buttons on the two buttons in the image, start and instructions. Clicking that button takes the user to the main game screen which is yet to be made


> Purpose of this file: a complete, code-free record of the last rewrite so I
> can recall the architecture, coordinates, and design decisions later without
> reopening any `.java` files.

## 1. What was scrapped

The previous "main game" was the demo ducky example. All three demo sprites
were removed and their files replaced:

- `yellow_ducky.png`, `horse_ducky.png`, `train_character.png` are **no longer
  referenced anywhere** in the code. (The files still sit in the project root;
  they are just unused now and safe to delete whenever.)
- `Main.java`, `GamePanel.java`, and `PixelSprite.java` were fully rewritten.
- `Sprite.java` (the interface) was **kept unchanged** — it still declares
  `draw(Graphics2D, double x, double y, int frameW, int frameH)`, `getX()`, `getY()`.

## 2. Current file inventory

| File | Role | Status |
| --- | --- | --- |
| `Main.java` | App entry point, owns the `JFrame` and the screen switching | Untouched |
| `EntryPanel.java` | First screen the user sees: background art + click zones | Unchanged |
| `GamePanel.java` | Main game screen: full gameplay loop | **Rewritten (was placeholder)** |
| `FallingSprite.java` | PixelSprite + downward velocity + kind tag | **New file** |
| `ChestSprite.java` | Procedurally drawn treasure chest (no PNG art yet) | **New file** |
| `PixelSprite.java` | Animated multi-frame PNG sprite | Unchanged |
| `Sprite.java` | Interface | Untouched |

## 3. Screen flow / architecture

```
JFrame "Pirate Plunder Chest Hunter"  (800x600, centered)
  └── JPanel root, CardLayout
        ├── card "entry"  → EntryPanel   (shown first)
        └── card "game"   → GamePanel    (shown when START clicked)
```

- Switching happens by `((CardLayout) root.getLayout()).show(root, "game")`.
- `GamePanel` is built **once** up front, so the animation timer keeps running
  in the background on the entry screen (cheap; harmless).
- `EntryPanel` talks back to `Main` through a nested interface
  `EntryPanel.EntryActions` with two methods: `onStart()` and `onInstructions()`.
  This avoids `EntryPanel` needing to know about `CardLayout`.
- `onInstructions()` currently pops a `JOptionPane` message dialog titled
  "How to Play" with placeholder text. It does **not** change screens yet.
- After clicking START, `gamePanel.requestFocusInWindow()` is called so the
  game screen can receive keyboard input later.

## 4. Entry screen details (`EntryPanel.java`)

- Loads `Entry Screen BG/Pirate Plunder Chest Hunter.png`
  (note the **spaces** in both the folder and file name).
- Native art resolution: **1920 x 1080**. Constants `DESIGN_W`/`DESIGN_H`
  hold this and are what all button math is expressed against.
- Painting: background is scaled with `min(panelW/imgW, panelH/imgH)` so the
  aspect ratio is preserved and the image is **centered** with letterbox bars.
  Fallback panel background is deep ocean blue `RGB(9, 42, 71)`.
  Interpolation hint is `BILINEAR` for the scaled artwork.
- There is **no Timer and no `paintComponent` sprite loop** here — it only
  repaints when Swing asks. Buttons are drawn *in the artwork*, not by code.

### Button click hot-spots

There are **no real `JButton`s.** The buttons are invisible rectangular
mouse hot-spots layered over the artwork, authored in the image's native
1920x1080 coordinate space and then transformed to actual panel pixels by the
private `scaled(Rectangle2D)` helper (same fit-and-center math as painting, so
they track the image at any window size).

| Constant | x | y | width | height | Action |
| --- | --- | --- | --- | --- | --- |
| `START_SPOT` | 731.5 | 714.4 | 288.1 | 137.2 | `actions.onStart()` → switch to game card |
| `INSTRUCTIONS_SPOT` | 25.6 | 44.4 | 267.0 | 127.1 | `actions.onInstructions()` → dialog |

- Coordinates came directly from the user, who measured them on the artwork.
- The START button's y (714.4) puts it low-center; INSTRUCTIONS sits in the
  **top-left corner** (25.6, 44.4). Both are constants near the top of the
  file — adjust there if the aim is off.
- `MouseHandler` (nested `MouseAdapter`) does two things:
  - `mouseClicked` → hit-test both scaled rectangles, fire the matching callback.
  - `mouseMoved` → set `HAND_CURSOR` while over either hot-spot, else default.
- **Known limitation:** the START button art is rotated −7° (user-provided).
  Swing hot-spots are axis-aligned, so the real rectangle is an axis-aligned
  bounding approximation. Clicks in the extreme tilted corners may miss.
  Fix later if needed by hit-testing a `Path2D` polygon instead of a rectangle.

## 5. Sprite system details (`PixelSprite.java`)

Biggest behavioral change: sprites are now **folder-driven animations** instead
of a single PNG.

- Constructor: `PixelSprite(String directory, double x, double y, int scale)`
  plus an overload with a trailing `boolean bobbing` flag.
  `directory` is the sprite folder path, e.g. `"pirateSprite"`.
- `loadFrames(File dir)` lists every `.png` in the folder and sorts them by
  `trailingNumber(name)` — a helper that scans the string and keeps the **last
  run of digits** it finds (e.g. `sprite_MahimaPirateShip3.png` → `3`). This is
  what makes `0,1,2,...5` play in the right order rather than alphabetically.
- All source art in every folder is **32 x 32 px**.
- Drawing behavior:
  - Frame advances every `ticksPerFrame = 4` repaints; `frameIndex` wraps with
    `% frames.size()`.
  - Visible size = `32 * scale`. Game uses `scale = 4` → 128x128 on screen.
  - Sprites are drawn **centered on (x, y)** (offset by `-w/2`, `-h/2`).
  - `KEY_INTERPOLATION = NEAREST_NEIGHBOR` is set to keep pixel art crisp.
  - If `bobbing` is true, `bobStep += 0.08` each draw and y shifts by
    `sin(bobStep) * 3` px — a subtle floating motion.
  - `draw()` writes back `this.x/this.y` from the arguments (inherited from the
    original demo design), so `GamePanel` is the source of truth for position.
- Added accessors the game layer will want later: `setX`, `setY`,
  `getScaledWidth()`, `getScaledHeight()`.
- `Sprite.java` interface was **not** changed, so `PixelSprite` still only
  implements the original three methods; the extra setters are `PixelSprite`-only.

## 6. Main game screen (`GamePanel.java`) — now a real game

The placeholder is gone. The game loop is a fixed-step `javax.swing.Timer` at
`TICK_MS = 64` ms; each tick runs `update()` then `repaint()`.

### Core loop (`update`)

- **Gated**: skips ticks while `!isShowing()` (entry screen visible) or after
  game over, so the world doesn't advance behind the entry card.
- `moveShip()` → `spawnEntities()` → `moveEntities()` → `handleCollisions()`,
  then decay counters (`shootTicks`, `invulnTicks`, `shieldTicks`).

### Controls

- `KeyHandler` (nested `KeyAdapter`) keeps a `Set<Integer> keysDown` for smooth
  held-key movement: **Left/Right arrows or A/D**, `SHIP_SPEED = 8` px/tick,
  clamped to the panel edges.
- **ENTER** restarts after game over (`resetGame()` clears everything, back to
  3 lives).

### Entities

| Thing | Class | Folder / art | Effect |
| --- | --- | --- | --- |
| Player ship | `PixelSprite` | `pirateSprite` + `pirateSpriteShoot` (both at same x, y = 80% of height) | firing frames swap in for ~8 ticks per chest caught |
| Chest | `ChestSprite` | **procedural drawing** (no PNG folder exists) | +10 score |
| Rock | `FallingSprite` | `RocksObjectSprite`, scale 3 | −1 life |
| Seaweed hazard | `FallingSprite` | `seaweedSprite`, scale 3, bobbing | −1 life |
| Heart | `FallingSprite` kind=`"heart"` | `heartSprite`, scale 2 | +1 life (max 5) |
| Compass | `FallingSprite` kind=`"shield"` | `compassSprites/compassPowerUp`, scale 3 | ~15 s shield: hazards pass through |
| Decor seaweed | `PixelSprite[]` | 4 static plants along the seabed | scenery only |

- `FallingSprite` = `PixelSprite` + `vy` + `update()` + `isOffScreen(h)` + a
  `kind` string tag (the 6-arg `PixelSprite`-style ctor defaults `kind` to `""`;
  a 7-arg ctor sets it).
- `ChestSprite` implements `Sprite` directly and paints itself on a 16-unit
  design grid (lid, body, gold trim band, lock plate, dark outline) so it
  scales to any `size`; bobs while falling from a random start phase.

### Spawning (per-tick probabilities; level = 1 + score/100)

- chest 4.5%, rock 2% + 0.2%/level, seaweed 1.8% + 0.2%/level,
  power-up 0.6% (40% heart / 60% compass). Fall speeds scale with level.
- Spawns appear above the top edge (`y = -60` or `-CHEST_SIZE`), x random
  across the width with margins.

### Collision

- AABB via `rectAround(cx, cy, w, h)`. The ship hit-box is only ~55% × 45% of
  the sprite art, so near-misses feel fair; chest/power-up/hazard boxes are
  also shrunken.
- Hazard hit → −1 life + `INVULN_TICKS = 60` (~4 s) of blinking (ship is
  hidden every other 4-tick window in `drawShip`). One hit per tick max.
  `lives <= 0` switches to `GAME_OVER` → dim overlay, final score, ENTER
  prompt.

### HUD (`drawHud`)

- Top-left: `Score:` and `Level n` (white SansSerif BOLD 20); `SHIELD nn s`
  in gold while the compass effect runs.
- Top-right: one `heartSprite` icon (scale 2) per life, right-aligned, 70 px
  apart.
- A shielded ship also gets a translucent gold oval aura.

### Draw order

water band (`#155a8a` from 72% height) → decor → chests → hazards → power-ups
→ ship → HUD → optional game-over overlay. Background stays `#0a3b66`.
Positions/speeds are computed from `getWidth()`/`getHeight()` per tick, so the
game rescales with the window.

### Build & run

```
javac -d out Main.java GamePanel.java EntryPanel.java PixelSprite.java FallingSprite.java ChestSprite.java Sprite.java
java -cp out Main
```

Verified: compiles clean on Temurin JDK 25; an 8-second launch produced no
exceptions in the run log.

## 7. Gotchas for next time

1. **`JPanel` import is required** in new files. `EntryPanel.java` failed to
   compile until `import javax.swing.JPanel;` was added — the old `GamePanel`
   got it via `import javax.swing.*;`.
2. Working directory matters: all sprite paths (`pirateSprite`,
   `Entry Screen BG/...`) are **relative to the project root**, so the app must
   be launched from `/Users/mahimaiyer/Pirate-Plunder-Chest-Hunter` or images
   load as blank.
3. To build & run (all six sources):
   `javac -d out Main.java GamePanel.java EntryPanel.java PixelSprite.java FallingSprite.java ChestSprite.java Sprite.java && java -cp out Main`
   Compiling just `Main.java` also works — `javac` pulls in the other sources on
   the sourcepath — but listing them all is clearer.
4. Verified this session: compiles with no errors, and a 6-second headless-ish
   launch produced no stack traces (exit 143 = killed by the test harness).
5. Adding a new animated sprite = one line in the `GamePanel` constructor plus
   a folder of numbered PNGs. Nothing else needs touching.

## ⚔️ Session 3 (December 11, 2026) — real chest art, enemy warships, treasure compass

### 1. The chest is now the `treasureChestSprite/` artwork

- `ChestSprite` loads its closed frame from `treasureChestSprite/`
  (`sprite_chest0.png`) and appends the five lid-raising frames from
  `treasureChestSprite/openChest/` (`sprite_chest1..5.png`) via the new
  `PixelSprite.loadExtraFrames(folder)` helper, so the one-shot opening
  animation (4 ticks/frame, 40-tick hold) drives a single sprite list.
  The old `chestSprite/` folder is no longer referenced.
- `PixelSprite` also gained `getFrameCount()` for the frame math.

### 2. Enemy warships (`enemyShipSprite/`)

- **New `EnemyShipSprite`** extends `PixelSprite`: frame 0 = the cruise hull
  from `enemyShipSprite/`, frames 1–5 = the muzzle-flash set appended from
  `enemyShipSprite/enemyShipShooting/`. It holds the cruise frame while
  chasing and plays the flash sequence once (~3 ticks/frame) when it fires.
  `update(shipX, shipY, speed, minDist)` steers straight at the player at
  `ENEMY_SPEED = 3.2` px/tick (the ship's 6 still outruns them) and heaves
  to within `ENEMY_MIN_DIST = 150` px so raiders never body-block the hull.
  The hull mirrors (`setFlipped(vx > 0)`) to sail bow-first like the player.
- **New `EnemyBallSprite`**: a hot red cannonball that travels along a
  normalized velocity vector aimed at the player's position at launch,
  `ENEMY_BALL_SPEED = 5.2` px/tick, dodgeable, retired off-screen.
- **GamePanel wiring**:
  - `enemies` + `enemyBalls` lists; `addEnemyShip()` drops a raider at a
    random world edge every `ENEMY_SPAWN_TICKS = 260` (~17s, faster with
    level, capped at `MAX_ENEMIES = 5`, grace period `FIRST_ENEMY_DELAY =
    200` ticks, and only while the treasure is still unclaimed).
  - Each ship fires a volley at the player when its cooldown
    (`ENEMY_FIRE_TICKS = 70` + jitter) is up and the player is within
    `ENEMY_RANGE = 420` px.
  - An enemy ball striking the ship costs **one life** through the shared
    `takeHit()` helper (same routine the rocks now use: life, blink
    invulnerability, game over at zero; shield still blocks).
  - **One player cannonball sinks an enemy ship instantly** (+25
    `ENEMY_KILL_SCORE`), checked in the cannonball collision loop after the
    chest/rock/weed tests.
  - Enemies are drawn between power-ups and projectiles and appear as
    bright-red 4px blips on the minimap.

### 3. HUD treasure compass (`compassSprites/`)

- **New `CompassSprite`** preloads the eight 32px dial folders
  (`compassDueNorth`, `compassNorthEast`, … `compassNorthWest`) as small
  animated `PixelSprite`s (no bobbing). `pickDial(dx, dy)` snaps the bearing
  to the nearest 45° octant using screen axes (y grows down) and returns the
  matching dial, whose frames wobble gently so the needle always looks alive.
- `GamePanel.drawCompass()` pins the dial (scale 2 = 64px, brass bezel ring
  + "TREASURE" label) to the **bottom-left** corner, away from the minimap.
  Every tick it feeds the vector `chest − ship` in **world coordinates**, so
  the needle continuously re-aims as the ship sails; when the treasure is
  claimed the compass re-points at the nearest remaining power-up.

### 4. File inventory now

| File | Status |
| --- | --- |
| `ChestSprite.java` | **Updated** — treasureChestSprite/ + openChest/ art |
| `PixelSprite.java` | **Extended** — `loadExtraFrames()`, `getFrameCount()` |
| `EnemyShipSprite.java` | **New** — chasing warship w/ one-shot flash anim |
| `EnemyBallSprite.java` | **New** — omni-directional enemy projectile |
| `CompassSprite.java` | **New** — 8-way HUD dial selector |
| `GamePanel.java` | **Updated** — enemy spawns/AI/collisions, compass HUD, `takeHit()` |
| `Main.java`, `EntryPanel.java`, `Sprite.java`, `FloatingSprite.java`, `CannonballSprite.java` | Unchanged |

### 5. Build & run

```
javac -d out Main.java GamePanel.java EntryPanel.java PixelSprite.java FloatingSprite.java ChestSprite.java CannonballSprite.java EnemyShipSprite.java EnemyBallSprite.java CompassSprite.java Sprite.java
java -cp out Main
```

### 6. Verification this session

- Clean compile of all 11 sources; 10-second GUI launch, zero exceptions.
- Headless test (`/tmp/FeatureTest.java`): chest frame count + opening
  animation, enemy chase/heave-to/flash-cycle, enemy ball aiming, all 8
  compass octants, one-hit enemy kill (+25), enemy ball life cost and
  invulnerability — 19/19 checks passing.

---

## 🗺️ Session 4 (December 11, 2026) — faster raids, level 2, victory card, timed compass, HOME button

### 1. Enemies spawn more often

- `ENEMY_SPAWN_TICKS` 260 → **120** (~8s between raiders), the per-level
  ramp now bottoms out at 45 ticks instead of 90, the jitter shrank to
  `+rnd(0, 40)`, `FIRST_ENEMY_DELAY` 200 → **90**, and `MAX_ENEMIES`
  5 → **6**.

### 2. Level 2: faster enemies

- New `ENEMY_SPEED_L2 = 5.0` px/tick vs the level-1 `ENEMY_SPEED = 3.2`.
  `enemySpeed()` picks the value from the current level, and the chase
  loop in `moveEntities()` now calls it per frame. The voyage reaches
  level 2 at 100 points (existing `1 + score / 100` formula), and a gold
  "LEVEL 2 — ENEMIES SAIL FASTER!" banner (`drawLevelBanner`,
  `BANNER_TICKS = 90`) flashes whenever the level increments.

### 3. End-of-game (victory) screen

- New state `VICTORY = 2`. Claiming the chest — by sailing over it or
  blasting it — routes through `collectChest()`: +100, lid animation,
  and `state = VICTORY`, so the voyage ends the moment the treasure is
  secured. `update()` halts for any state other than `PLAYING`, and the
  old game-over card became `drawEndCard()`, shared by both endings:
  golden "Treasure Claimed!" vs white "Game Over!", final score, and
  "Press ENTER to sail again, or click HOME for the title screen".
  `takeHit()` is guarded so nothing scores or dies after the end card.

### 4. The forcefield power-up IS the compass power-up

- The `compassSprites/compassPowerUp/` pickup no longer grants a shield:
  its kind tag is now `"compass"` (was `"shield"`), and `SHIELD_TICKS`,
  `shieldTicks`, and the gold shield aura/countdown were removed.
  Colliding with rocks/enemy balls always costs a life (blink
  invulnerability unchanged).

### 5. Compass reveal lasts 3-5 seconds

- The HUD compass is now hidden by default. Collecting the compass
  power-up starts `compassTicks = rnd(47, 78)` (≈3–5s at 64 ms/tick);
  while it runs, `drawCompass()` shows the dial aimed at the hidden
  chest and the HUD prints "COMPASS Ns". When it expires the dial
  disappears until the next pickup. Power-up spawn odds rose slightly
  (0.004 → 0.007) to keep the reveal reachable.

### 6. HOME button on the game screen

- `GamePanel` gained a `GameActions` callback interface (like
  `EntryPanel.EntryActions`), a painted HOME button
  (`homeButtonRect()`, bottom-center, 120×34) with hand-cursor hover,
  and a `MouseHandler`. Clicking HOME resets the voyage and swaps back
  to the entry card; `Main` now wires both directions
  (`setActions(...)` + `startNewVoyage()` re-seeds a fresh world each
  time START is pressed). ENTER still restarts in place from either
  end card.

### 7. File inventory now

| File | Status |
| --- | --- |
| `GamePanel.java` | **Updated** — spawn rates, level-2 enemy speed + banner, VICTORY state / `drawEndCard`, timed compass reveal, compass (not shield) power-up, HOME button + mouse handling, `startNewVoyage()` |
| `Main.java` | **Updated** — HOME callback wiring + fresh world on START |
| `FloatingSprite.java` | Comment only (kind tags "heart"/"compass") |

### 8. Verification this session

- Clean compile; 8-second GUI launch, zero exceptions.
- Headless test (`/tmp/NewFeatureTest.java`): 13/13 checks — level-2
  speed increase/revert, faster spawn constant, compass pickup reveal
  length 3–5s, treasure sets VICTORY + freezes updates + ENTER reset,
  HOME button geometry, `goHome()` callback.
- Regression suites still green: `FeatureTest` 19/19, `LogicTest` all
  passing.

---

## 🏴‍☠️ Session 5 (December 11, 2026) — chest-claimed levels, ammo cap, voyage timer

### 1. Levels are now reached by claiming the treasure chest

- The old `1 + score / 100` auto-leveling was removed. Claiming the chest
  (`collectChest()`, +100 as before) now runs the whole progression:
  - Levels 1–2: the game enters the new `LEVEL_CLEAR` state. The lid
    animation plays out for `CHEER_TICKS = 55` (~3.5s, the only thing the
    loop does in that state is tick the banner/cheer counters), then
    `advanceLevel()` fires.
  - `advanceLevel()` clears and re-seeds the entire map (scenery, glints,
    hazards, seaweed, power-ups, a brand-new hidden chest), moves the ship
    back to its world-center starter position, wipes projectiles, enemies,
    slowdowns and the compass reveal, resets the spawn timers, shows the
    level banner, and returns to `PLAYING`. The score carries over.
  - Level 3 is `FINAL_LEVEL`: claiming that chest freezes the timer and
    ends the voyage on the victory card.
- `update()` now short-circuits for `LEVEL_CLEAR` (cheer countdown) before
  the `state != PLAYING` bail, so the open lid still animates between maps.

### 2. Level 2: enemies sail AND shoot faster

- `enemySpeed()` still returns `ENEMY_SPEED_L2 = 5.0` (vs 3.2).
- New `enemyFireTicks()` → `ENEMY_FIRE_TICKS_L2 = 38` (~2.4s) vs 70 from
  level 2 on; it drives both the initial volley stagger in `addEnemyShip()`
  and the reload in the chase loop.
- New `enemyBallSpeed()` → `ENEMY_BALL_SPEED_L2 = 7.0` (vs 5.2): the red
  shot itself flies faster too.

### 3. Level 3: only 10 cannon shots

- `shotsLeft` ammo counter: `UNLIMITED_SHOTS = -1` on levels 1–2, refilled
  to `L3_SHOTS = 10` by `advanceLevel()` whenever level ≥ 3.
- `fireCannon()` refuses to fire at 0 (no animation, no ball); each real
  shot decrements the counter. The HUD prints "Shots: N" (turning coral at
  ≤ 3) only while capped. Ammo does NOT refresh between the level-2→3
  transitions since level 3 is the final map.

### 4. Running voyage timer

- `elapsedTicks` increments once per playing tick in `update()` (it keeps
  counting across level transitions and the cheer pause, but not during
  game over/victory). The HUD shows "Time: m:ss" under the level line.
- `finalTicks` snapshots the timer when the game ends — on `VICTORY` in
  `collectChest()` and on `GAME_OVER` in `takeHit()` — and the shared end
  card prints "Voyage time: m:ss" (`formatTime()`).
- `resetGame()` zeroes both counters (and `shotsLeft`/`cheerTicks`);
  ENTER/HOME/START always begin a fresh timed run.

### 5. HUD/banner polish

- Banner text is now level-aware: "ENEMIES SAIL AND SHOOT FASTER!" (L2)
  vs "ONLY 10 CANNON SHOTS!" (L3).
- HUD note stack (compass / seaweed / claimed) shifted below the new
  Time and Shots lines to avoid overlap.
- `drawEndCard` only shows for `GAME_OVER`/`VICTORY` (the `LEVEL_CLEAR`
  cheer is not an end card).

### 6. File inventory now

| File | Status |
| --- | --- |
| `GamePanel.java` | **Updated** — `LEVEL_CLEAR`/`advanceLevel()` chest-driven levels, `enemyFireTicks()`/`enemyBallSpeed()`, `shotsLeft` ammo, `elapsedTicks`/`finalTicks` timer + `formatTime()`, HUD/banner/end-card changes |
| Others | Unchanged |

### 7. Verification this session

- Clean compile of all 11 sources; 8-second GUI launch, zero exceptions.
- New headless suite (`/tmp/LevelTest.java`): claim→LEVEL_CLEAR→re-seeded
  map + center reset, level-2 speed/fire/ball increases, level-3 10-shot
  cap with no fire at 0, final claim sets VICTORY + freezes the timer,
  `formatTime` shape, reset clears timer/ammo/level.
- Regression: `NewFeatureTest` updated for the chest-driven win (still
  passing, plus the frozen-timer check), `FeatureTest` 19/19, `LogicTest`,
  `ChestTest` all green.

---

## ⚔️ Session 6 (December 11, 2026) — faster level-2/3 raiders + DEMO SKIP button

### 1. Levels 2–3: raiders sail and shoot much faster

- `ENEMY_SPEED_L2` 5.0 → **6.8** px/tick: from level 2 on, the warships
  actually outrun the player's 6 px/tick ship, so disengaging takes
  deliberate maneuvering instead of just outpacing them.
- `ENEMY_BALL_SPEED_L2` 7.0 → **11.5** px/tick: the red shot now crosses
  the ~420 px gun range in under 40 ticks (~2.5s) and barely leaves time
  to dodge. Level 3 keeps the same boosted values (both helpers are
  `level >= 2` checks), on top of its 10-shot ammo cap.
- Comments on the constants updated; no logic changes needed —
  `enemySpeed()`/`enemyBallSpeed()` already drive every spawn and volley.

### 2. DEMO SKIP button (top-right HUD)

- New gold-outlined **DEMO SKIP** button (`DEMO_BTN_W/H = 128×28`,
  10 px inset from the corner) painted in `drawHud()` via a new
  `demoSkipButtonRect()` hit area; hand cursor on hover alongside HOME.
- `skipLevel()` runs on click:
  - While `PLAYING`: level 1→2 or 2→3 reuses `advanceLevel()` directly —
    brand-new seeded map, ship back at the world center, difficulty
    banner — skipping the chest hunt and the lid cheer entirely. On the
    final level it instead freezes the timer and shows the VICTORY card,
    so a demo can always end on the win screen.
  - During `LEVEL_CLEAR` (cheer playing out): zeroes `cheerTicks` and
    advances immediately.
  - On the GAME_OVER/VICTORY cards: no-op (ENTER/HOME still handle
    those). The voyage timer keeps counting across skips, as it always
    has between levels.
- Hearts moved down (y 30 → 76) so they never sit under the button; the
  ammo/compass/seaweed notes on the left are untouched.
- `GamePanel` class javadoc extended with the DEMO SKIP behavior.

### 3. File inventory now

| File | Status |
| --- | --- |
| `GamePanel.java` | **Updated** — boosted `ENEMY_SPEED_L2`/`ENEMY_BALL_SPEED_L2`, `demoSkipButtonRect()` + `skipLevel()` + HUD button paint, mouse click/hover wiring, hearts shifted down |
| Others | Unchanged |

### 4. Verification this session

- Clean compile of all sources; existing suites all still green:
  `LevelTest` (its speed/ball checks are relative, so the new constants
  pass), `NewFeatureTest`, `FeatureTest`, `LogicTest`, `ChestTest`.
- New headless suite (`/tmp/DemoSkipTest.java`, 15/15): button sits in
  the top-right and never overlaps HOME, mid-play skip re-seeds and
  centers the ship one level up, exact 6.8/11.5 constants at levels 2–3,
  cheer-state skip advances instantly and clears `cheerTicks`, final-
  level skip freezes the timer into VICTORY, end-card skip is a no-op,
  reset still returns to level 1. The harness stops the Swing timer and
  invokes helpers on the EDT to avoid racing `paintComponent`.
- Live GUI launch: ~8 seconds running with zero exceptions.

---

## 🧱 Session 7 (December 12, 2026) — faster raiders, swaying seaweed, reef walls

### 1. Levels 2–3: raiders sail faster + quicker muzzle flash

- `ENEMY_SPEED_L2` 6.8 → **8.6** px/tick: from level 2 on (and level 3,
  since the helper is a `level >= 2` check) the warships outrun the
  6 px/tick player ship even harder than before.
- `EnemyShipSprite.FIRE_TICKS_PER_FRAME` 3 → **2**: the five-frame
  muzzle-flash volley now plays out ~33% faster, so the "just a little
  bit" animation speed-up the request asked for. Cruise is a single
  frozen frame, so the flash is the only enemy animation to quicken.
- Ball speed/cooldown constants from session 6 stay as they were.

### 2. Seaweed got moving powers (static sway, not player-driven)

- `FloatingSprite` gained an optional sway: `setSway(amplitude, rate)`
  records the plant's home spot and a random phase; `update()` then
  slides the sprite on `sin` of its own — `x = homeX + sin(phase)*amp`
  with a slower vertical wander at 30% amplitude. Sprites that never
  call `setSway()` behave exactly as before (drift by `vx/vy`).
- `addRandomSeaweed()` spawns each frond with a random amplitude
  (45–105 px) and rate (0.02–0.05 rad/tick) — a fixed little beat that
  ignores where the player is sailing, per the request. Spawn margin
  grew to 150 px so even the widest sway can never exit the world.

### 3. Reef walls (`wallSprite/`) — impassable stone around the map

- New constants: `WALL_SCALE = 3` (32px art → 96px blocks), `WALL_CELL`
  (collision grid pitch), `START_CLEAR_CELLS = 2`, and an 8-direction
  `WALL_NEIGHBORS` table. New state: `walls` (one static `PixelSprite`
  per solid cell, random frame for variety) plus a `boolean[][] wallGrid`
  sized to the world.
- `seedWalls()` raises 4–6 straight runs (3–6 cells long, horizontal or
  vertical) each time the world is seeded. Guards:
  - runs never enter the 2-cell pocket around the world-center start;
  - every candidate layout is flood-filled (orthogonal) from the start
    and rejected unless **all** open water is connected — the sea can
    never be carved into airtight pools, so the chest is always
    reachable; 12 failed attempts fall back to an all-sea grid;
  - the chest placement is retried up to 40× until it sits off stone,
    and rocks/powerups/seaweed/enemies all spawn via `openSpot()` /
    `wallBlocked()` rejection sampling.
- Collision helpers: `wallBlocked(x, y)` (point in a solid cell),
  `rectBlocked(cx, cy, w, h)` (any hull corner in stone),
  `lineOpen(x0, y0, x1, y1)` (sampled every ⅓ cell).
- **Player ship**: `moveShip()` axis-separates its final move; the
  component that would push the 60%×45% hull box into stone is undone,
  so sailing at an angle slides along the reef instead of phasing in.
- **Enemy ships**: when the player is behind stone, `nextStepToward()`
  runs a BFS over the grid (diagonals refused when they'd pinch between
  two solid corners) and the raider steers to the next route cell via a
  new 6-arg `EnemyShipSprite.update(shipX, shipY, speed, minDist,
  targetX, targetY)` — the 4-arg overload delegates to it unchanged.
  Enemy hulls get the same axis-slide revert, and volleys now require a
  clear `lineOpen` firing lane (guns only speak when the shot can fly).
- **Cannonballs**: player and enemy shot are removed the tick their
  center enters a solid cell — cannons do not go through walls.
- **Rendering**: wall blocks draw between scenery and entities in
  camera space; the minimap paints solid cells grey so the reef reads
  at a glance. Class javadoc and draw-order notes updated.

### 4. File inventory now

| File | Status |
| --- | --- |
| `GamePanel.java` | **Updated** — `ENEMY_SPEED_L2=8.6`, reef-wall constants/fields, `seedWalls()` + connectivity flood fill, BFS `nextStepToward()`, `wallBlocked`/`rectBlocked`/`lineOpen`/`openSpot`, hull sliding in `moveShip()`, enemy steering + LOS-gated firing + shot absorption in `moveEntities()`, wall painting + minimap, off-stone seeding for chest/rocks/powerups/weeds/enemies |
| `FloatingSprite.java` | **Updated** — optional `setSway()` sine drift around a home spot |
| `EnemyShipSprite.java` | **Updated** — `FIRE_TICKS_PER_FRAME` 3→2, waypoint-aware 6-arg `update()` |
| Others | Unchanged |

### 5. Verification this session

- Clean compile of all sources.
- `/tmp/WallSwayTest.java` (new, 28/28): sprite/grid parity, open start
  pocket, full-water connectivity, off-stone spawns, the four collision
  helpers, a forced wall that halts the player hull, absorbs both kinds
  of cannonball (camera refreshed so culling can't fake it), routes a
  raider around the stone, mutes guns without a lane, and fires with
  one; sway bounds/amplitudes/two-way travel + planted non-sway weeds;
  2-tick flash constant.
- Existing suites re-run green: `DemoSkipTest` (updated for 8.6),
  `LevelTest`, `FeatureTest`, `NewFeatureTest`, `LogicTest`, `ChestTest`.
- `LevelTest` harness fix: it now stops the Swing timer and drives
  mutations by hand like `DemoSkipTest`, which removes a
  `ConcurrentModificationException` race between `seedWorld()` and
  `paintComponent` (test-only change, not a game regression).

---

## 🧪 Session 8 (December 12, 2026) — logic extracted for JUnit testing

### 1. Why: GamePanel's rules were untestable headlessly

- The user asked for JUnit tests over the movement and game logic and
  allowed relocating that logic into dedicated files. All rules lived
  inside `GamePanel` behind a `JPanel`, a Swing `Timer`, and sprite
  objects, so nothing could be exercised without a GUI. This session
  moves the *rules* out and leaves the *presentation* behind.

### 2. `GameLogic.java` (new) — the pure rules engine

- One headless class, zero Swing/AWT/sprite imports, holding every
  authoritative constant (previously private to `GamePanel`) as
  `public static final`: speeds, tick counts, spawn cadence, ammo
  rules, scoring, hitbox ratios, muzzle offsets, and the
  `PLAYING/GAME_OVER/VICTORY/LEVEL_CLEAR` state ids.
- Owns all mutable voyage state (score, lives, level, shotsLeft, ship
  position/facing, camera, every countdown tick) with getters/setters
  so tests can drive exact scenarios.
- Movement: `moveShip(ShipInput, halfW, halfH, hullW, hullH, worldW,
  worldH, Blocker)` — WASD sailing, seaweed slow factor, world clamps,
  and per-axis reef hull-slide — takes wall logic through a one-method
  `GameLogic.Blocker` interface (`OPEN_WATER` provided), so it runs on
  an empty sea or against any test grid. `facingFrom()` keeps the
  original quirk that RIGHT wins when both aim keys are held.
- Cannon: `tryFire()` gates on state/cooldown/ammo and spends the
  level-3 ration; `muzzlePosition()`/`cannonDir()` reproduce the
  flip-relative muzzle math.
- State machine: `collectChest()`, `takeHit()`, `collectHeart()`,
  `collectCompass()`, `tangleSeaweed()`, `addEnemyKill()`,
  `advanceLevel()`, `tickLevelClear()`, `skipLevel()`, `resetGame()`.
- Spawning/enemy scaling helpers (`seaweedDue()`, `enemyDue()`,
  `hazardChance()`, `enemySpeed()/enemyFireTicks()/enemyBallSpeed()`)
  plus `cameraFor()`, `rectsOverlap()` (int-truncated
  `Rectangle.intersects` parity), `hitsShip()`, `formatTime()`.
- Randomness injectable: `new GameLogic(new Random(seed))` makes every
  spawn timing and compass reveal reproducible in tests.

### 3. `ReefGrid.java` (new) — the pure wall model

- The `boolean[][]` reef grid extracted with all its geometry:
  `blocked/rectBlocked/lineOpen`, the 8-direction BFS
  `nextStepToward()` (diagonal pinch refusal intact), the
  `waypointToward()` routing convenience, cell math
  (`colsFor/rowsFor/cellCol/cellRow/cellCenterX/Y`), the
  start-pocket + flood-fill connectivity validation, the 12-attempt
  `generate(worldW, worldH, Random)` layout factory with all-sea
  fallback, and `openSpot()` rejection sampling.
- Implements `GameLogic.Blocker`, so `GameLogic.moveShip` sails
  directly against real reef geometry with no adapter.

### 4. `GamePanel.java` — now a thin Swing layer

- Rewritten around a `GameLogic logic` field and a `ReefGrid reef`
  field: `update()` sequences clock → seeding → `moveShip` → spawns →
  entity motion → collisions → camera → countdowns; `fireCannon()`
  asks `logic.tryFire()` and spawns the sprite at
  `GameLogic.muzzlePosition`; `seedWalls()` is one
  `ReefGrid.generate(...)` call plus per-cell sprites.
- All rendering, key/mouse handling, buttons, glints/scenery, and the
  sprite lists stay untouched; `syncShipSprites()` mirrors logic state
  into the ship sprites. No observable gameplay change.

### 5. `GameLogicTest.java` (new) — 65 JUnit 5 tests

- Ten `@Nested` suites with `@DisplayName`s: **ShipMovement** (per-axis
  sail, slow factor/expiry, world clamps, reef axis-slide, facing
  tie-break, centering), **Cannon** (muzzle/direction, anim+cooldown
  arming, unlimited vs level-3 rationed powder, dry-fire refusal,
  non-PLAYING gating), **DamageAndPickups** (lives, invulnerability,
  death freeze, kill bounty, chest cheer, heart cap, compass reveal
  range, seaweed tangle), **LevelFlow** (cheer cadence, advance
  cleanup/recenter/banner, ammo switch at 3, final-chest victory,
  every DEMO SKIP branch, reset), **Spawning** (seaweed/enemy cadence,
  first-volley delay, hazard ramp), **EnemyScaling**, **Camera**,
  **GeometryAndTime**, **ReefWalls** (cell math, point/box blocking,
  sight lines, BFS guards + deterministic hops + pinch refusal,
  connectivity over 15 seeds, waypoint routing), **SharedConstants**.

### 6. File inventory now

| File | Status |
| --- | --- |
| `GameLogic.java` | **New** — headless rules engine (all constants + state + movement/cannon/damage/level/spawn/camera math, `Blocker` seam, injectable `Random`) |
| `ReefGrid.java` | **New** — pure reef grid: blocking, sight lines, BFS routing, layout generation with connectivity validation |
| `GamePanel.java` | **Rewritten** — rendering/input/loop shell delegating every rule to `GameLogic`/`ReefGrid` |
| `GameLogicTest.java` | **New** — 65-test JUnit 5 suite over the extracted logic |
| Others | Unchanged |

### 7. Verification this session

- `javac` clean on all main sources; test suite compiles against the
  root `junit-platform-console-standalone-1.14.3.jar`.
- Run headlessly with:
  `javac -cp "junit-platform-console-standalone-1.14.3.jar:out" -d out GameLogicTest.java && java -jar junit-platform-console-standalone-1.14.3.jar execute --class-path "out:junit-platform-console-standalone-1.14.3.jar" --select-class GameLogicTest`
- **65/65 tests green**, no GUI, no timers, fully deterministic via
  seeded `Random`.
