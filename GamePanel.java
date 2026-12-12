import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Random;
import java.util.Set;
import javax.swing.*;

/**
 * GamePanel class
 * The main game screen: "Pirate Plunder Chest Hunter".
 * A top-down ocean view across a world four times the size of the visible
 * area; the camera follows the bobbing ship as it sails. WASD sails the
 * ship in any direction, and pressing A or D also mirrors the hull along
 * its vertical axis so it always faces the way it sails (the LEFT/RIGHT
 * arrows flip the facing too). SPACE plays the cannon-fire animation once
 * and releases a slow cannonball that flies off the gunwate in the facing
 * direction, staying on screen until it drifts past the edge; it clears
 * hazards, sinks enemy warships in a single hit (+25), and can blast the
 * treasure loose. Exactly ONE treasure chest (treasureChestSprite/) hides
 * somewhere on the map, far from the starting point: sailing over it (or
 * shooting it) plays its lid-opening animation for +100. Hostile enemy
 * ships (enemyShipSprite/) prowl in at intervals, continually chase the
 * player across the map, and fire red cannonballs that cost a life when
 * they strike the hull. They sail faster once the voyage reaches level 2.
 * The bottom-left HUD compass (compassSprites/) stays hidden until a
 * compass power-up is collected: for the next 3-5 seconds its needle aims
 * at the hidden chest, updating live from the sprites' relative positions
 * as the ship sails. Seaweed
 * sprouts at random intervals across the sea and sways slowly back and
 * forth over the patch it took root in (it never homes in on the player);
 * grazing it tangles the rigging and slows the ship for 4 seconds. Lines of
 * reef wall (wallSprite/) tile parts of the sea: no hull and no cannonball
 * can cross them, so raiders steer around the stone along the shortest open
 * route and shots break against it. Hearts grant an extra life.
 * The voyage runs through three levels, and a new level is reached by
 * CLAIMING THE TREASURE CHEST: the lid opens, then the map is re-seeded
 * and the ship returns to its center start with added difficulty. Level
 * 2 sends faster-sailing, faster-shooting raiders; level 3 caps the hold
 * at 10 cannon shots. Claiming the chest on level 3 finishes the game on
 * a victory card, losing every life ends it on a game-over card; either
 * card shows the elapsed voyage time, tracked by a running HUD timer
 * since the voyage began. ENTER restarts from either card. A HOME button
 * at the bottom of the screen sails back to the title page, and a DEMO
 * SKIP button at the top right jumps the voyage straight to the next
 * level (or to the victory card on the final level) for quick demos.
 *
 * @author Purdue CS
 * @version December 11, 2026
 */

class GamePanel extends JPanel {

    /*
     * Simple callback contract so Main can decide what happens when the
     * HOME button on the game screen is clicked
     */
    public interface GameActions {
        void onHome();
    }

    // ---- Tuning constants -------------------------------------------------
    private static final int TICK_MS = 64;        // game loop period (~15.6 fps)
    private static final int SHIP_SCALE = 4;      // 32px art * 4 = 128px on screen
    private static final double SHIP_SPEED = 6;   // px per tick in any direction
    private static final double SLOW_FACTOR = 0.35;  // ship speed multiplier when tangled
    private static final int SLOW_TICKS = 63;     // ~4s seaweed slowdown
    private static final int WORLD_MULT = 4;      // map is 4x the viewable area
    private static final int CHEST_SCALE = 3;     // 32px chest art * 3 = 96px on screen
    private static final double CANNONBALL_SPEED = 9;  // px per tick off the gunwale
    private static final int SHOOT_ANIM_TICKS = 12;     // 3 firing frames * 4 ticks
    private static final int FIRE_COOLDOWN_TICKS = 10;  // gap between cannon shots
    private static final int MAX_LIVES = 5;
    private static final int INVULN_TICKS = 60;   // ~4s blink after taking a hit
    private static final int COMPASS_MIN_TICKS = 47;   // ~3s compass reveal
    private static final int COMPASS_MAX_TICKS = 78;   // ~5s compass reveal
    private static final int BANNER_TICKS = 90;        // level-up banner time
    private static final int CHEER_TICKS = 55;         // lid animation before the new map
    private static final int FINAL_LEVEL = 3;          // claiming the chest here wins
    private static final int L3_SHOTS = 10;            // cannonballs allowed from level 3
    private static final int UNLIMITED_SHOTS = -1;     // levels 1-2: no ammo cap

    // Entity population caps so the big world stays lively but cheap
    private static final int MAX_HAZARDS = 40;
    private static final int MAX_POWERUPS = 8;
    private static final int MAX_SEAWEED = 12;
    private static final int SEAWEED_SPAWN_TICKS = 60;  // a new weed every ~4s

    // Enemy warships: chase the player and fire life-taking cannonballs
    private static final int ENEMY_SCALE = 3;           // 32px art * 3 = 96px hull
    private static final double ENEMY_SPEED = 3.2;      // px per tick, slower than the ship
    private static final double ENEMY_SPEED_L2 = 8.6;   // px per tick from level 2/3 on: they outrun you
    private static final int MAX_ENEMIES = 6;
    private static final int ENEMY_SPAWN_TICKS = 120;   // a new raider every ~8s
    private static final int ENEMY_FIRE_TICKS = 70;     // ~4.5s between enemy volleys
    private static final int ENEMY_FIRE_TICKS_L2 = 38;  // ~2.4s between volleys, level 2 on
    private static final int ENEMY_RANGE = 420;         // enemy guns reach (px)
    private static final double ENEMY_BALL_SPEED = 5.2; // px per tick, dodgeable
    private static final double ENEMY_BALL_SPEED_L2 = 11.5; // levels 2-3: screaming shot
    private static final int ENEMY_MIN_DIST = 150;      // raiders heave to off the hull
    private static final int ENEMY_KILL_SCORE = 25;     // one cannonball = one wreck
    private static final int FIRST_ENEMY_DELAY = 90;    // grace period before raiders

    // Reef walls: solid stone tiles no hull and no cannonball can cross
    private static final int WALL_SCALE = 3;            // 32px art * 3 = 96px block
    private static final int WALL_CELL = 32 * WALL_SCALE;  // collision grid cell (px)
    private static final int START_CLEAR_CELLS = 2;     // open-water pocket radius around the start

