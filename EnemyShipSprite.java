
/**
 * EnemyShipSprite class
 * A hostile ship that continually chases the player across the world map.
 * Its frames come from two folders loaded into one sprite: the cruise frame
 * in enemyShipSprite/ (frame 0) followed by the muzzle-flash firing frames
 * in enemyShipSprite/enemyShipShooting/ (frames 1..5). While chasing it holds
 * the cruise frame; when it fires a cannon it plays the flash sequence once.
 * Positions are world coordinates, mirrored by the camera in GamePanel.
 *
 * @author Purdue CS
 * @version December 11, 2026
 */

class EnemyShipSprite extends PixelSprite {

    // How many ticks each muzzle-flash frame stays up during a volley
    private static final int FIRE_TICKS_PER_FRAME = 2;

    // Chase velocity in pixels per game tick (points at the player)
    private double vx;
    private double vy;
    // Countdown until this ship may fire again
    private int fireCooldown;
    // One-shot muzzle-flash animation trackers
    private boolean firing = false;
    private int fireTick = 0;
    // True once the player's cannonball has struck this hull
    private boolean dead = false;

    /*
     * EnemyShipSprite constructor
     * Loads the cruise frame plus the firing flash frames, holds frame 0,
     * and starts with a random delay so a pack does not volley in unison.
     */
    public EnemyShipSprite(double x, double y, int scale, int cooldown) {
        super("enemyShipSprite", x, y, scale, true);
        loadExtraFrames("enemyShipSprite/enemyShipShooting");
        setAnimate(false);
        setFrameIndex(0);
        this.fireCooldown = cooldown;
    }

    /*
     * update()
     * Steers the ship straight at the player every tick (heaving to once it
     * holds off at minDist so it cannot body-block or point-blank the hull)
     * and advances the one-shot firing animation when a volley is playing.
     */
    public void update(double shipX, double shipY, double speed, double minDist) {
        update(shipX, shipY, speed, minDist, shipX, shipY);
    }

    /*
     * update() with a steering waypoint
     * Chases the player's hull but sails toward (targetX, targetY) instead
     * of cutting straight across: the game panel passes a waypoint on the
     * shortest reef-free route whenever a wall breaks the line, so raiders
     * visibly sail around stone. It still heaves to once it holds off the
     * player at minDist.
     */
    public void update(double shipX, double shipY, double speed, double minDist,
                       double targetX, double targetY) {
        double dx = targetX - getX();
        double dy = targetY - getY();
        double dist = Math.hypot(dx, dy);
        double toPlayer = Math.hypot(shipX - getX(), shipY - getY());
        if (dist > 1 && toPlayer > minDist) {
            this.vx = dx / dist * speed;
            this.vy = dy / dist * speed;
        } else if (dist > 1 && toPlayer <= minDist && (targetX != shipX || targetY != shipY)) {
            // Close on the player but still one hop from the waypoint:
            // finish easing around the reef instead of parking
            this.vx = dx / dist * speed * 0.5;
            this.vy = dy / dist * speed * 0.5;
        } else {
            this.vx = 0;
            this.vy = 0;
        }
        setX(getX() + this.vx);
        setY(getY() + this.vy);

        if (this.fireCooldown > 0) {
            this.fireCooldown--;
        }

        // Step through the muzzle-flash frames once, then back to cruising
        if (this.firing) {
            this.fireTick++;
            int idx = 1 + this.fireTick / FIRE_TICKS_PER_FRAME;
            if (idx >= getFrameCount()) {
                this.firing = false;
                idx = 0;
            }
            setFrameIndex(idx);
        }
    }

    // Kick off the one-shot cannon flash (idempotent while already firing)
    public void startFiring() {
        if (!this.firing) {
            this.firing = true;
            this.fireTick = 0;
            setFrameIndex(1);
        }
    }

    // True while the muzzle flash is playing (used to pick the volley origin)
    public boolean isFiring() {
        return this.firing;
    }

    // True when the fire cooldown has elapsed and a shot is allowed
    public boolean canFire() {
        return this.fireCooldown <= 0;
    }

    // Reset the countdown after releasing a projectile
    public void setFireCooldown(int ticks) {
        this.fireCooldown = ticks;
    }

    // Chase velocity accessors (used to mirror the hull toward the player)
    public double getVx() {
        return this.vx;
    }

    public double getVy() {
        return this.vy;
    }

    // Marked dead by the panel when a player cannonball strikes it
    public void kill() {
        this.dead = true;
    }

    public boolean isDead() {
        return this.dead;
    }
}
