import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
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
 * hazards and can blast the treasure loose. Exactly ONE treasure chest
 * hides somewhere on the map, far from the starting point: sailing over it
 * (or shooting it) plays its lid-opening animation for +100. Seaweed
 * sprouts at random intervals across the sea; grazing it tangles the
 * rigging and slows the ship for 4 seconds. Hearts grant an extra life,
 * compasses grant a temporary shield, and the screen ends on a game-over
 * card you can restart from with ENTER.
 *
 * @author Purdue CS
 * @version December 11, 2026
 */

class GamePanel extends JPanel {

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
    private static final int SHIELD_TICKS = 240;  // ~15s compass shield

    // Entity population caps so the big world stays lively but cheap
    private static final int MAX_HAZARDS = 40;
    private static final int MAX_POWERUPS = 8;
    private static final int MAX_SEAWEED = 12;
    private static final int SEAWEED_SPAWN_TICKS = 60;  // a new weed every ~4s

    // Game flow states
    private static final int PLAYING = 0;
    private static final int GAME_OVER = 1;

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

    // HUD heart icon (drawn repeatedly for each remaining life)
    private final PixelSprite heartIcon;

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
    private int shieldTicks = 0;    // countdown for compass shield
    private int slowTicks = 0;      // countdown for the seaweed slowdown
    private int spawnTimer = SEAWEED_SPAWN_TICKS;  // interval tracker for new weeds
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

        heartIcon = new PixelSprite("heartSprite", 0, 0, 2);

        addKeyListener(new KeyHandler());

        // The heartbeat of the game: one tick = update + repaint
        timer = new Timer(TICK_MS, e -> {
            update();
            repaint();
        });
        timer.start();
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

