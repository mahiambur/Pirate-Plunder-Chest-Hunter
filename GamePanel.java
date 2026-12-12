import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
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
 * This panel owns sprites, world seeding, rendering and input plumbing
 * only. Every movement and rules decision (sailing, firing, damage, the
 * level state machine, spawn pacing, enemy scaling, the camera and the
 * collision math) lives in {@link GameLogic}, and the reef-wall collision
 * grid with its flood-filled layouts and shortest-route steering lives in
 * {@link ReefGrid}; both are pure and unit-tested in their own right.
 *
 * @author Purdue CS
 * @version December 12, 2026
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
    // The game rules and their constants live in GameLogic (movement,
    // firing, damage, levels, enemies, camera); the reef grid and its
    // constants live in ReefGrid. This panel keeps only the numbers that
    // describe how the HUD buttons and the compass dial are laid out.
    private static final int WORLD_MULT = GameLogic.WORLD_MULT;

    // HUD compass: dial size and placement (bottom-left corner)
    private static final int COMPASS_SCALE = 2;         // 32px dial * 2 = 64px
    private static final int COMPASS_PAD = 46;          // center inset from the corner

    // HOME button hit area (bottom-center of the screen)
    private static final int HOME_BTN_W = 120;
    private static final int HOME_BTN_H = 34;

    // DEMO SKIP button hit area (top-right corner of the screen): jumps the
    // voyage to the next level (or straight to the victory card at the end)
    private static final int DEMO_BTN_W = 128;
    private static final int DEMO_BTN_H = 28;
    private static final int DEMO_BTN_PAD = 10;

    // ---- Rules engine -------------------------------------------------------
    // The single source of truth for the voyage: ship position and facing,
    // score/lives/level, every countdown, ammo, spawn pacing, the camera and
    // the level state machine. Kept free of Swing so it can be unit-tested.
    private final GameLogic logic = new GameLogic();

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
    // Reef walls: static stone sprites plus the coarse solid-cell grid that
    // blocks hulls and cannonballs alike. All grid rules live in ReefGrid.
    private final ArrayList<PixelSprite> walls = new ArrayList<>();
    private ReefGrid reef = new ReefGrid(new boolean[0][0]);

    // HUD heart icon (drawn repeatedly for each remaining life)
    private final PixelSprite heartIcon;
    // HUD compass showing the bearing to the hidden chest. It stays hidden
    // until a compass power-up is collected, which reveals the dial for
    // 3-5 seconds (the compassTicks countdown in GameLogic).
    private final CompassSprite compass;
    // Lets Main swap back to the entry screen when HOME is clicked
    private GameActions actions = () -> { };

    // ---- Panel state --------------------------------------------------------
    private final Timer timer;
    private final Set<Integer> keysDown = new HashSet<>();
    private final Random rng = new Random();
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
        ship = new PixelSprite("pirateSprite", 0, 0, GameLogic.SHIP_SCALE, true);
        shootShip = new PixelSprite("pirateSpriteShoot", 0, 0, GameLogic.SHIP_SCALE, true);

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
        timer = new Timer(GameLogic.TICK_MS, e -> {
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

    // Accessor for the rules engine (used by the JUnit logic tests)
    public GameLogic getLogic() {
        return logic;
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
            double[] spot = reef.openSpot(60, ww - 60, 60, wh - 60, rng);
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
            if (!reef.rectBlocked(chestX, chestY,
                    GameLogic.CHEST_SCALE * 32 * 0.9, GameLogic.CHEST_SCALE * 32 * 0.9)) {
                break;
            }
        }
        chests.add(new ChestSprite(chestX, chestY, GameLogic.CHEST_SCALE));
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
     * All decisions route through the GameLogic rules engine.
     */
    private void update() {
        if (!isShowing()) {
            return;
        }

        // Between levels: the lid plays out, then the next map is seeded
        if (logic.getState() == GameLogic.LEVEL_CLEAR) {
            wavePhase = (wavePhase + 1) % 100000;
            if (logic.tickLevelClear()) {
                advanceLevel();
            }
            return;
        }
        if (logic.getState() != GameLogic.PLAYING) {
            return;
        }
        logic.tickClock();

        // The world can only be laid out once the panel knows its size
        if (!worldSeeded && getWidth() > 0 && getHeight() > 0) {
            logic.centerShip(worldW(), worldH());
            syncShipSprites();
            seedWorld();
            worldSeeded = true;
        }

        moveShip();
        spawnEntities();
        moveEntities();
        handleCollisions();
        updateCamera();

        // Tick down the temporary effect counters
        logic.tickCountdowns();
        wavePhase = (wavePhase + 1) % 100000;
    }

    // Copy the logic's ship position and facing onto both player sprites
    private void syncShipSprites() {
        double x = logic.getShipX();
        double y = logic.getShipY();
        ship.setX(x);
        ship.setY(y);
        shootShip.setX(x);
        shootShip.setY(y);
        ship.setFlipped(logic.isFacingRight());
        shootShip.setFlipped(logic.isFacingRight());
    }

    /*
     * moveShip()
     * W/A/S/D sail the ship in any direction across the world, clamped to
     * the map edges (slower while tangled in seaweed). Pressing A (or the
     * LEFT arrow) mirrors the hull to face left; pressing D (or the RIGHT
     * arrow) flips it back along its vertical axis to face right, so the
     * ship always looks where it is sailing and aims its cannon that way.
     * The sailing math itself lives in GameLogic.moveShip().
     */
    private void moveShip() {
        GameLogic.ShipInput in = new GameLogic.ShipInput(
                keysDown.contains(KeyEvent.VK_A),
                keysDown.contains(KeyEvent.VK_D),
                keysDown.contains(KeyEvent.VK_W),
                keysDown.contains(KeyEvent.VK_S),
                keysDown.contains(KeyEvent.VK_A) || keysDown.contains(KeyEvent.VK_LEFT),
                keysDown.contains(KeyEvent.VK_D) || keysDown.contains(KeyEvent.VK_RIGHT));

        logic.moveShip(in,
                ship.getScaledWidth() / 2.0,
                ship.getScaledHeight() / 2.0,
                ship.getScaledWidth() * GameLogic.WALL_HULL_W_RATIO,
                ship.getScaledHeight() * GameLogic.WALL_HULL_H_RATIO,
                worldW(), worldH(), reef);
        syncShipSprites();
    }

    /*
     * fireCannon()
     * Triggered by the SPACE key: GameLogic decides whether the shot is
     * allowed (playing, off cooldown, powder left), then the panel starts
     * the one-shot firing animation and releases the cannonball from the
     * bow in the facing direction.
     */
    private void fireCannon() {
        if (!isShowing()) {
            return;
        }
        if (!logic.tryFire()) {
            return;
        }

        // Unflipped art aims its cannon to the LEFT; flipped aims RIGHT
        double dir = GameLogic.cannonDir(logic.isFacingRight());
        double[] muzzle = GameLogic.muzzlePosition(logic.getShipX(), logic.getShipY(),
                logic.isFacingRight(), ship.getScaledWidth(), ship.getScaledHeight());

        cannonballs.add(new CannonballSprite(muzzle[0], muzzle[1],
                dir * GameLogic.CANNONBALL_SPEED));
        shootShip.resetFrame();
    }

    /*
     * spawnEntities()
     * There is only ever the single hidden chest, so this only handles the
     * interval-based seaweed growth, the rocks parked on the shoals, and the
     * rare heart/compass power-ups. The pacing lives in GameLogic; rates
     * scale gently with the current level.
     */
    private void spawnEntities() {
        int ww = worldW();
        int wh = worldH();

        // Seaweed: a new frond sprouts at a random spot at intervals (~4s)
        if (logic.seaweedDue() && seaweeds.size() < GameLogic.MAX_SEAWEED) {
            addRandomSeaweed(ww, wh);
        }

        // Rocks: heavy hazard parked on the shoals anywhere in the world
        if (hazards.size() < GameLogic.MAX_HAZARDS
                && Math.random() < logic.hazardChance()) {
            addRandomHazard(ww, wh);
        }

        // Power-ups: heart (extra life) or compass (treasure bearing)
        if (powerups.size() < GameLogic.MAX_POWERUPS
                && Math.random() < GameLogic.POWERUP_CHANCE) {
            addRandomPowerup(ww, wh);
        }

        // Enemy warships: a new raider prowls in at intervals, more often as
        // the level climbs, but only while the treasure is still unclaimed
        if (logic.enemyDue() && !chests.isEmpty()
                && enemies.size() < GameLogic.MAX_ENEMIES) {
            addEnemyShip(ww, wh);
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
        for (int i = 0; i < 24 && reef.blocked(x, y); i++) {
            if (topBottom) {
                x = rnd(80, ww - 80);
            } else {
                y = rnd(80, wh - 80);
            }
        }
        // Stagger the opening volley so a pack does not fire in unison
        enemies.add(new EnemyShipSprite(x, y, GameLogic.ENEMY_SCALE,
                logic.firstEnemyVolleyDelay()));
    }

    // Place a rock hazard at a random open world spot
    private void addRandomHazard(int ww, int wh) {
        double[] spot = reef.openSpot(60, ww - 60, 60, wh - 60, rng);
        hazards.add(new FloatingSprite("RocksObjectSprite", spot[0], spot[1], 3, false, 0, 0));
    }

    // Sprout a seaweed frond at a random open world spot. It sways slowly
    // back and forth around the patch it took root in — a fixed little beat
    // of its own, never a reaction to where the player is sailing.
    private void addRandomSeaweed(int ww, int wh) {
        double[] spot = reef.openSpot(150, ww - 150, 150, wh - 150, rng);
        FloatingSprite weed = new FloatingSprite("seaweedSprite",
                spot[0], spot[1], 3, true, 0, 0);
        // amplitude (px) and swing rate (radians/tick) stay well away from stone
        weed.setSway(rnd(45, 105), rnd(0.02, 0.05));
        seaweeds.add(weed);
    }

    // Place a heart or compass power-up at a random open world spot
    private void addRandomPowerup(int ww, int wh) {
        double[] spot = reef.openSpot(60, ww - 60, 60, wh - 60, rng);
        boolean isHeart = Math.random() < GameLogic.HEART_CHANCE;
        String folder = isHeart ? "heartSprite" : "compassSprites/compassPowerUp";
        int scale = isHeart ? 2 : 3;
        powerups.add(new FloatingSprite(folder, spot[0], spot[1], scale, true, 0, 0,
                isHeart ? "heart" : "compass"));
    }

    // ---- Reef walls -------------------------------------------------------

    /*
     * seedWalls()
     * Raises a few reef walls (wallSprite/, 32px art at scale 3 = 96px
     * blocks) as straight runs of stone across the sea. All layout rules
     * (open start pocket, connected sea) live in ReefGrid.generate(); the
     * panel only turns each solid cell into a frozen wall sprite.
     */
    private void seedWalls(int ww, int wh) {
        walls.clear();
        reef = ReefGrid.generate(ww, wh, rng);

        // One static wall block per solid cell; a random frame varies the stone
        for (int[] cell : reef.solidCells()) {
            int r = cell[0];
            int c = cell[1];
            double cx = Math.min(ReefGrid.cellCenterX(c), ww - ReefGrid.WALL_CELL / 2.0);
            double cy = Math.min(ReefGrid.cellCenterY(r), wh - ReefGrid.WALL_CELL / 2.0);
            PixelSprite block = new PixelSprite("wallSprite", cx, cy, ReefGrid.WALL_SCALE, false);
            block.setAnimate(false);
            if (block.getFrameCount() > 1) {
                block.setFrameIndex(rng.nextInt(block.getFrameCount()));
            }
            walls.add(block);
        }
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
                    || reef.blocked(b.getX(), b.getY())) {
                it.remove();
            }
        }

        // Enemy ships steer toward the player, routing around the reef
        // walls, and loose a volley when they hold a clear firing lane
        for (EnemyShipSprite e : enemies) {
            double tx = logic.getShipX();
            double ty = logic.getShipY();
            double[] waypoint = reef.waypointToward(e.getX(), e.getY(), tx, ty);
            if (waypoint != null) {
                tx = waypoint[0];
                ty = waypoint[1];
            }
            double oldX = e.getX();
            double oldY = e.getY();
            e.update(logic.getShipX(), logic.getShipY(), logic.enemySpeed(),
                    GameLogic.ENEMY_MIN_DIST, tx, ty);
            // Stone stops the hull on the axis it tried to cross, so a raider
            // slides along the reef instead of grinding into it
            double ew = e.getScaledWidth() * 0.55;
            double eh = e.getScaledHeight() * 0.4;
            if (reef.rectBlocked(e.getX(), e.getY(), ew, eh)) {
                if (!reef.rectBlocked(e.getX(), oldY, ew, eh)) {
                    e.setY(oldY);
                } else if (!reef.rectBlocked(oldX, e.getY(), ew, eh)) {
                    e.setX(oldX);
                } else {
                    e.setX(oldX);
                    e.setY(oldY);
                }
            }
            if (e.canFire()) {
                double dist = Math.hypot(logic.getShipX() - e.getX(),
                        logic.getShipY() - e.getY());
                // Guns only speak when the shot has an open lane to the hull
                if (dist < GameLogic.ENEMY_RANGE
                        && reef.lineOpen(e.getX(), e.getY(),
                        logic.getShipX(), logic.getShipY())) {
                    // Shot leaves the gunwale just below the hull's centerline
                    enemyBalls.add(new EnemyBallSprite(
                            e.getX(), e.getY() + e.getScaledHeight() * 0.06,
                            logic.getShipX(), logic.getShipY(), logic.enemyBallSpeed()));
                    e.startFiring();
                }
                e.setFireCooldown(logic.enemyFireTicks() + (int) rnd(0, 40));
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
                    || reef.blocked(b.getX(), b.getY())) {
                it.remove();
            }
        }

        // Retire the chest once its opening animation has finished
        chests.removeIf(ChestSprite::isOpenedAndDone);
    }

    /*
     * updateCamera()
     * Keeps the ship centered in the view, clamped so the camera never
     * pans past the edges of the 4x map. The math lives in
     * GameLogic.cameraFor().
     */
    private void updateCamera() {
        double[] cam = GameLogic.cameraFor(logic.getShipX(), logic.getShipY(),
                getWidth(), getHeight(), worldW(), worldH());
        camX = cam[0];
        camY = cam[1];
        logic.setCamera(camX, camY);
    }

    /*
     * handleCollisions()
     * Cannonballs vs the chest/hazards first, then the ship's hit-box
     * against the chest, the seaweed (slowdown), power-ups, and rock hazards.
     * Every score/lives/countdown decision routes through GameLogic.
     */
    private void handleCollisions() {
        double shipX = logic.getShipX();
        double shipY = logic.getShipY();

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
                   logic.addEnemyKill();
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
                logic.tangleSeaweed();
            }
        }

        // Power-ups -> heart life or compass reveal
        for (Iterator<FloatingSprite> it = powerups.iterator(); it.hasNext(); ) {
            FloatingSprite p = it.next();
            if (shipBox.intersects(rectAround(p.getX(), p.getY(),
                    p.getScaledWidth() * 0.8, p.getScaledHeight() * 0.8))) {
                it.remove();
                if ("heart".equals(p.getKind())) {
                    logic.collectHeart();
                } else {
                    // Compass power-up: reveal the treasure bearing 3-5 seconds
                    logic.collectCompass();
                }
            }
        }

        // Hazards -> lose a life unless still blinking
        for (Iterator<FloatingSprite> it = hazards.iterator(); it.hasNext(); ) {
            FloatingSprite hz = it.next();
            if (shipBox.intersects(rectAround(hz.getX(), hz.getY(),
                    hz.getScaledWidth() * 0.6, hz.getScaledHeight() * 0.6))) {
                it.remove();
                logic.takeHit();
                return; // one hit per tick is plenty
            }
        }

        // Enemy cannonballs -> the same life cost as a rock, then splash
        for (Iterator<EnemyBallSprite> it = enemyBalls.iterator(); it.hasNext(); ) {
            EnemyBallSprite b = it.next();
            if (shipBox.intersects(rectAround(b.getX(), b.getY(),
                    b.getRadius() * 2.4, b.getRadius() * 2.4))) {
                it.remove();
                if (logic.getInvulnTicks() == 0) {
                    logic.takeHit();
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
     * back to its starting position with added difficulty. The rules live
     * in GameLogic.collectChest().
     */
    private void collectChest(ChestSprite c) {
        c.startOpening();
        logic.collectChest();
    }

    /*
     * advanceLevel()
     * Runs after the lid animation: GameLogic bumps the level, cleans the
     * counters and centers the ship (level 2 speeds the raiders up, level 3
     * limits the hold); the panel clears the sea, re-seeds a fresh map and
     * raises the banner.
     */
    private void advanceLevel() {
        hazards.clear();
        seaweeds.clear();
        powerups.clear();
        chests.clear();
        cannonballs.clear();
        enemies.clear();
        enemyBalls.clear();
        scenery.clear();
        logic.advanceLevel(worldW(), worldH());
        syncShipSprites();
        seedWorld();
        updateCamera();
    }

    /*
     * skipLevel()
     * DEMO SKIP button: jumps straight to the next seeded map (or to the
     * victory card on the final level) without hunting for the chest. A
     * skip during the lid cheer resolves instantly; the voyage timer keeps
     * running, and end cards ignore the button. GameLogic decides when the
     * panel must re-seed.
     */
    private void skipLevel() {
        boolean reseed = logic.skipLevel(worldW(), worldH());
        if (reseed) {
            hazards.clear();
            seaweeds.clear();
            powerups.clear();
            chests.clear();
            cannonballs.clear();
            enemies.clear();
            enemyBalls.clear();
            scenery.clear();
            syncShipSprites();
            seedWorld();
            updateCamera();
        }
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

        if (logic.getBannerTicks() > 0 && logic.getState() == GameLogic.PLAYING) {
            drawLevelBanner(g2, w, h);
        }

        if (logic.getState() == GameLogic.GAME_OVER || logic.getState() == GameLogic.VICTORY) {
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
        PixelSprite active = logic.getShootTicks() > 0 ? shootShip : ship;

        // Blink: hide the ship every other 4-tick window while invulnerable
        int invuln = logic.getInvulnTicks();
        if (invuln > 0 && (invuln / 4) % 2 == 0) {
            return;
        }

        double sx = toScreenX(active.getX());
        double sy = toScreenY(active.getY());

        active.draw(g2, sx, sy, getWidth(), getHeight());

        // Tangled in seaweed: a few green wisps cling to the hull
        if (logic.getSlowTicks() > 0) {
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
        int compassTicks = logic.getCompassTicks();
        int slowTicks = logic.getSlowTicks();
        int shotsLeft = logic.getShotsLeft();

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 20));
        g2.drawString("Score: " + logic.getScore(), 14, 28);
        g2.drawString("Level " + logic.getLevel(), 14, 54);

        // Running voyage timer: freezes on the end card
        g2.drawString("Time: " + GameLogic.formatTime(logic.getElapsedTicks()), 14, 80);

        // Ammo: only shown once the levels start rationing the powder
        if (shotsLeft != GameLogic.UNLIMITED_SHOTS) {
            g2.setColor(shotsLeft <= 3 ? new Color(255, 120, 100) : Color.WHITE);
            g2.drawString("Shots: " + shotsLeft, 14, 106);
            g2.setColor(Color.WHITE);
        }

        // Hearts: one icon per remaining life, right-aligned under the
        // DEMO SKIP button
        int lives = logic.getLives();
        for (int i = 0; i < lives; i++) {
            double hx = w - 44 - i * 70;
            heartIcon.draw(g2, hx, 76, w, getHeight());
        }

        int noteY = (shotsLeft == GameLogic.UNLIMITED_SHOTS) ? 104 : 130;
        if (compassTicks > 0) {
            g2.setColor(new Color(242, 224, 170));
            g2.setFont(new Font("SansSerif", Font.BOLD, 16));
            noteY += 24;
            g2.drawString("COMPASS " + GameLogic.hudSeconds(compassTicks) + "s", 14, noteY);
        }
        if (slowTicks > 0) {
            g2.setColor(new Color(120, 220, 130));
            g2.setFont(new Font("SansSerif", Font.BOLD, 16));
            noteY += 24;
            g2.drawString("SEAWEED SLOWED " + GameLogic.hudSeconds(slowTicks) + "s", 14, noteY);
        }
        if (logic.getState() == GameLogic.VICTORY) {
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
        if (logic.getCompassTicks() <= 0) {
            return;
        }
        double cx = COMPASS_PAD;
        double cy = h - COMPASS_PAD - 10;
        double dx = 0;
        double dy = 0;

        // The reveal aims at the hidden treasure the whole time it is shown
        if (!chests.isEmpty()) {
            ChestSprite c = chests.get(0);
            dx = c.getX() - logic.getShipX();
            dy = c.getY() - logic.getShipY();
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
        double cw = (double) mapW / Math.max(1, reef.getCols());
        double chh = (double) mapH / Math.max(1, reef.getRows());
        for (int r = 0; r < reef.getRows(); r++) {
            for (int c = 0; c < reef.getCols(); c++) {
                if (reef.solidCell(r, c)) {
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
        g2.fillOval(mx + (int) (logic.getShipX() * kx) - 2,
                my + (int) (logic.getShipY() * ky) - 2, 5, 5);
    }

    // Dim overlay + final score card: victory when the last treasure is
    // claimed, defeat when the last heart is spent. Both show the total
    // time the voyage took.
    private void drawEndCard(Graphics2D g2, int w, int h) {
        g2.setColor(new Color(0, 0, 0, 160));
        g2.fillRect(0, 0, w, h);

        g2.setColor(logic.getState() == GameLogic.VICTORY
                ? new Color(242, 193, 78) : Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 42));
        String msg = logic.getState() == GameLogic.VICTORY ? "Treasure Claimed!" : "Game Over!";
        g2.drawString(msg, (w - g2.getFontMetrics().stringWidth(msg)) / 2, h / 2 - 60);

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 24));
        String scoreMsg = "Final score: " + logic.getScore() + "  (Level " + logic.getLevel() + ")";
        g2.drawString(scoreMsg, (w - g2.getFontMetrics().stringWidth(scoreMsg)) / 2, h / 2 - 10);

        String timeMsg = "Voyage time: " + GameLogic.formatTime(logic.getFinalTicks());
        g2.drawString(timeMsg, (w - g2.getFontMetrics().stringWidth(timeMsg)) / 2, h / 2 + 24);

        String againMsg = "Press ENTER to sail again, or click HOME for the title screen";
        g2.setFont(new Font("SansSerif", Font.PLAIN, 18));
        g2.drawString(againMsg, (w - g2.getFontMetrics().stringWidth(againMsg)) / 2, h / 2 + 64);
    }

    // Brief gold banner shown when a new level begins
    private void drawLevelBanner(Graphics2D g2, int w, int h) {
        String msg = logic.getLevel() >= 3
                ? "LEVEL " + logic.getLevel() + " - ONLY " + GameLogic.L3_SHOTS + " CANNON SHOTS!"
                : "LEVEL " + logic.getLevel() + " - ENEMIES SAIL AND SHOOT FASTER!";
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

    // ---- Geometry helpers -------------------------------------------------

    // The ship's vulnerable box: narrower than the art so near-misses feel fair
    private Rectangle shipHitbox() {
        int w = (int) (ship.getScaledWidth() * GameLogic.HULL_W_RATIO);
        int h = (int) (ship.getScaledHeight() * GameLogic.HULL_H_RATIO);
        return rectAround(logic.getShipX(), logic.getShipY(), w, h);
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

    private double rnd(double lo, double hi) {
        return lo + rng.nextDouble() * (hi - lo);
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
        logic.resetGame(worldW(), worldH());
        syncShipSprites();
        seedWorld();
        worldSeeded = true;
        updateCamera();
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
            if (logic.getState() != GameLogic.PLAYING && e.getKeyCode() == KeyEvent.VK_ENTER) {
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
