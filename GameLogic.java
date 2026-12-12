import java.util.Random;

/**
 * GameLogic class
 * The pure rules engine behind "Pirate Plunder Chest Hunter", kept free of
 * Swing/AWT so every movement and state rule can be unit-tested on its own:
 * ship sailing (speed, seaweed slowdown, WASD movement, facing flips, world
 * clamping and reef-wall axis sliding), cannon firing (aim, muzzle offset,
 * cooldown and level-3 ammo rationing), damage and lives, the level state
 * machine (claim -> cheer -> advance, demo skip, game over, victory), the
 * power-up effects, spawn pacing, enemy difficulty scaling, the follow
 * camera and the collision math. GamePanel owns only sprites, rendering and
 * input plumbing; it drives all of these rules through this class.
 *
 * @author Purdue CS
 * @version December 12, 2026
 */
public final class GameLogic {

    // ---- Tuning constants (authoritative copy; GamePanel reads these) -----
    public static final int TICK_MS = 64;        // game loop period (~15.6 fps)
    public static final int SHIP_SCALE = 4;      // 32px art * 4 = 128px on screen
    public static final double SHIP_SPEED = 6;   // px per tick in any direction
    public static final double SLOW_FACTOR = 0.35;  // ship speed multiplier when tangled
    public static final int SLOW_TICKS = 63;     // ~4s seaweed slowdown
    public static final int WORLD_MULT = 4;      // map is 4x the viewable area
    public static final int CHEST_SCALE = 3;     // 32px chest art * 3 = 96px on screen
    public static final double CANNONBALL_SPEED = 9;  // px per tick off the gunwale
    public static final int SHOOT_ANIM_TICKS = 12;    // 3 firing frames * 4 ticks
    public static final int FIRE_COOLDOWN_TICKS = 10; // gap between cannon shots
    public static final int MAX_LIVES = 5;
    public static final int START_LIVES = 3;
    public static final int INVULN_TICKS = 60;   // ~4s blink after taking a hit
    public static final int COMPASS_MIN_TICKS = 47;   // ~3s compass reveal
    public static final int COMPASS_MAX_TICKS = 78;   // ~5s compass reveal
    public static final int BANNER_TICKS = 90;        // level-up banner time
    public static final int CHEER_TICKS = 55;         // lid animation before the new map
    public static final int FINAL_LEVEL = 3;          // claiming the chest here wins
    public static final int L3_SHOTS = 10;            // cannonballs allowed from level 3
    public static final int UNLIMITED_SHOTS = -1;     // levels 1-2: no ammo cap
    public static final int CHEST_SCORE = 100;        // claiming the treasure

    // Entity population caps so the big world stays lively but cheap
    public static final int MAX_HAZARDS = 40;
    public static final int MAX_POWERUPS = 8;
    public static final int MAX_SEAWEED = 12;
    public static final int SEAWEED_SPAWN_TICKS = 60;  // a new weed every ~4s

    // Enemy warships: chase the player and fire life-taking cannonballs
    public static final int ENEMY_SCALE = 3;           // 32px art * 3 = 96px hull
    public static final double ENEMY_SPEED = 3.2;      // px per tick, slower than the ship
    public static final double ENEMY_SPEED_L2 = 8.6;   // px per tick from level 2/3 on
    public static final int MAX_ENEMIES = 6;
    public static final int ENEMY_SPAWN_TICKS = 120;   // a new raider every ~8s
    public static final int ENEMY_FIRE_TICKS = 70;     // ~4.5s between enemy volleys
    public static final int ENEMY_FIRE_TICKS_L2 = 38;  // ~2.4s between volleys, level 2 on
    public static final int ENEMY_RANGE = 420;         // enemy guns reach (px)
    public static final double ENEMY_BALL_SPEED = 5.2; // px per tick, dodgeable
    public static final double ENEMY_BALL_SPEED_L2 = 11.5; // levels 2-3: screaming shot
    public static final int ENEMY_MIN_DIST = 150;      // raiders heave to off the hull
    public static final int ENEMY_KILL_SCORE = 25;     // one cannonball = one wreck
    public static final int FIRST_ENEMY_DELAY = 90;    // grace period before raiders

    // Spawn odds
    public static final double HAZARD_BASE_CHANCE = 0.012;
    public static final double HAZARD_LEVEL_BONUS = 0.001;
    public static final double POWERUP_CHANCE = 0.007;
    public static final double HEART_CHANCE = 0.4;