    // The eight cells a ship can step to; diagonals are refused when they
    // would pinch between two corners of stone
    private static final int[][] WALL_NEIGHBORS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };

    // HUD compass: dial size and placement (bottom-left corner)
    private static final int COMPASS_SCALE = 2;         // 32px dial * 2 = 64px
    private static final int COMPASS_PAD = 46;          // center inset from the corner

    // Game flow states
    private static final int PLAYING = 0;
    private static final int GAME_OVER = 1;
    private static final int VICTORY = 2;
    private static final int LEVEL_CLEAR = 3; // lid anim before the next map

    // HOME button hit area (bottom-center of the screen)
    private static final int HOME_BTN_W = 120;
    private static final int HOME_BTN_H = 34;

    // DEMO SKIP button hit area (top-right corner of the screen): jumps the
    // voyage to the next level (or straight to the victory card at the end)
    private static final int DEMO_BTN_W = 128;
    private static final int DEMO_BTN_H = 28;
    private static final int DEMO_BTN_PAD = 10;

    // ---- Ship sprites -----------------------------------------------------
    private final PixelSprite ship;               // normal sailing frames
    private final PixelSprite shootShip;          // cannon-fire frames (SPACE)

    // ---- Static world scenery (top-down seabed decor) ----------------------
    private final ArrayList<PixelSprite> scenery;
    // Scattered surface glints: each entry is {worldX, worldY, length, phase}
    private final ArrayList<double[]> glints = new ArrayList<>();

    // ---- World entities -----------------------------------------------------
    private final ArrayList<FloatingSprite> hazards;    // rocks
    private final ArrayList<FloatingSprite> seaweeds;   // interval-spawned weeds
    private final ArrayList<FloatingSprite> powerups;   // hearts + compasses
    private final ArrayList<ChestSprite> chests;        // exactly one, hidden
    private final ArrayList<CannonballSprite> cannonballs;
    private final ArrayList<EnemyShipSprite> enemies;   // chasing warships
    private final ArrayList<EnemyBallSprite> enemyBalls; // their red cannonballs
    // Reef walls: static stone sprites plus a coarse solid-cell grid that
    // blocks hulls and cannonballs alike (true = impassable cell)
    private final ArrayList<PixelSprite> walls = new ArrayList<>();
    private boolean[][] wallGrid = new boolean[0][0];
    private int wallCols = 0;
    private int wallRows = 0;

    // HUD heart icon (drawn repeatedly for each remaining life)
    private final PixelSprite heartIcon;
    // HUD compass showing the bearing to the hidden chest. It stays hidden
    // until a compass power-up is collected, which reveals the dial for
    // 3-5 seconds (the compassTicks countdown below).
    private final CompassSprite compass;
    // Lets Main swap back to the entry screen when HOME is clicked
    private GameActions actions = () -> { };

    // ---- Game state -------------------------------------------------------
    private final Timer timer;
    private final Set<Integer> keysDown = new HashSet<>();
    private final Random rng = new Random();
    private int state = PLAYING;
    private int score = 0;
    private int lives = 3;
    private int level = 1;
    private int shootTicks = 0;     // countdown for the cannon-fire animation
    private int fireCooldown = 0;   // countdown limiting SPACE re-fires
    private int invulnTicks = 0;    // countdown for post-hit blinking
    private int compassTicks = 0;   // countdown for the revealed HUD compass
    private int bannerTicks = 0;    // countdown for the level-up banner
    private int slowTicks = 0;      // countdown for the seaweed slowdown
    private int cheerTicks = 0;     // lid-open celebration before the next level
    private int shotsLeft = UNLIMITED_SHOTS; // cannon ammo (level 3 caps it at 10)
    private long elapsedTicks = 0;  // running voyage timer, in ticks
    private long finalTicks = 0;    // timer frozen on the end card
    private int spawnTimer = SEAWEED_SPAWN_TICKS;  // interval tracker for new weeds
    private int enemyTimer = FIRST_ENEMY_DELAY;    // interval tracker for raiders
    private double camX = 0;        // camera: world coord of the view's top-left
    private double camY = 0;
    private int wavePhase = 0;      // slow animation tracker for surface shimmer
    private boolean worldSeeded = false; // waits until the panel has a real size

    /*
     * GamePanel constructor
     * Builds every sprite, seeds the world, wires the keyboard, and starts
     * the game timer.
     */
    public GamePanel() {
        setFocusable(true);
        setBackground(Color.decode("#0a3b66")); // deep ocean blue

        // Player ship (both sprite sets live at the same world position and
        // bob up and down on the swell as they sail)
        ship = new PixelSprite("pirateSprite", 0, 0, SHIP_SCALE, true);
        shootShip = new PixelSprite("pirateSpriteShoot", 0, 0, SHIP_SCALE, true);

        scenery = new ArrayList<>();
        hazards = new ArrayList<>();
        seaweeds = new ArrayList<>();
        powerups = new ArrayList<>();
        chests = new ArrayList<>();
        cannonballs = new ArrayList<>();
        enemies = new ArrayList<>();
        enemyBalls = new ArrayList<>();

        heartIcon = new PixelSprite("heartSprite", 0, 0, 2);
        compass = new CompassSprite(COMPASS_SCALE);

        addKeyListener(new KeyHandler());
        MouseHandler mouse = new MouseHandler();
        addMouseListener(mouse);
        addMouseMotionListener(mouse);

        // The heartbeat of the game: one tick = update + repaint
        timer = new Timer(TICK_MS, e -> {
            update();
            repaint();
        });
        timer.start();
    }

    /*
     * setActions()
     * Installs the HOME callback (see GameActions).
     */
    public void setActions(GameActions actions) {
        this.actions = actions;
    }

    // ---- World geometry ---------------------------------------------------

    // The map is WORLD_MULT times the viewable panel in both directions
    private int worldW() {
        return Math.max(1, getWidth()) * WORLD_MULT;
    }

    private int worldH() {
        return Math.max(1, getHeight()) * WORLD_MULT;
    }

    /*
     * seedWorld()
     * Scatters chests, hazards, power-ups and seabed scenery across the
     * whole map so the 4x world feels inhabited from the first frame.
     */
    private void seedWorld() {
        int ww = worldW();
        int wh = worldH();

        // Reef walls go up first so every other placement can dodge the stone
        seedWalls(ww, wh);

        // Static scenery: rocks and seaweed patches on the seabed (frame frozen)
        for (int i = 0; i < 40; i++) {
            String folder = (i % 2 == 0) ? "RocksObjectSprite" : "seaweedSprite";
            double[] spot = openSpot(60, ww - 60, 60, wh - 60);
            PixelSprite patch = new PixelSprite(folder, spot[0], spot[1],
                    (i % 2 == 0) ? 3 : 4, false);
            patch.setAnimate(false);
            scenery.add(patch);
        }

        // Scattered surface glints: random world positions so the white
        // water dashes never line up in rows or columns
        glints.clear();
        int glintCount = Math.max(120, (int) ((long) ww * wh / 13000));
        for (int i = 0; i < glintCount; i++) {
            glints.add(new double[]{rng.nextDouble() * ww, rng.nextDouble() * wh,
                    5 + rng.nextDouble() * 16, rng.nextDouble() * Math.PI * 2});
        }

        // One single treasure chest, hidden out toward a random map corner,
        // far from the ship's world-center start and off the minimap; never
        // entombed inside a reef wall
        double chestX = ww / 2.0;
        double chestY = wh / 2.0;
        for (int tries = 0; tries < 40; tries++) {
            chestX = (rng.nextBoolean() ? rnd(0.06, 0.18) : rnd(0.82, 0.94)) * ww;
            chestY = (rng.nextBoolean() ? rnd(0.06, 0.18) : rnd(0.82, 0.94)) * wh;
            if (!rectBlocked(chestX, chestY, CHEST_SCALE * 32 * 0.9, CHEST_SCALE * 32 * 0.9)) {
                break;
            }
        }
        chests.add(new ChestSprite(chestX, chestY, CHEST_SCALE));
        // A cluster of rock patches around it breaks up the outline
        for (int i = 0; i < 3; i++) {
            PixelSprite cover = new PixelSprite("RocksObjectSprite",
                    chestX + rnd(-140, 140), chestY + rnd(-110, 110), 3, false);
            cover.setAnimate(false);
            scenery.add(cover);
        }

        for (int i = 0; i < 22; i++) {
            addRandomHazard(ww, wh);
        }
        for (int i = 0; i < 6; i++) {
            addRandomPowerup(ww, wh);
        }
        // A few seaweed fronds are already growing when the voyage begins
        for (int i = 0; i < 4; i++) {
            addRandomSeaweed(ww, wh);
        }
    }

    // ---- Game loop --------------------------------------------------------

    /*
     * update()
     * Advances everything by one tick: input, sailing, firing, spawning,
     * motion, collisions, camera. Pauses while the panel is not visible
     * (entry screen showing) or after game over until the player restarts.
     */
    private void update() {
        if (!isShowing()) {
            return;
        }

        // Between levels: the lid plays out, then the next map is seeded
        if (state == LEVEL_CLEAR) {
            elapsedTicks++; // the voyage clock keeps running between maps
            wavePhase = (wavePhase + 1) % 100000;
            if (bannerTicks > 0) {
                bannerTicks--;
            }
            cheerTicks--;
            if (cheerTicks <= 0) {
                advanceLevel();
            }
            return;
        }
        if (state != PLAYING) {
            return;
        }
        elapsedTicks++;

        // The world can only be laid out once the panel knows its size
        if (!worldSeeded && getWidth() > 0 && getHeight() > 0) {
            ship.setX(worldW() / 2.0);
            ship.setY(worldH() / 2.0);
            shootShip.setX(ship.getX());
            shootShip.setY(ship.getY());
            seedWorld();
            worldSeeded = true;
        }

        moveShip();
        spawnEntities();
        moveEntities();
        handleCollisions();
        updateCamera();

        // Tick down the temporary effect counters
        if (shootTicks > 0) {
            shootTicks--;
        }
        if (fireCooldown > 0) {
            fireCooldown--;
        }
        if (invulnTicks > 0) {
            invulnTicks--;
        }
        if (compassTicks > 0) {
            compassTicks--;
        }
        if (bannerTicks > 0) {
            bannerTicks--;
        }
        if (slowTicks > 0) {
            slowTicks--;
        }
        wavePhase = (wavePhase + 1) % 100000;
    }

    /*
     * moveShip()
     * W/A/S/D sail the ship in any direction across the world, clamped to
     * the map edges (slower while tangled in seaweed). Pressing A (or the
     * LEFT arrow) mirrors the hull to face left; pressing D (or the RIGHT
     * arrow) flips it back along its vertical axis to face right, so the
     * ship always looks where it is sailing and aims its cannon that way.
     */
    private void moveShip() {
        double x = ship.getX();
        double y = ship.getY();
        // Tangled in seaweed: the ship crawls until the rigging frees up
        double speed = slowTicks > 0 ? SHIP_SPEED * SLOW_FACTOR : SHIP_SPEED;
        if (keysDown.contains(KeyEvent.VK_A)) {
            x -= speed;
        }
        if (keysDown.contains(KeyEvent.VK_D)) {
            x += speed;
        }
        if (keysDown.contains(KeyEvent.VK_W)) {
            y -= speed;
        }
        if (keysDown.contains(KeyEvent.VK_S)) {
            y += speed;
        }

        // The unflipped hull faces LEFT (the cannon art is on its left), so
        // sailing left un-flips it and sailing right mirrors it along the
        // vertical axis. Arrow keys pick the facing the same way.
        if (keysDown.contains(KeyEvent.VK_A) || keysDown.contains(KeyEvent.VK_LEFT)) {
            ship.setFlipped(false);
            shootShip.setFlipped(false);
        }
        if (keysDown.contains(KeyEvent.VK_D) || keysDown.contains(KeyEvent.VK_RIGHT)) {
            ship.setFlipped(true);
            shootShip.setFlipped(true);
        }

        int halfW = ship.getScaledWidth() / 2;
        int halfH = ship.getScaledHeight() / 2;
        x = Math.max(halfW, Math.min(worldW() - halfW, x));
        y = Math.max(halfH, Math.min(worldH() - halfH, y));
        // Reef walls stop the hull on the axis it tried to cross, so sailing
        // at an angle still slides it along the stone instead of phasing in
        double hullW = ship.getScaledWidth() * 0.6;
        double hullH = ship.getScaledHeight() * 0.45;
        if (rectBlocked(x, ship.getY(), hullW, hullH)) {
            x = ship.getX();
        }
        if (rectBlocked(x, y, hullW, hullH)) {
            y = ship.getY();
        }
        ship.setX(x);
        ship.setY(y);
        shootShip.setX(x);
        shootShip.setY(y);
    }

    /*
     * fireCannon()
     * Triggered by the SPACE key: restarts the one-shot firing animation
     * and releases a cannonball from the bow in the facing direction.
     */
    private void fireCannon() {
        if (state != PLAYING || fireCooldown > 0 || !isShowing()) {
            return;
        }

        // Unflipped art aims its cannon to the LEFT; flipped aims RIGHT
        double dir = ship.isFlipped() ? 1 : -1;
        double muzzleX = ship.getX() + dir * (ship.getScaledWidth() * 0.32);
        double muzzleY = ship.getY() + ship.getScaledHeight() * 0.08;

        // Level 3 and beyond: the hold only has so many cannonballs
        if (shotsLeft == 0) {
            return; // dry: no shot left to fire
        }
        cannonballs.add(new CannonballSprite(muzzleX, muzzleY, dir * CANNONBALL_SPEED));
        if (shotsLeft != UNLIMITED_SHOTS) {
            shotsLeft--;
        }
        shootShip.resetFrame();
        shootTicks = SHOOT_ANIM_TICKS;
        fireCooldown = FIRE_COOLDOWN_TICKS;
    }

    /*
     * spawnEntities()
     * There is only ever the single hidden chest, so this only handles the
     * interval-based seaweed growth, the rocks parked on the shoals, and the
     * rare heart/compass power-ups. Rates scale gently with the current level.
     */
    private void spawnEntities() {
        int ww = worldW();
        int wh = worldH();

        // Seaweed: a new frond sprouts at a random spot at intervals (~4s)
        spawnTimer--;
        if (spawnTimer <= 0) {
            if (seaweeds.size() < MAX_SEAWEED) {
                addRandomSeaweed(ww, wh);
            }
            spawnTimer = SEAWEED_SPAWN_TICKS + (int) rnd(0, 30);
        }

        // Rocks: heavy hazard parked on the shoals anywhere in the world
        if (hazards.size() < MAX_HAZARDS && Math.random() < 0.012 + level * 0.001) {
            addRandomHazard(ww, wh);
        }

        // Power-ups: heart (extra life) or compass (treasure bearing)
        if (powerups.size() < MAX_POWERUPS && Math.random() < 0.007) {
            addRandomPowerup(ww, wh);
        }

        // Enemy warships: a new raider prowls in at intervals, more often as
        // the level climbs, but only while the treasure is still unclaimed
        enemyTimer--;
        if (enemyTimer <= 0) {
            if (!chests.isEmpty() && enemies.size() < MAX_ENEMIES) {
                addEnemyShip(ww, wh);
            }
            enemyTimer = Math.max(45, ENEMY_SPAWN_TICKS - level * 18)
                    + (int) rnd(0, 40);
        }
    }

    /*
     * addEnemyShip()
     * Drops a hostile ship in at a random edge of the world, off at a
     * distance so the player sees it bear down instead of taking a
     * point-blank broadside.
     */
    private void addEnemyShip(int ww, int wh) {
        double x;
        double y;
        boolean topBottom;
        switch (rng.nextInt(4)) {
            case 0:
                x = rnd(80, ww - 80);
                y = 80;
                topBottom = true;
                break;
            case 1:
                x = rnd(80, ww - 80);
                y = wh - 80;
                topBottom = true;
                break;
            case 2:
                x = 80;
                y = rnd(80, wh - 80);
                topBottom = false;
                break;
            default:
                x = ww - 80;
                y = rnd(80, wh - 80);
                topBottom = false;
        }
        // Drop the raider in open water: slide along the edge off any stone
        for (int i = 0; i < 24 && wallBlocked(x, y); i++) {
            if (topBottom) {
                x = rnd(80, ww - 80);
            } else {
                y = rnd(80, wh - 80);
            }
        }
        // Stagger the opening volley so a pack does not fire in unison
        enemies.add(new EnemyShipSprite(x, y, ENEMY_SCALE,
                (int) rnd(30, enemyFireTicks())));
    }

    // Place a rock hazard at a random open world spot
    private void addRandomHazard(int ww, int wh) {
        double[] spot = openSpot(60, ww - 60, 60, wh - 60);
        hazards.add(new FloatingSprite("RocksObjectSprite", spot[0], spot[1], 3, false, 0, 0));
    }

    // Sprout a seaweed frond at a random open world spot. It sways slowly
    // back and forth around the patch it took root in — a fixed little beat
    // of its own, never a reaction to where the player is sailing.
    private void addRandomSeaweed(int ww, int wh) {
        double[] spot = openSpot(150, ww - 150, 150, wh - 150);
        FloatingSprite weed = new FloatingSprite("seaweedSprite",
                spot[0], spot[1], 3, true, 0, 0);
        // amplitude (px) and swing rate (radians/tick) stay well away from stone
        weed.setSway(rnd(45, 105), rnd(0.02, 0.05));
        seaweeds.add(weed);
    }

    // Place a heart or compass power-up at a random open world spot
    private void addRandomPowerup(int ww, int wh) {
        double[] spot = openSpot(60, ww - 60, 60, wh - 60);
        boolean isHeart = Math.random() < 0.4;
        String folder = isHeart ? "heartSprite" : "compassSprites/compassPowerUp";
        int scale = isHeart ? 2 : 3;
        powerups.add(new FloatingSprite(folder, spot[0], spot[1], scale, true, 0, 0,
                isHeart ? "heart" : "compass"));
    }

    // Raiders pick up speed once the voyage reaches level 2
    private double enemySpeed() {
        return level >= 2 ? ENEMY_SPEED_L2 : ENEMY_SPEED;
    }

    // Raiders also shoot more often from level 2 on
    private int enemyFireTicks() {
        return level >= 2 ? ENEMY_FIRE_TICKS_L2 : ENEMY_FIRE_TICKS;
    }

    // ...and their red cannonballs fly faster too
    private double enemyBallSpeed() {
        return level >= 2 ? ENEMY_BALL_SPEED_L2 : ENEMY_BALL_SPEED;
    }

    // ---- Reef walls -------------------------------------------------------

    /*
     * seedWalls()
     * Raises a few reef walls (wallSprite/, 32px art at scale 3 = 96px
     * blocks) as straight runs of stone across the sea. The layout lives in
     * a coarse solid-cell grid: no hull and no cannonball can cross a stone
     * cell. Runs never touch the pocket of open water around the world-
     * center start, and a flood fill rejects any layout that would leave an
     * enclosed sea, so every spot on the map stays sailable.
     */
    private void seedWalls(int ww, int wh) {
        walls.clear();
        wallCols = Math.max(1, (int) Math.ceil(ww / (double) WALL_CELL));
        wallRows = Math.max(1, (int) Math.ceil(wh / (double) WALL_CELL));
        int centerC = (int) (ww / 2.0 / WALL_CELL);
        int centerR = (int) (wh / 2.0 / WALL_CELL);

        boolean[][] grid = null;
        for (int attempt = 0; attempt < 12 && grid == null; attempt++) {
            boolean[][] grown = new boolean[wallRows][wallCols];
            int runs = 4 + rng.nextInt(3);
            for (int i = 0; i < runs; i++) {
                boolean horizontal = rng.nextBoolean();
                int len = 3 + rng.nextInt(4);
                if (horizontal) {
                    int r = 1 + rng.nextInt(Math.max(1, wallRows - 2));
                    int c0 = 1 + rng.nextInt(Math.max(1, wallCols - len - 1));
                    for (int c = c0; c < c0 + len && c < wallCols - 1; c++) {
                        if (!inStartPocket(c, r, centerC, centerR)) {
                            grown[r][c] = true;
                        }
                    }
                } else {
                    int c = 1 + rng.nextInt(Math.max(1, wallCols - 2));
                    int r0 = 1 + rng.nextInt(Math.max(1, wallRows - len - 1));
                    for (int r = r0; r < r0 + len && r < wallRows - 1; r++) {
                        if (!inStartPocket(c, r, centerC, centerR)) {
                            grown[r][c] = true;
                        }
                    }
                }
            }
            if (openWaterConnected(grown, centerC, centerR)) {
                grid = grown;
            }
        }
        if (grid == null) {
            grid = new boolean[wallRows][wallCols]; // cramped map: keep it all sea
        }

        // One static wall block per solid cell; a random frame varies the stone
        for (int r = 0; r < wallRows; r++) {
            for (int c = 0; c < wallCols; c++) {
                if (grid[r][c]) {
                    double cx = Math.min((c + 0.5) * WALL_CELL, ww - WALL_CELL / 2.0);
                    double cy = Math.min((r + 0.5) * WALL_CELL, wh - WALL_CELL / 2.0);
                    PixelSprite block = new PixelSprite("wallSprite", cx, cy, WALL_SCALE, false);
                    block.setAnimate(false);
                    if (block.getFrameCount() > 1) {
                        block.setFrameIndex(rng.nextInt(block.getFrameCount()));
                    }
                    walls.add(block);
                }
            }
        }
        wallGrid = grid;
    }

    // True for cells inside the guaranteed-open pocket around the start
    private static boolean inStartPocket(int c, int r, int centerC, int centerR) {
        return Math.abs(c - centerC) <= START_CLEAR_CELLS
                && Math.abs(r - centerR) <= START_CLEAR_CELLS;
    }

    /*
     * Flood-fills the open cells (four-way) from the start: the layout only
     * survives when every patch of sea can still be sailed to, so the
     * treasure can never be buried inside an airtight ring of stone.
     */
    private boolean openWaterConnected(boolean[][] grid, int startC, int startR) {
        startC = (int) clampTo(startC, 0, wallCols - 1);
        startR = (int) clampTo(startR, 0, wallRows - 1);
        if (grid[startR][startC]) {
            return false;
        }
        boolean[] seen = new boolean[wallRows * wallCols];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        seen[startR * wallCols + startC] = true;
        queue.add(startR * wallCols + startC);
        int visited = 1;
        while (!queue.isEmpty()) {
            int idx = queue.poll();
            int c = idx % wallCols;
            int r = idx / wallCols;
            for (int[] d : WALL_NEIGHBORS) {
                if (d[0] != 0 && d[1] != 0) {
                    continue; // connectivity is conservative: orthogonal only
                }
                int nc = c + d[0];
                int nr = r + d[1];
                if (nc < 0 || nr < 0 || nc >= wallCols || nr >= wallRows
                        || grid[nr][nc] || seen[nr * wallCols + nc]) {
                    continue;
                }
                seen[nr * wallCols + nc] = true;
                visited++;
                queue.add(nr * wallCols + nc);
            }
        }
        int open = 0;
        for (int r = 0; r < wallRows; r++) {
            for (int c = 0; c < wallCols; c++) {
                if (!grid[r][c]) {
                    open++;
                }
            }
        }
        return visited == open;
    }

    /*
     * nextStepToward()
     * One breadth-first hop over the wall grid from (c0, r0) toward
     * (c1, r1): returns the next open cell on the shortest reef-free route
     * (diagonals only when they do not squeeze between two corners of
     * stone), or null when already there or no route exists.
     */
    private int[] nextStepToward(int c0, int r0, int c1, int r1) {
        if (c0 < 0 || r0 < 0 || c0 >= wallCols || r0 >= wallRows
                || c1 < 0 || r1 < 0 || c1 >= wallCols || r1 >= wallRows
                || wallGrid[r0][c0] || wallGrid[r1][c1]
                || (c0 == c1 && r0 == r1)) {
            return null;
        }
        int start = r0 * wallCols + c0;
        int goal = r1 * wallCols + c1;
        int[] parent = new int[wallRows * wallCols];
        Arrays.fill(parent, -2); // -2 unvisited, -1 the start cell
        parent[start] = -1;
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        queue.add(start);
        while (!queue.isEmpty()) {
            int idx = queue.poll();
            if (idx == goal) {
                break;
            }
            int c = idx % wallCols;
            int r = idx / wallCols;
            for (int[] d : WALL_NEIGHBORS) {
                int nc = c + d[0];
                int nr = r + d[1];
                if (nc < 0 || nr < 0 || nc >= wallCols || nr >= wallRows
                        || wallGrid[nr][nc]) {
                    continue;
                }
                // never cut diagonally between two solid corners
                if (d[0] != 0 && d[1] != 0
                        && (wallGrid[r][nc] || wallGrid[nr][c])) {
                    continue;
                }
                int next = nr * wallCols + nc;
                if (parent[next] != -2) {
                    continue;
                }
                parent[next] = idx;
                queue.add(next);
            }
        }
        if (parent[goal] == -2) {
            return null;
        }
        int cur = goal;
        while (parent[cur] != start) {
            cur = parent[cur];
        }
        return new int[]{cur % wallCols, cur / wallCols};
    }

    // Grid cell index of a world coordinate
    private static int cellCol(double x) {
        return (int) Math.floor(x / WALL_CELL);
    }

    private static int cellRow(double y) {
        return (int) Math.floor(y / WALL_CELL);
    }

    // True when (x, y) sits inside a solid wall cell
    private boolean wallBlocked(double x, double y) {
        int c = cellCol(x);
        int r = cellRow(y);
        if (c < 0 || r < 0 || c >= wallCols || r >= wallRows) {
            return false; // past the map edge: the world clamps handle it
        }
        return wallGrid[r][c];
    }

    // True when any corner of the box centered on (cx, cy) overlaps stone
    private boolean rectBlocked(double cx, double cy, double w, double h) {
        double dx = w / 2;
        double dy = h / 2;
        return wallBlocked(cx - dx, cy - dy) || wallBlocked(cx + dx, cy - dy)
                || wallBlocked(cx - dx, cy + dy) || wallBlocked(cx + dx, cy + dy);
    }

    // True when nothing but open water lies between two world points
    private boolean lineOpen(double x0, double y0, double x1, double y1) {
        double dist = Math.hypot(x1 - x0, y1 - y0);
        if (dist < 1) {
            return true;
        }
        double samples = Math.ceil(dist / (WALL_CELL / 3.0));
        for (int i = 1; i < samples; i++) {
            double t = i / samples;
            if (wallBlocked(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t)) {
                return false;
            }
        }
        return true;
    }

    // Random open-water spot inside the given bounds (falls back to the last
    // try on absurdly cramped maps; the wall runs leave plenty of sea)
    private double[] openSpot(double x0, double x1, double y0, double y1) {
        double x = 0;
        double y = 0;
        for (int i = 0; i < 40; i++) {
            x = rnd(x0, x1);
            y = rnd(y0, y1);
            if (!wallBlocked(x, y)) {
                break;
            }
        }
        return new double[]{x, y};
    }

    // Advance drifting seaweed, flying cannonballs, enemy ships, their
    // shot, and the chest animation
    private void moveEntities() {
        int ww = worldW();
        int wh = worldH();
        // Seaweed sways back and forth over the patch it took root in
        // (bounce() is a no-op safety net for fronds grown near the edge)
        for (FloatingSprite f : seaweeds) {
            f.update();
            f.bounce(ww, wh, 40);
        }
        for (Iterator<CannonballSprite> it = cannonballs.iterator(); it.hasNext(); ) {
            CannonballSprite b = it.next();
            b.update();
            // The ball stays visible until it sails past the edge of the
            // screen, leaves the world, or splinters against a reef wall
            double sx = toScreenX(b.getX());
            if (b.isOutOfWorld(ww) || sx < -40 || sx > getWidth() + 40
                    || wallBlocked(b.getX(), b.getY())) {
                it.remove();
            }
        }

        // Enemy ships steer toward the player, routing around the reef
        // walls, and loose a volley when they hold a clear firing lane
        for (EnemyShipSprite e : enemies) {
            double tx = ship.getX();
            double ty = ship.getY();
            if (!lineOpen(e.getX(), e.getY(), tx, ty)) {
                int[] step = nextStepToward(cellCol(e.getX()), cellRow(e.getY()),
                        cellCol(ship.getX()), cellRow(ship.getY()));
                if (step != null) {
                    tx = (step[0] + 0.5) * WALL_CELL;
                    ty = (step[1] + 0.5) * WALL_CELL;
                }
            }
            double oldX = e.getX();
            double oldY = e.getY();
            e.update(ship.getX(), ship.getY(), enemySpeed(), ENEMY_MIN_DIST, tx, ty);
            // Stone stops the hull on the axis it tried to cross, so a raider
            // slides along the reef instead of grinding into it
            double ew = e.getScaledWidth() * 0.55;
            double eh = e.getScaledHeight() * 0.4;
            if (rectBlocked(e.getX(), e.getY(), ew, eh)) {
                if (!rectBlocked(e.getX(), oldY, ew, eh)) {
                    e.setY(oldY);
                } else if (!rectBlocked(oldX, e.getY(), ew, eh)) {
                    e.setX(oldX);
                } else {
                    e.setX(oldX);
                    e.setY(oldY);
                }
            }
            if (e.canFire()) {
                double dist = Math.hypot(ship.getX() - e.getX(),
                        ship.getY() - e.getY());
                // Guns only speak when the shot has an open lane to the hull
                if (dist < ENEMY_RANGE
                        && lineOpen(e.getX(), e.getY(), ship.getX(), ship.getY())) {
                    // Shot leaves the gunwale just below the hull's centerline
                    enemyBalls.add(new EnemyBallSprite(
                            e.getX(), e.getY() + e.getScaledHeight() * 0.06,
                            ship.getX(), ship.getY(), enemyBallSpeed()));
                    e.startFiring();
                }
                e.setFireCooldown(enemyFireTicks() + (int) rnd(0, 40));
            }
        }

        // Enemy shot flies on until it leaves the screen, the world, or
        // smashes into a reef wall
        int worldWidth = worldW();
        for (Iterator<EnemyBallSprite> it = enemyBalls.iterator(); it.hasNext(); ) {
            EnemyBallSprite b = it.next();
            b.update();
            double sx = toScreenX(b.getX());
            double sy = toScreenY(b.getY());
            if (sx < -40 || sx > getWidth() + 40 || sy < -40 || sy > getHeight() + 40
                    || b.getX() < -60 || b.getX() > worldWidth + 60
                    || b.getY() < -60 || b.getY() > worldH() + 60
                    || wallBlocked(b.getX(), b.getY())) {
                it.remove();
            }
        }

        // Retire the chest once its opening animation has finished
        chests.removeIf(ChestSprite::isOpenedAndDone);
    }

    /*
     * updateCamera()
     * Keeps the ship centered in the view, clamped so the camera never
     * pans past the edges of the 4x map.
     */
    private void updateCamera() {
        camX = clampTo(ship.getX() - getWidth() / 2.0, 0, Math.max(0, worldW() - getWidth()));
        camY = clampTo(ship.getY() - getHeight() / 2.0, 0, Math.max(0, worldH() - getHeight()));
    }

    /*
     * handleCollisions()
     * Cannonballs vs the chest/hazards first, then the ship's hit-box
     * against the chest, the seaweed (slowdown), power-ups, and rock hazards.
     */
    private void handleCollisions() {
        // Cannonballs blast hazards and spring the hidden chest's lid
        for (Iterator<CannonballSprite> bi = cannonballs.iterator(); bi.hasNext(); ) {
            CannonballSprite b = bi.next();
            Rectangle ballBox = rectAround(b.getX(), b.getY(),
                    b.getRadius() * 2.4, b.getRadius() * 2.4);

            boolean hit = false;
            for (ChestSprite c : chests) {
                if (!c.isOpening()
                        && ballBox.intersects(rectAround(c.getX(), c.getY(),
                        c.getScaledWidth() * 0.8, c.getScaledHeight() * 0.8))) {
                    collectChest(c);
                    hit = true;
                }
            }
            for (Iterator<FloatingSprite> hi = hazards.iterator(); hi.hasNext() && !hit; ) {
                FloatingSprite hz = hi.next();
                if (ballBox.intersects(rectAround(hz.getX(), hz.getY(),
                        hz.getScaledWidth() * 0.7, hz.getScaledHeight() * 0.7))) {
                    hi.remove();
                    hit = true;
                }
            }
           for (Iterator<FloatingSprite> si = seaweeds.iterator(); si.hasNext() && !hit; ) {
               FloatingSprite sw = si.next();
               if (ballBox.intersects(rectAround(sw.getX(), sw.getY(),
                       sw.getScaledWidth() * 0.7, sw.getScaledHeight() * 0.7))) {
                   si.remove();
                   hit = true;
               }
           }
           // A single cannonball is enough to send an enemy hull to the depths
           for (Iterator<EnemyShipSprite> ei = enemies.iterator(); ei.hasNext() && !hit; ) {
               EnemyShipSprite e = ei.next();
               if (ballBox.intersects(rectAround(e.getX(), e.getY(),
                       e.getScaledWidth() * 0.8, e.getScaledHeight() * 0.8))) {
                   ei.remove();
                   score += ENEMY_KILL_SCORE;
                   hit = true;
               }
           }
           if (hit) {
               bi.remove();
           }
       }

        Rectangle shipBox = shipHitbox();

        // Sailing over the hidden chest: the lid opens and the voyage ends
        for (ChestSprite c : chests) {
            if (!c.isOpening()
                    && shipBox.intersects(rectAround(c.getX(), c.getY(),
                    c.getScaledWidth() * 0.8, c.getScaledHeight() * 0.8))) {
                collectChest(c);
                return; // the claim is final; skip the rest of this tick
            }
        }

        // Seaweed: grazing a frond tangles the rigging and slows the ship 4s
        for (FloatingSprite sw : seaweeds) {
            if (shipBox.intersects(rectAround(sw.getX(), sw.getY(),
                    sw.getScaledWidth() * 0.7, sw.getScaledHeight() * 0.7))) {
                slowTicks = SLOW_TICKS;
            }
        }

        // Power-ups -> heart life or compass reveal
        for (Iterator<FloatingSprite> it = powerups.iterator(); it.hasNext(); ) {
            FloatingSprite p = it.next();
            if (shipBox.intersects(rectAround(p.getX(), p.getY(),
                    p.getScaledWidth() * 0.8, p.getScaledHeight() * 0.8))) {
                it.remove();
                if ("heart".equals(p.getKind())) {
                    lives = Math.min(MAX_LIVES, lives + 1);
                } else {
                    // Compass power-up: reveal the treasure bearing 3-5 seconds
                    compassTicks = (int) rnd(COMPASS_MIN_TICKS, COMPASS_MAX_TICKS);
                }
            }
        }

        // Hazards -> lose a life unless still blinking
        for (Iterator<FloatingSprite> it = hazards.iterator(); it.hasNext(); ) {
            FloatingSprite hz = it.next();
            if (shipBox.intersects(rectAround(hz.getX(), hz.getY(),
                    hz.getScaledWidth() * 0.6, hz.getScaledHeight() * 0.6))) {
                it.remove();
                takeHit();
                return; // one hit per tick is plenty
            }
        }

        // Enemy cannonballs -> the same life cost as a rock, then splash
        for (Iterator<EnemyBallSprite> it = enemyBalls.iterator(); it.hasNext(); ) {
            EnemyBallSprite b = it.next();
            if (shipBox.intersects(rectAround(b.getX(), b.getY(),
                    b.getRadius() * 2.4, b.getRadius() * 2.4))) {
                it.remove();
                if (invulnTicks == 0) {
                    takeHit();
                    return;
                }
            }
        }
    }

    /*
     * collectChest()
     * Claiming the treasure: +100 and the lid animation starts. On the
     * final level the voyage ends on the victory card (with the timer
     * frozen); otherwise the game enters LEVEL_CLEAR, and once the lid
     * has played out, advanceLevel() re-seeds the map and sails the ship
     * back to its starting position with added difficulty.
     */
    private void collectChest(ChestSprite c) {
        c.startOpening();
        score += 100;
        if (level >= FINAL_LEVEL) {
            finalTicks = elapsedTicks;
            state = VICTORY;
        } else {
            cheerTicks = CHEER_TICKS;
            state = LEVEL_CLEAR;
        }
    }

    /*
     * advanceLevel()
     * Runs after the lid animation: the next level begins with a freshly
     * seeded map, the ship back at its center start, and the counters
     * cleaned. Level 2 speeds the raiders up (see enemySpeed(),
     * enemyFireTicks(), enemyBallSpeed()); level 3 limits the hold to
     * L3_SHOTS cannonballs. A banner announces what changed.
     */
    private void advanceLevel() {
        level++;
        hazards.clear();
        seaweeds.clear();
        powerups.clear();
        chests.clear();
        cannonballs.clear();
        enemies.clear();
        enemyBalls.clear();
        scenery.clear();
        shootTicks = 0;
        fireCooldown = 0;
        invulnTicks = 0;
        compassTicks = 0;
        slowTicks = 0;
        spawnTimer = SEAWEED_SPAWN_TICKS;
        enemyTimer = FIRST_ENEMY_DELAY;
        shotsLeft = level >= 3 ? L3_SHOTS : UNLIMITED_SHOTS;
        ship.setX(worldW() / 2.0);
        ship.setY(worldH() / 2.0);
        shootShip.setX(ship.getX());
        shootShip.setY(ship.getY());
        seedWorld();
        bannerTicks = BANNER_TICKS;
        updateCamera();
        state = PLAYING;
    }

    /*
     * skipLevel()
     * DEMO SKIP button: jumps straight to the next seeded map (or to the
     * victory card on the final level) without hunting for the chest. A
     * skip during the lid cheer resolves instantly; the voyage timer keeps
     * running, and end cards ignore the button.
     */
    private void skipLevel() {
        if (state == LEVEL_CLEAR) {
            cheerTicks = 0;
            advanceLevel();
        } else if (state == PLAYING) {
            if (level >= FINAL_LEVEL) {
                finalTicks = elapsedTicks;
                state = VICTORY;
            } else {
                advanceLevel();
            }
        }
    }

    /*
     * takeHit()
     * Shared damage routine: one life, a fresh blinking grace window, and
     * game over when the last heart is spent.
     */
    private void takeHit() {
        if (state != PLAYING) {
            return; // the voyage already ended
        }
        lives--;
        invulnTicks = INVULN_TICKS;
        if (lives <= 0) {
            finalTicks = elapsedTicks;
            state = GAME_OVER;
        }
    }

    // Format a tick count as m:ss for the voyage timer
    private static String formatTime(long ticks) {
        long seconds = (ticks * TICK_MS) / 1000;
        return (seconds / 60) + ":" + String.format("%02d", seconds % 60);
    }

    // ---- Geometry helpers -------------------------------------------------

    // The ship's vulnerable box: narrower than the art so near-misses feel fair
    private Rectangle shipHitbox() {
        int w = (int) (ship.getScaledWidth() * 0.55);
        int h = (int) (ship.getScaledHeight() * 0.45);
        return rectAround(ship.getX(), ship.getY(), w, h);
    }

    // Build an axis-aligned rectangle of the given size centered on (x, y)
    private static Rectangle rectAround(double x, double y, double w, double h) {
        return new Rectangle((int) (x - w / 2), (int) (y - h / 2), (int) w, (int) h);
    }

    // World/screen coordinate helpers
    private double toScreenX(double worldX) {
        return worldX - camX;
    }

    private double toScreenY(double worldY) {
        return worldY - camY;
    }

    private static double clampTo(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private double rnd(double lo, double hi) {
        return lo + rng.nextDouble() * (hi - lo);
    }

    // ---- Rendering --------------------------------------------------------

    /*
     * paintComponent()
     * Draw order: ocean -> scenery -> reef walls -> chests -> hazards ->
     * power-ups -> cannonballs -> ship -> HUD -> minimap -> game-over
     * overlay. Everything world-bound is shifted by the camera before drawing.
     */
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        int w = getWidth();
        int h = getHeight();

        drawOcean(g2, w, h);

        // Static seabed scenery
        for (PixelSprite s : scenery) {
            double sx = toScreenX(s.getX());
            double sy = toScreenY(s.getY());
            if (sx > -200 && sx < w + 200 && sy > -200 && sy < h + 200) {
                s.draw(g2, sx, sy, w, h);
            }
        }

        // Reef walls: solid stone the hulls and shot cannot cross
        for (PixelSprite s : walls) {
            double sx = toScreenX(s.getX());
            double sy = toScreenY(s.getY());
            if (sx > -160 && sx < w + 160 && sy > -160 && sy < h + 160) {
                s.draw(g2, sx, sy, w, h);
            }
        }

        // Floating world entities
        for (ChestSprite c : chests) {
            c.draw(g2, toScreenX(c.getX()), toScreenY(c.getY()), w, h);
        }
        for (FloatingSprite f : hazards) {
            f.draw(g2, toScreenX(f.getX()), toScreenY(f.getY()), w, h);
        }
        for (FloatingSprite sw : seaweeds) {
            sw.draw(g2, toScreenX(sw.getX()), toScreenY(sw.getY()), w, h);
        }
        for (FloatingSprite p : powerups) {
            p.draw(g2, toScreenX(p.getX()), toScreenY(p.getY()), w, h);
        }
        for (EnemyShipSprite e : enemies) {
            // Mirror the hull so it sails bow-first toward the player
            // (unflipped enemy art faces LEFT, like the pirate ship)
            e.setFlipped(e.getVx() > 0);
            e.draw(g2, toScreenX(e.getX()), toScreenY(e.getY()), w, h);
        }
        for (EnemyBallSprite b : enemyBalls) {
            b.draw(g2, toScreenX(b.getX()), toScreenY(b.getY()), w, h);
        }
        for (CannonballSprite b : cannonballs) {
            b.draw(g2, toScreenX(b.getX()), toScreenY(b.getY()), w, h);
        }

        drawShip(g2);
        drawHud(g2, w);
        drawCompass(g2, w, h);
        drawMinimap(g2, w, h);

        if (bannerTicks > 0 && state == PLAYING) {
            drawLevelBanner(g2, w, h);
        }

        if (state == GAME_OVER || state == VICTORY) {
            drawEndCard(g2, w, h);
        }
    }

    /*
     * drawOcean()
     * Top-down water: deep blue base plus lighter swells and drifting
     * surface glints, all anchored in world space so they scroll with the
     * camera. Nothing falls from the sky.
     */
    private void drawOcean(Graphics2D g2, int w, int h) {
        g2.setColor(Color.decode("#0e4a7c"));
        g2.fillRect(0, 0, w, h);

        // Broad swells: soft lighter bands that move slowly with the tide
        g2.setColor(new Color(30, 100, 150, 70));
        double bandH = 90;
        double swellDrift = (wavePhase * 0.15) % bandH;
        for (double y = -camY % bandH - bandH + swellDrift; y < h + bandH; y += bandH) {
            double off = Math.sin((y + camY) * 0.013 + wavePhase * 0.02) * 26;
            g2.fillOval((int) (-camX * 0.05 - 120 + off), (int) (y - 24), w + 480, 48);
        }

        // Glints: white pixel dashes at random scattered world positions
        // (no lattice), each rippling in place on its own phase
        g2.setColor(new Color(190, 230, 255, 85));
        double phase = wavePhase * 0.06;
        for (double[] gl : glints) {
            double sx = gl[0] - camX;
            double sy = gl[1] - camY;
            if (sx < -30 || sx > w + 30 || sy < -30 || sy > h + 30) {
                continue;  // off screen
            }
            double shimmer = 0.55 + 0.45 * Math.sin(phase + gl[3]);
            int len = (int) (gl[2] * shimmer);
            g2.fillRect((int) sx, (int) (sy + Math.sin(phase * 0.7 + gl[3]) * 2),
                    Math.max(2, len), 3);
        }
    }

    /*
     * drawShip()
     * Picks firing vs normal frames and blinks during invulnerability.
     */
    private void drawShip(Graphics2D g2) {
        PixelSprite active = shootTicks > 0 ? shootShip : ship;

        // Blink: hide the ship every other 4-tick window while invulnerable
        if (invulnTicks > 0 && (invulnTicks / 4) % 2 == 0) {
            return;
        }

        double sx = toScreenX(active.getX());
        double sy = toScreenY(active.getY());

        active.draw(g2, sx, sy, getWidth(), getHeight());

        // Tangled in seaweed: a few green wisps cling to the hull
        if (slowTicks > 0) {
            g2.setColor(new Color(60, 150, 70, 160));
            int sw = active.getScaledWidth();
            int sh = active.getScaledHeight();
            g2.fillOval((int) (sx - sw * 0.45), (int) (sy + sh * 0.28), 14, 8);
            g2.fillOval((int) (sx + sw * 0.12), (int) (sy + sh * 0.34), 10, 7);
            g2.fillOval((int) (sx - sw * 0.2), (int) (sy + sh * 0.4), 8, 6);
        }
    }

    /*
     * drawHud()
     * Score and level at the top-left, the DEMO SKIP button at the top
     * right with the hearts just beneath it, a compass countdown marker
     * while the reveal is active, and the HOME button.
     */
    private void drawHud(Graphics2D g2, int w) {
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 20));
        g2.drawString("Score: " + score, 14, 28);
        g2.drawString("Level " + level, 14, 54);

        // Running voyage timer: freezes on the end card
        g2.drawString("Time: " + formatTime(elapsedTicks), 14, 80);

        // Ammo: only shown once the levels start rationing the powder
        if (shotsLeft != UNLIMITED_SHOTS) {
            g2.setColor(shotsLeft <= 3 ? new Color(255, 120, 100) : Color.WHITE);
            g2.drawString("Shots: " + shotsLeft, 14, 106);
            g2.setColor(Color.WHITE);
        }

        // Hearts: one icon per remaining life, right-aligned under the
        // DEMO SKIP button
        for (int i = 0; i < lives; i++) {
            double hx = w - 44 - i * 70;
            heartIcon.draw(g2, hx, 76, w, getHeight());
        }

        int noteY = (shotsLeft == UNLIMITED_SHOTS) ? 104 : 130;
        if (compassTicks > 0) {
            g2.setColor(new Color(242, 224, 170));
            g2.setFont(new Font("SansSerif", Font.BOLD, 16));
            noteY += 24;
            g2.drawString("COMPASS " + ((compassTicks * TICK_MS) / 1000 + 1) + "s", 14, noteY);
        }
        if (slowTicks > 0) {
            g2.setColor(new Color(120, 220, 130));
            g2.setFont(new Font("SansSerif", Font.BOLD, 16));
            noteY += 24;
            g2.drawString("SEAWEED SLOWED " + ((slowTicks * TICK_MS) / 1000 + 1) + "s", 14, noteY);
        }
        if (state == VICTORY) {
            g2.setColor(new Color(242, 193, 78));
            g2.setFont(new Font("SansSerif", Font.BOLD, 16));
            noteY += 24;
            g2.drawString("TREASURE CLAIMED!", 14, noteY);
        }

        // HOME button: sails back to the title screen
        Rectangle hb = homeButtonRect();
        g2.setColor(new Color(4, 20, 38, 200));
        g2.fill(hb);
        g2.setColor(new Color(70, 140, 190));
        g2.draw(hb);
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 16));
        String homeMsg = "HOME";
        g2.drawString(homeMsg,
                hb.x + (hb.width - g2.getFontMetrics().stringWidth(homeMsg)) / 2,
                hb.y + (hb.height + g2.getFontMetrics().getAscent()) / 2 - 2);

        // DEMO SKIP button: jumps the voyage to the next level (or the
        // victory card on the final level) for quick demos
        Rectangle db = demoSkipButtonRect();
        g2.setColor(new Color(4, 20, 38, 200));
        g2.fill(db);
        g2.setColor(new Color(242, 193, 78));
        g2.draw(db);
        g2.setColor(new Color(242, 224, 170));
        g2.setFont(new Font("SansSerif", Font.BOLD, 14));
        String skipMsg = "DEMO SKIP";
        g2.drawString(skipMsg,
                db.x + (db.width - g2.getFontMetrics().stringWidth(skipMsg)) / 2,
                db.y + (db.height + g2.getFontMetrics().getAscent()) / 2 - 2);
    }

    // The HOME button's hit area, centered at the bottom of the screen
    private Rectangle homeButtonRect() {
        return rectAround(getWidth() / 2.0,
                getHeight() - HOME_BTN_H / 2.0 - 8, HOME_BTN_W, HOME_BTN_H);
    }

    // The DEMO SKIP button's hit area, tucked into the top-right corner
    private Rectangle demoSkipButtonRect() {
        return new Rectangle(getWidth() - DEMO_BTN_PAD - DEMO_BTN_W, 8,
                DEMO_BTN_W, DEMO_BTN_H);
    }

    /*
     * drawCompass()
     * Bottom-left HUD treasure compass: picks the dial from compassSprites/
     * whose needle points along the vector from the ship to the hidden chest.
     * Both live in world coordinates, so the bearing updates every tick as
     * the ship sails and the chest holds its ground. The dial is only
     * painted while a compass power-up reveal is active (compassTicks).
     */
    private void drawCompass(Graphics2D g2, int w, int h) {
        // The dial only appears while a compass power-up reveal is running
        if (compassTicks <= 0) {
            return;
        }
        double cx = COMPASS_PAD;
        double cy = h - COMPASS_PAD - 10;
        double dx = 0;
        double dy = 0;

        // The reveal aims at the hidden treasure the whole time it is shown
        if (!chests.isEmpty()) {
            ChestSprite c = chests.get(0);
            dx = c.getX() - ship.getX();
            dy = c.getY() - ship.getY();
        }

        compass.draw(g2, cx, cy, dx, dy, w, h);
        g2.setColor(new Color(242, 224, 170));
        g2.setFont(new Font("SansSerif", Font.BOLD, 12));
        String label = "TREASURE";
        g2.drawString(label, (int) (cx - g2.getFontMetrics().stringWidth(label) / 2.0),
                (int) (cy + COMPASS_SCALE * 16 + 14));
    }

    /*
     * drawMinimap()
     * Bottom-right corner: the whole 4x world shrunk down, showing the
     * view rectangle, the ship, and hazards so players can navigate. The
     * hidden treasure chest deliberately does NOT appear here.
     */
    private void drawMinimap(Graphics2D g2, int w, int h) {
        int mapW = 160;
        int mapH = (int) ((double) mapW / worldW() * worldH());
        int mx = w - mapW - 12;
        int my = h - mapH - 12;
        double kx = (double) mapW / worldW();
        double ky = (double) mapH / worldH();

        g2.setColor(new Color(4, 20, 38, 190));
        g2.fillRect(mx - 2, my - 2, mapW + 4, mapH + 4);
        g2.setColor(new Color(70, 140, 190));
        g2.drawRect(mx - 2, my - 2, mapW + 4, mapH + 4);

        // Reef walls as grey blocks so the safe lanes can be planned
        g2.setColor(new Color(150, 150, 160));
        double cw = (double) mapW / Math.max(1, wallCols);
        double chh = (double) mapH / Math.max(1, wallRows);
        for (int r = 0; r < wallRows; r++) {
            for (int c = 0; c < wallCols; c++) {
                if (wallGrid[r][c]) {
                    g2.fillRect(mx + (int) (c * cw), my + (int) (r * chh),
                            Math.max(1, (int) Math.ceil(cw)),
                            Math.max(1, (int) Math.ceil(chh)));
                }
            }
        }

        // Rocks as red dots, seaweed as green dots (the chest stays hidden)
        g2.setColor(new Color(220, 90, 80));
        for (FloatingSprite f : hazards) {
            g2.fillRect(mx + (int) (f.getX() * kx), my + (int) (f.getY() * ky), 2, 2);
        }
        // Enemy warships as bright red blips so they can be tracked at a glance
        g2.setColor(new Color(255, 70, 60));
        for (EnemyShipSprite e : enemies) {
            g2.fillRect(mx + (int) (e.getX() * kx) - 1, my + (int) (e.getY() * ky) - 1, 4, 4);
        }
        g2.setColor(new Color(80, 200, 110));
        for (FloatingSprite sw : seaweeds) {
            g2.fillRect(mx + (int) (sw.getX() * kx), my + (int) (sw.getY() * ky), 2, 2);
        }

        // The current view window
        g2.setColor(new Color(255, 255, 255, 140));
        g2.drawRect(mx + (int) (camX * kx), my + (int) (camY * ky),
                (int) (getWidth() * kx), (int) (getHeight() * ky));

        // The ship
        g2.setColor(Color.WHITE);
        g2.fillOval(mx + (int) (ship.getX() * kx) - 2, my + (int) (ship.getY() * ky) - 2, 5, 5);
    }

    // Dim overlay + final score card: victory when the last treasure is
    // claimed, defeat when the last heart is spent. Both show the total
    // time the voyage took.
    private void drawEndCard(Graphics2D g2, int w, int h) {
        g2.setColor(new Color(0, 0, 0, 160));
        g2.fillRect(0, 0, w, h);

        g2.setColor(state == VICTORY ? new Color(242, 193, 78) : Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 42));
        String msg = state == VICTORY ? "Treasure Claimed!" : "Game Over!";
        g2.drawString(msg, (w - g2.getFontMetrics().stringWidth(msg)) / 2, h / 2 - 60);

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 24));
        String scoreMsg = "Final score: " + score + "  (Level " + level + ")";
        g2.drawString(scoreMsg, (w - g2.getFontMetrics().stringWidth(scoreMsg)) / 2, h / 2 - 10);

        String timeMsg = "Voyage time: " + formatTime(finalTicks);
        g2.drawString(timeMsg, (w - g2.getFontMetrics().stringWidth(timeMsg)) / 2, h / 2 + 24);

        String againMsg = "Press ENTER to sail again, or click HOME for the title screen";
        g2.setFont(new Font("SansSerif", Font.PLAIN, 18));
        g2.drawString(againMsg, (w - g2.getFontMetrics().stringWidth(againMsg)) / 2, h / 2 + 64);
    }

    // Brief gold banner shown when a new level begins
    private void drawLevelBanner(Graphics2D g2, int w, int h) {
        String msg = level >= 3 ? "LEVEL " + level + " - ONLY " + L3_SHOTS + " CANNON SHOTS!"
                : "LEVEL " + level + " - ENEMIES SAIL AND SHOOT FASTER!";
        g2.setFont(new Font("SansSerif", Font.BOLD, 30));
        int tw = g2.getFontMetrics().stringWidth(msg);
        int bx = (w - tw) / 2 - 18;
        int by = h / 3 - 30;
        g2.setColor(new Color(4, 20, 38, 190));
        g2.fillRoundRect(bx, by, tw + 36, 52, 14, 14);
        g2.setColor(new Color(242, 193, 78));
        g2.drawRoundRect(bx, by, tw + 36, 52, 14, 14);
        g2.drawString(msg, bx + 18, by + 34);
    }

    // ---- Restart ----------------------------------------------------------

    /*
     * resetGame()
     * Clears the board, re-seeds the world and returns to the PLAYING state.
     */
    private void resetGame() {
        hazards.clear();
        seaweeds.clear();
        powerups.clear();
        chests.clear();
        cannonballs.clear();
        enemies.clear();
        enemyBalls.clear();
        scenery.clear();
        score = 0;
        lives = 3;
        level = 1;
        shootTicks = 0;
        fireCooldown = 0;
        invulnTicks = 0;
        compassTicks = 0;
        bannerTicks = 0;
        slowTicks = 0;
        cheerTicks = 0;
        shotsLeft = UNLIMITED_SHOTS;
        elapsedTicks = 0;
        finalTicks = 0;
        spawnTimer = SEAWEED_SPAWN_TICKS;
        enemyTimer = FIRST_ENEMY_DELAY;
        ship.setFlipped(false);
        shootShip.setFlipped(false);
        ship.setX(worldW() / 2.0);
        ship.setY(worldH() / 2.0);
        shootShip.setX(ship.getX());
        shootShip.setY(ship.getY());
        seedWorld();
        worldSeeded = true;
        updateCamera();
        state = PLAYING;
    }

    /*
     * goHome()
     * Clears the board for the next voyage and asks Main to show the title
     * screen again.
     */
    private void goHome() {
        resetGame();
        actions.onHome();
    }

    /*
     * startNewVoyage()
     * Called by Main when START is pressed: re-seeds a fresh world if one
     * already exists (returning home mid-session), otherwise the first
     * update tick seeds it once the panel has a real size.
     */
    public void startNewVoyage() {
        if (worldSeeded) {
            resetGame();
        }
    }

    // ---- Keyboard ---------------------------------------------------------

    /*
     * KeyHandler
     * Tracks held keys for smooth WASD sailing and arrow flipping, fires the
     * cannon on SPACE, and watches ENTER to restart.
     */
    private class KeyHandler extends KeyAdapter {
        @Override
        public void keyPressed(KeyEvent e) {
            keysDown.add(e.getKeyCode());
            if (state != PLAYING && e.getKeyCode() == KeyEvent.VK_ENTER) {
                resetGame();
            }
            if (e.getKeyCode() == KeyEvent.VK_SPACE) {
                fireCannon();
            }
        }

        @Override
        public void keyReleased(KeyEvent e) {
            keysDown.remove(e.getKeyCode());
        }
    }

    /*
     * MouseHandler
     * Clicks on the HOME button sail back to the entry screen, and clicks
     * on the DEMO SKIP button jump to the next level; hovering either one
     * shows the hand cursor.
     */
    private class MouseHandler extends MouseAdapter {
        @Override
        public void mouseClicked(MouseEvent e) {
            if (homeButtonRect().contains(e.getPoint())) {
                goHome();
            } else if (demoSkipButtonRect().contains(e.getPoint())) {
                skipLevel();
            }
        }

        @Override
        public void mouseMoved(MouseEvent e) {
            Point pt = e.getPoint();
            setCursor(homeButtonRect().contains(pt)
                    || demoSkipButtonRect().contains(pt)
                    ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                    : Cursor.getDefaultCursor());
        }
    }
}