        // Static scenery: rocks and seaweed patches on the seabed (frame frozen)
        for (int i = 0; i < 40; i++) {
            String folder = (i % 2 == 0) ? "RocksObjectSprite" : "seaweedSprite";
            PixelSprite patch = new PixelSprite(folder, rnd(60, ww - 60), rnd(60, wh - 60),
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
        // far from the ship's world-center start and off the minimap
        double chestX = (rng.nextBoolean() ? rnd(0.06, 0.18) : rnd(0.82, 0.94)) * ww;
        double chestY = (rng.nextBoolean() ? rnd(0.06, 0.18) : rnd(0.82, 0.94)) * wh;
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
        if (!isShowing() || state == GAME_OVER) {
            return;
        }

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
        if (shieldTicks > 0) {
            shieldTicks--;
        }
        if (slowTicks > 0) {
            slowTicks--;
        }
        wavePhase = (wavePhase + 1) % 100000;

        // Difficulty ramps every 100 points
        level = 1 + score / 100;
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

        cannonballs.add(new CannonballSprite(muzzleX, muzzleY, dir * CANNONBALL_SPEED));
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

        // Power-ups: heart (extra life) or compass (shield), rare
        if (powerups.size() < MAX_POWERUPS && Math.random() < 0.004) {
            addRandomPowerup(ww, wh);
        }
    }

    // Place a rock hazard at a random world spot
    private void addRandomHazard(int ww, int wh) {
        double x = rnd(60, ww - 60);
        double y = rnd(60, wh - 60);
        hazards.add(new FloatingSprite("RocksObjectSprite", x, y, 3, false, 0, 0));
    }

    // Sprout a drifting seaweed frond at a random world spot
    private void addRandomSeaweed(int ww, int wh) {
        double x = rnd(60, ww - 60);
        double y = rnd(60, wh - 60);
        double vx = rnd(-0.35, 0.35);
        double vy = rnd(-0.25, 0.25);
        seaweeds.add(new FloatingSprite("seaweedSprite", x, y, 3, true, vx, vy));
    }

    // Place a heart or compass power-up at a random world spot
    private void addRandomPowerup(int ww, int wh) {
        double x = rnd(60, ww - 60);
        double y = rnd(60, wh - 60);
        boolean isHeart = Math.random() < 0.4;
        String folder = isHeart ? "heartSprite" : "compassSprites/compassPowerUp";
        int scale = isHeart ? 2 : 3;
        powerups.add(new FloatingSprite(folder, x, y, scale, true, 0, 0,
                isHeart ? "heart" : "shield"));
    }

    // Advance drifting seaweed, flying cannonballs, and the chest animation
    private void moveEntities() {
        int ww = worldW();
        int wh = worldH();
        // Drifting seaweed bounces off the outer edge of the map
        for (FloatingSprite f : seaweeds) {
            f.update();
            f.bounce(ww, wh, 40);
        }
        for (Iterator<CannonballSprite> it = cannonballs.iterator(); it.hasNext(); ) {
            CannonballSprite b = it.next();
            b.update();
            // The ball stays visible until it sails past the edge of the
            // screen (or the world boundary if it gets there first)
            double sx = toScreenX(b.getX());
            if (b.isOutOfWorld(ww) || sx < -40 || sx > getWidth() + 40) {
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
                    c.startOpening();
                    score += 100;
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
            if (hit) {
                bi.remove();
            }
        }

        Rectangle shipBox = shipHitbox();

        // Sailing over the hidden chest: opens the lid, then it leaves
        for (ChestSprite c : chests) {
            if (!c.isOpening()
                    && shipBox.intersects(rectAround(c.getX(), c.getY(),
                    c.getScaledWidth() * 0.8, c.getScaledHeight() * 0.8))) {
                c.startOpening();
                score += 100;
            }
        }

        // Seaweed: grazing a frond tangles the rigging and slows the ship 4s
        for (FloatingSprite sw : seaweeds) {
            if (shipBox.intersects(rectAround(sw.getX(), sw.getY(),
                    sw.getScaledWidth() * 0.7, sw.getScaledHeight() * 0.7))) {
                slowTicks = SLOW_TICKS;
            }
        }

        // Power-ups -> heart life or compass shield
        for (Iterator<FloatingSprite> it = powerups.iterator(); it.hasNext(); ) {
            FloatingSprite p = it.next();
            if (shipBox.intersects(rectAround(p.getX(), p.getY(),
                    p.getScaledWidth() * 0.8, p.getScaledHeight() * 0.8))) {
                it.remove();
                if ("heart".equals(p.getKind())) {
                    lives = Math.min(MAX_LIVES, lives + 1);
                } else {
                    shieldTicks = SHIELD_TICKS;
                }
            }
        }

        // Hazards -> lose a life unless shielded or still blinking
        if (shieldTicks > 0) {
            return;
        }
        for (Iterator<FloatingSprite> it = hazards.iterator(); it.hasNext(); ) {
            FloatingSprite hz = it.next();
            if (shipBox.intersects(rectAround(hz.getX(), hz.getY(),
                    hz.getScaledWidth() * 0.6, hz.getScaledHeight() * 0.6))) {
                it.remove();
                if (invulnTicks == 0) {
                    lives--;
                    invulnTicks = INVULN_TICKS;
                    if (lives <= 0) {
                        state = GAME_OVER;
                    }
                }
                return; // one hit per tick is plenty
            }
        }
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
     * Draw order: ocean -> scenery -> chests -> hazards -> power-ups ->
     * cannonballs -> ship -> HUD -> minimap -> game-over overlay.
     * Everything world-bound is shifted by the camera before drawing.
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
        for (CannonballSprite b : cannonballs) {
            b.draw(g2, toScreenX(b.getX()), toScreenY(b.getY()), w, h);
        }

        drawShip(g2);
        drawHud(g2, w);
        drawMinimap(g2, w, h);

        if (state == GAME_OVER) {
            drawGameOver(g2, w, h);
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
     * Picks firing vs normal frames, blinks during invulnerability, and
     * paints a gold aura while the compass shield is active.
     */
    private void drawShip(Graphics2D g2) {
        PixelSprite active = shootTicks > 0 ? shootShip : ship;

        // Blink: hide the ship every other 4-tick window while invulnerable
        if (invulnTicks > 0 && (invulnTicks / 4) % 2 == 0) {
            return;
        }

        double sx = toScreenX(active.getX());
        double sy = toScreenY(active.getY());

        if (shieldTicks > 0) {
            g2.setColor(new Color(255, 216, 120, 90));
            int sw = active.getScaledWidth();
            int sh = active.getScaledHeight();
            g2.fillOval((int) (sx - sw * 0.6), (int) (sy - sh * 0.6),
                    (int) (sw * 1.2), (int) (sh * 1.2));
        }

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
     * Score and level at the top-left, hearts at the top-right, plus a
     * shield countdown marker when active.
     */
    private void drawHud(Graphics2D g2, int w) {
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 20));
        g2.drawString("Score: " + score, 14, 28);
        g2.drawString("Level " + level, 14, 54);

        // Hearts: one icon per remaining life, right-aligned
        for (int i = 0; i < lives; i++) {
            double hx = w - 44 - i * 70;
            heartIcon.draw(g2, hx, 30, w, getHeight());
        }

        if (shieldTicks > 0) {
            g2.setColor(new Color(255, 216, 120));
            g2.setFont(new Font("SansSerif", Font.BOLD, 16));
            g2.drawString("SHIELD " + ((shieldTicks * TICK_MS) / 1000 + 1) + "s", 14, 78);
        }
        if (slowTicks > 0) {
            g2.setColor(new Color(120, 220, 130));
            g2.setFont(new Font("SansSerif", Font.BOLD, 16));
            g2.drawString("SEAWEED SLOWED " + ((slowTicks * TICK_MS) / 1000 + 1) + "s", 14, 102);
        }
        if (chests.isEmpty() && score > 0) {
            g2.setColor(new Color(242, 193, 78));
            g2.setFont(new Font("SansSerif", Font.BOLD, 16));
            g2.drawString("TREASURE CLAIMED!", 14, 126);
        }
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

        // Rocks as red dots, seaweed as green dots (the chest stays hidden)
        g2.setColor(new Color(220, 90, 80));
        for (FloatingSprite f : hazards) {
            g2.fillRect(mx + (int) (f.getX() * kx), my + (int) (f.getY() * ky), 2, 2);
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

    // Dim overlay + final score card once the kraken wins
    private void drawGameOver(Graphics2D g2, int w, int h) {
        g2.setColor(new Color(0, 0, 0, 160));
        g2.fillRect(0, 0, w, h);

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 42));
        String msg = "Game Over!";
        g2.drawString(msg, (w - g2.getFontMetrics().stringWidth(msg)) / 2, h / 2 - 30);

        g2.setFont(new Font("SansSerif", Font.BOLD, 24));
        String scoreMsg = "Final score: " + score + "  (Level " + level + ")";
        g2.drawString(scoreMsg, (w - g2.getFontMetrics().stringWidth(scoreMsg)) / 2, h / 2 + 14);

        String againMsg = "Press ENTER to sail again";
        g2.setFont(new Font("SansSerif", Font.PLAIN, 18));
        g2.drawString(againMsg, (w - g2.getFontMetrics().stringWidth(againMsg)) / 2, h / 2 + 54);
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
        scenery.clear();
        score = 0;
        lives = 3;
        level = 1;
        shootTicks = 0;
        fireCooldown = 0;
        invulnTicks = 0;
        shieldTicks = 0;
        slowTicks = 0;
        spawnTimer = SEAWEED_SPAWN_TICKS;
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
            if (state == GAME_OVER && e.getKeyCode() == KeyEvent.VK_ENTER) {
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
}