    // Hull hit-box proportions (narrower than the art so near-misses feel fair)
    public static final double HULL_W_RATIO = 0.55;
    public static final double HULL_H_RATIO = 0.45;
    // Proportions used when the hull slides along reef stone
    public static final double WALL_HULL_W_RATIO = 0.6;
    public static final double WALL_HULL_H_RATIO = 0.45;
    // Cannon muzzle offsets from the ship center
    public static final double MUZZLE_X_RATIO = 0.32;
    public static final double MUZZLE_Y_RATIO = 0.08;

    // Game flow states
    public static final int PLAYING = 0;
    public static final int GAME_OVER = 1;
    public static final int VICTORY = 2;
    public static final int LEVEL_CLEAR = 3; // lid anim before the next map

    /**
     * Blocker interface
     * Anything that can refuse a hull's rectangular footprint (the reef wall
     * grid implements this; tests can pass a simple lambda or OPEN_WATER).
     */
    public interface Blocker {
        boolean rectBlocked(double cx, double cy, double w, double h);
    }

    // A blocker that lets the ship sail anywhere (no reefs on the map)
    public static final Blocker OPEN_WATER = (cx, cy, w, h) -> false;

    /**
     * ShipInput class
     * One snapshot of the held movement keys for a single tick: WASD for
     * sailing, plus the facing choices made by A/D or the arrow keys.
     */
    public static final class ShipInput {
        public final boolean left;   // A held: sail west
        public final boolean right;  // D held: sail east
        public final boolean up;     // W held: sail north
        public final boolean down;   // S held: sail south
        public final boolean aimLeft;   // A or LEFT held: hull mirrors left
        public final boolean aimRight;  // D or RIGHT held: hull mirrors right

        public ShipInput(boolean left, boolean right, boolean up, boolean down,
                         boolean aimLeft, boolean aimRight) {
            this.left = left;
            this.right = right;
            this.up = up;
            this.down = down;
            this.aimLeft = aimLeft;
            this.aimRight = aimRight;
        }

        // No keys held
        public static ShipInput none() {
            return new ShipInput(false, false, false, false, false, false);
        }
    }

    // ---- Game state -------------------------------------------------------
    private final Random rng;
    private int state = PLAYING;
    private int score = 0;
    private int lives = START_LIVES;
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

    // Ship position in world coordinates and facing (true = mirrored right)
    private double shipX = 0;
    private double shipY = 0;
    private boolean facingRight = false;

    // Camera: world coord of the view's top-left corner
    private double camX = 0;
    private double camY = 0;

    /*
     * GameLogic constructor
     * A fresh voyage in the PLAYING state with a system-seeded random.
     */
    public GameLogic() {
        this(new Random());
    }

    /*
     * GameLogic constructor with an injected random
     * Tests pass a seeded Random so every interval and reveal is repeatable.
     */
    public GameLogic(Random rng) {
        this.rng = rng;
    }

    // ---- Accessors ---------------------------------------------------------

    public int getState() {
        return state;
    }

    public void setState(int state) {
        this.state = state;
    }

    public int getScore() {
        return score;
    }

    public void setScore(int score) {
        this.score = score;
    }

    public int getLives() {
        return lives;
    }

    public void setLives(int lives) {
        this.lives = lives;
    }

    public int getLevel() {
        return level;
    }

    public void setLevel(int level) {
        this.level = level;
    }

    public int getShootTicks() {
        return shootTicks;
    }

    public void setShootTicks(int shootTicks) {
        this.shootTicks = shootTicks;
    }

    public int getFireCooldown() {
        return fireCooldown;
    }

    public void setFireCooldown(int fireCooldown) {
        this.fireCooldown = fireCooldown;
    }

    public int getInvulnTicks() {
        return invulnTicks;
    }

    public void setInvulnTicks(int invulnTicks) {
        this.invulnTicks = invulnTicks;
    }

    public int getCompassTicks() {
        return compassTicks;
    }

    public void setCompassTicks(int compassTicks) {
        this.compassTicks = compassTicks;
    }

    public int getBannerTicks() {
        return bannerTicks;
    }

    public void setBannerTicks(int bannerTicks) {
        this.bannerTicks = bannerTicks;
    }

    public int getSlowTicks() {
        return slowTicks;
    }

    public void setSlowTicks(int slowTicks) {
        this.slowTicks = slowTicks;
    }

    public int getCheerTicks() {
        return cheerTicks;
    }

    public void setCheerTicks(int cheerTicks) {
        this.cheerTicks = cheerTicks;
    }

    public int getShotsLeft() {
        return shotsLeft;
    }

