# Pirate Plunder Chest Hunter — Change Log (Entry Screen + Skeleton Rewrite)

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
| `Main.java` | App entry point, owns the `JFrame` and the screen switching | Rewritten |
| `EntryPanel.java` | First screen the user sees: background art + click zones | **New file** |
| `GamePanel.java` | Main game screen (placeholder) with animated sprites | Rewritten |
| `PixelSprite.java` | Animated multi-frame PNG sprite | Rewritten |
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

## 6. Main game screen (`GamePanel.java`)

Still a **placeholder** — the real gameplay is not implemented yet.

- No-arg constructor now (previously took a `Color`).
- Background color `#0a3b66` (deep ocean). Timer interval unchanged at **64 ms**.
- `paintComponent` order: `super.paintComponent` → darker water band
  `#155a8a` filling from `y = 72%` of height down → sprite loop → white
  centered banner text `"Main Game - coming soon!"` in `SansSerif BOLD 28` at y=60.
- Sprite placements (absolute pixels against the 800x600 default size, scale 4):

| Sprite folder | x | y | bobbing | Read as |
| --- | --- | --- | --- | --- |
| `pirateSprite` | 240 | 430 | yes | player ship, left of center on the water line |
| `pirateSpriteShoot` | 420 | 430 | yes | same ship, firing frames, center |
| `seaweedSprite` | 120 | 520 | no | seabed plant |
| `seaweedSprite` | 620 | 530 | no | seabed plant |
| `seaweedSprite` | 720 | 515 | no | seabed plant |

- Positions are currently hardcoded; they do **not** rescale with the window.
  The comment in the constructor flags fractional positioning as the intended
  future approach if resizing matters.

## 7. Gotchas for next time

1. **`JPanel` import is required** in new files. `EntryPanel.java` failed to
   compile until `import javax.swing.JPanel;` was added — the old `GamePanel`
   got it via `import javax.swing.*;`.
2. Working directory matters: all sprite paths (`pirateSprite`,
   `Entry Screen BG/...`) are **relative to the project root**, so the app must
   be launched from `/Users/mahimaiyer/Pirate-Plunder-Chest-Hunter` or images
   load as blank.
3. To build & run:
   `javac -d out Main.java GamePanel.java EntryPanel.java PixelSprite.java Sprite.java && java -cp out Main`
4. Verified this session: compiles with no errors, and a 6-second headless-ish
   launch produced no stack traces (exit 143 = killed by the test harness).
5. Adding a new animated sprite = one line in the `GamePanel` constructor plus
   a folder of numbered PNGs. Nothing else needs touching.