    public void setShotsLeft(int shotsLeft) {
        this.shotsLeft = shotsLeft;
    }

    public long getElapsedTicks() {
        return elapsedTicks;
    }

    public void setElapsedTicks(long elapsedTicks) {
        this.elapsedTicks = elapsedTicks;
    }

    public long getFinalTicks() {
        return finalTicks;
    }

    public void setShipPos(double x, double y) {
        this.shipX = x;
        this.shipY = y;
    }

    public double getShipX() {
        return shipX;
    }

    public double getShipY() {
        return shipY;
    }

    public boolean isFacingRight() {
        return facingRight;
    }

    public void setFacingRight(boolean facingRight) {
        this.facingRight = facingRight;
    }

    public double getCamX() {
        return camX;
    }

    public double getCamY() {
        return camY;
    }

    public int getSpawnTimer() {
        return spawnTimer;
    }

    public void setSpawnTimer(int spawnTimer) {
        this.spawnTimer = spawnTimer;
    }

    public int getEnemyTimer() {
        return enemyTimer;
    }

    public void setEnemyTimer(int enemyTimer) {
        this.enemyTimer = enemyTimer;
    }

    // ---- Ship movement ------------------------------------------------------

    // The sailing speed this tick: seaweed tangles slow the hull to a crawl
    public double currentSpeed() {
        return slowTicks > 0 ? SHIP_SPEED * SLOW_FACTOR : SHIP_SPEED;
    }

    /*
     * sailFrom()
     * Pure one-tick sailing step: apply WASD at the given speed and return
     * the moved {x, y} (before clamping and wall sliding).
     */
    public static double[] sailFrom(double x, double y, double speed, ShipInput in) {
        double nx = x;
        double ny = y;
        if (in.left) {
            nx -= speed;
        }
        if (in.right) {
            nx += speed;
        }
        if (in.up) {
            ny -= speed;
        }
        if (in.down) {
            ny += speed;
        }
        return new double[]{nx, ny};
    }

    // The facing this tick: aim-right wins ties, matching the original
    // left-then-right assignment order (holding A and D faces the hull right)
    public static boolean facingFrom(boolean aimLeft, boolean aimRight, boolean current) {
        if (aimRight) {
            return true;
        }
        if (aimLeft) {
            return false;
        }
        return current;
    }

    /*
     * moveShip()
     * Advance the ship one tick from a key snapshot: seaweed slowdown, WASD
     * sailing, facing flip (A/D or the arrows), clamping to the map edges,
     * and reef sliding on the axis the hull tried to cross.
     */
    public void moveShip(ShipInput in, double halfW, double halfH,
                         double hullW, double hullH, int worldW, int worldH,
                         Blocker blocker) {
        double x = shipX;
        double y = shipY;
        double[] moved = sailFrom(x, y, currentSpeed(), in);
        x = moved[0];
        y = moved[1];

        facingRight = facingFrom(in.aimLeft, in.aimRight, facingRight);

        x = clampTo(x, halfW, worldW - halfW);
        y = clampTo(y, halfH, worldH - halfH);

        Blocker wall = blocker == null ? OPEN_WATER : blocker;
        // A wall stops the hull only on the axis it tried to cross, so
        // sailing at an angle still slides it along the stone
        if (wall.rectBlocked(x, shipY, hullW, hullH)) {
            x = shipX;
        }
        if (wall.rectBlocked(x, y, hullW, hullH)) {
            y = shipY;
        }
        shipX = x;
        shipY = y;
    }

    // The ship returns to the world-center start (used on seed and level up)
    public void centerShip(int worldW, int worldH) {
        shipX = worldW / 2.0;
        shipY = worldH / 2.0;
    }

    // ---- Cannon firing ------------------------------------------------------

    // Unflipped hull art aims its cannon LEFT (-1); flipped aims RIGHT (+1)
    public static double cannonDir(boolean flipped) {
        return flipped ? 1 : -1;
    }

    // Where a shot leaves the gunwale for a hull at (x, y) with this facing
    public static double[] muzzlePosition(double x, double y, boolean flipped,
                                          int scaledW, int scaledH) {
        double dir = cannonDir(flipped);
        return new double[]{x + dir * (scaledW * MUZZLE_X_RATIO),
                y + scaledH * MUZZLE_Y_RATIO};
    }

    /*
     * tryFire()
     * One SPACE press: allowed only while playing, off cooldown and with a
     * shot in the hold. On success starts the firing animation, arms the
     * cooldown and spends one cannonball (levels 1-2 hold unlimited shots).
     */
    public boolean tryFire() {
        if (state != PLAYING || fireCooldown > 0) {
            return false;
        }
        if (shotsLeft == 0) {
            return false; // dry: no shot left to fire
        }
        if (shotsLeft != UNLIMITED_SHOTS) {
            shotsLeft--;
        }
        shootTicks = SHOOT_ANIM_TICKS;
        fireCooldown = FIRE_COOLDOWN_TICKS;
        return true;
    }

    // ---- Damage, scoring, power-ups ----------------------------------------

    /*
     * takeHit()
     * Shared damage routine: one life, a fresh blinking grace window, and
     * game over when the last heart is spent.
     */
    public void takeHit() {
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

    // A cannonball sending an enemy hull to the depths is worth a bounty
    public void addEnemyKill() {
        score += ENEMY_KILL_SCORE;
    }

    /*
     * collectChest()
     * Claiming the treasure: +100. On the final level the voyage ends on
     * the victory card (with the timer frozen); otherwise the game enters
     * LEVEL_CLEAR and the lid plays out before the next map.
     */
    public void collectChest() {
        score += CHEST_SCORE;
        if (level >= FINAL_LEVEL) {
            finalTicks = elapsedTicks;
            state = VICTORY;
        } else {
            cheerTicks = CHEER_TICKS;
            state = LEVEL_CLEAR;
        }
    }

    // A heart grants an extra life, up to the HUD's five heart slots
    public void collectHeart() {
        lives = Math.min(MAX_LIVES, lives + 1);
    }

    // A compass reveals the treasure bearing for the next 3-5 seconds
    public void collectCompass() {
        compassTicks = (int) rnd(COMPASS_MIN_TICKS, COMPASS_MAX_TICKS);
    }

    // Grazing seaweed tangles the rigging: the ship crawls for ~4 seconds
    public void tangleSeaweed() {
        slowTicks = SLOW_TICKS;
    }

    // ---- Level flow ----------------------------------------------------------

    /*
     * advanceLevel()
     * The next level begins: counters cleaned, the ship back at its center
     * start, level 3 rations the hold to L3_SHOTS cannonballs, and a banner
     * announces the change. The panel clears and re-seeds its world around
     * this call.
     */
    public int advanceLevel(int worldW, int worldH) {
        level++;
        shootTicks = 0;
        fireCooldown = 0;
        invulnTicks = 0;
        compassTicks = 0;
        slowTicks = 0;
        spawnTimer = SEAWEED_SPAWN_TICKS;
        enemyTimer = FIRST_ENEMY_DELAY;
        shotsLeft = level >= 3 ? L3_SHOTS : UNLIMITED_SHOTS;
        centerShip(worldW, worldH);
        bannerTicks = BANNER_TICKS;
        state = PLAYING;
        return level;
    }

    /*
     * tickLevelClear()
     * One tick of the between-levels cheer: the voyage clock keeps running,
     * the banner fades, and the cheer counts down. True when the lid has
     * played out and the next map should be seeded.
     */
    public boolean tickLevelClear() {
        elapsedTicks++;
        if (bannerTicks > 0) {
            bannerTicks--;
        }
        cheerTicks--;
        return cheerTicks <= 0;
    }

    /*
     * skipLevel()
     * DEMO SKIP: jumps straight to the next level (or to the victory card
     * on the final level) without hunting for the chest. A skip during the
     * lid cheer resolves instantly; the voyage timer keeps running, and
     * end cards ignore the button. True when the panel must re-seed its
     * world for the advanced level.
     */
    public boolean skipLevel(int worldW, int worldH) {
        if (state == LEVEL_CLEAR) {
            cheerTicks = 0;
            advanceLevel(worldW, worldH);
            return true;
        } else if (state == PLAYING) {
            if (level >= FINAL_LEVEL) {
                finalTicks = elapsedTicks;
                state = VICTORY;
                return false;
            }
            advanceLevel(worldW, worldH);
            return true;
        }
        return false; // game over / victory cards ignore the button
    }

    /*
     * resetGame()
     * A fresh voyage from the title: score, lives and level return to their
     * starting values, every countdown is cleared and the ship is back at
     * the world center facing left.
     */
    public void resetGame(int worldW, int worldH) {
        score = 0;
        lives = START_LIVES;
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
        facingRight = false;
        centerShip(worldW, worldH);
        state = PLAYING;
    }

    // ---- Timers and spawn pacing ---------------------------------------------

    // One playing tick off the voyage clock
    public void tickClock() {
        elapsedTicks++;
    }

    // Tick down the temporary effect counters at the end of a playing tick
    public void tickCountdowns() {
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
    }

    /*
     * seaweedDue()
     * True once per sprout interval (~4s plus a little jitter); the timer
     * resets whether or not the panel actually planted a frond (the weed
     * cap is the panel's call).
     */
    public boolean seaweedDue() {
        spawnTimer--;
        if (spawnTimer <= 0) {
            spawnTimer = SEAWEED_SPAWN_TICKS + (int) rnd(0, 30);
            return true;
        }
        return false;
    }

    // Rocks park on the shoals a little more often as the level climbs
    public double hazardChance() {
        return HAZARD_BASE_CHANCE + level * HAZARD_LEVEL_BONUS;
    }

    /*
     * enemyDue()
     * True once per raider interval; raiders prowl in faster as the level
     * climbs (floored so they never come in a solid wall).
     */
    public boolean enemyDue() {
        enemyTimer--;
        if (enemyTimer <= 0) {
            enemyTimer = Math.max(45, ENEMY_SPAWN_TICKS - level * 18)
                    + (int) rnd(0, 40);
            return true;
        }
        return false;
    }

    // Stagger a new raider's opening volley so a pack does not fire in unison
    public int firstEnemyVolleyDelay() {
        return (int) rnd(30, enemyFireTicks());
    }

    // ---- Enemy difficulty scaling --------------------------------------------

    // Raiders pick up speed once the voyage reaches level 2
    public double enemySpeed() {
        return level >= 2 ? ENEMY_SPEED_L2 : ENEMY_SPEED;
    }

    // Raiders also shoot more often from level 2 on
    public int enemyFireTicks() {
        return level >= 2 ? ENEMY_FIRE_TICKS_L2 : ENEMY_FIRE_TICKS;
    }

    // ...and their red cannonballs fly faster too
    public double enemyBallSpeed() {
        return level >= 2 ? ENEMY_BALL_SPEED_L2 : ENEMY_BALL_SPEED;
    }

    // ---- Camera ----------------------------------------------------------------

    /*
     * cameraFor()
     * Keeps the ship centered in the view, clamped so the camera never
     * pans past the edges of the multiplied-up map.
     */
    public static double[] cameraFor(double shipX, double shipY, int viewW,
                                     int viewH, int worldW, int worldH) {
        double cx = clampTo(shipX - viewW / 2.0, 0, Math.max(0, worldW - viewW));
        double cy = clampTo(shipY - viewH / 2.0, 0, Math.max(0, worldH - viewH));
        return new double[]{cx, cy};
    }

    // Move the camera to the result of cameraFor()
    public void setCamera(double camX, double camY) {
        this.camX = camX;
        this.camY = camY;
    }

    // ---- Geometry and formatting helpers ----------------------------------------

    // Axis-aligned overlap of two center-boxes, matching Rectangle.intersects
    public static boolean rectsOverlap(double cx1, double cy1, double w1, double h1,
                                       double cx2, double cy2, double w2, double h2) {
        int ax = (int) (cx1 - w1 / 2);
        int ay = (int) (cy1 - h1 / 2);
        int aw = (int) w1;
        int ah = (int) h1;
        int bx = (int) (cx2 - w2 / 2);
        int by = (int) (cy2 - h2 / 2);
        int bw = (int) w2;
        int bh = (int) h2;
        return ax < bx + bw && bx < ax + aw && ay < by + bh && by < ay + ah;
    }

    // The ship's vulnerable box: narrower than the art so near-misses feel fair
    public static boolean hitsShip(double shipCX, double shipCY, int scaledW,
                                   int scaledH, double otherCX, double otherCY,
                                   double otherW, double otherH) {
        return rectsOverlap(shipCX, shipCY, scaledW * HULL_W_RATIO,
                scaledH * HULL_H_RATIO, otherCX, otherCY, otherW, otherH);
    }

    public static double clampTo(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // Format a tick count as m:ss for the voyage timer
    public static String formatTime(long ticks) {
        long seconds = (ticks * TICK_MS) / 1000;
        return (seconds / 60) + ":" + String.format("%02d", seconds % 60);
    }

    // Whole seconds a countdown still shows, rounded up for the HUD note
    public static int hudSeconds(int ticks) {
        return (int) ((ticks * (long) TICK_MS) / 1000) + 1;
    }

    // Random double in [lo, hi)
    private double rnd(double lo, double hi) {
        return lo + rng.nextDouble() * (hi - lo);
    }
}
