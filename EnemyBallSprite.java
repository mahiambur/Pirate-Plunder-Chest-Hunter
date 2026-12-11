import java.awt.*;

/**
 * EnemyBallSprite class
 * A smoldering red cannonball fired by an enemy ship. Unlike the player's
 * horizontally-aimed CannonballSprite, this projectile travels in a straight
 * line along a velocity vector that pointed at the player when it was
 * launched, so enemy fire can hit from any bearing. It is drawn as a hot
 * dark-red sphere with an ember core and a faint smoke streak, and is
 * retired by the game panel once it leaves the visible screen.
 *
 * @author Purdue CS
 * @version December 11, 2026
 */

class EnemyBallSprite implements Sprite {

    // Center position of the ball in world coordinates
    private double x;
    private double y;
    // Velocity in pixels per game tick (any direction, aimed at the player)
    private final double vx;
    private final double vy;
    // Radius of the ball in pixels
    private static final int RADIUS = 6;
    // Tick counter driving the ember pulse
    private int tick = 0;

    /*
     * EnemyBallSprite constructor
     * Starts at (x, y) and flies along the normalized direction toward
     * (targetX, targetY) at the given speed.
     */
    public EnemyBallSprite(double x, double y, double targetX, double targetY,
                           double speed) {
        this.x = x;
        this.y = y;
        double dx = targetX - x;
        double dy = targetY - y;
        double dist = Math.hypot(dx, dy);
        if (dist < 1) {
            dist = 1;
        }
        this.vx = dx / dist * speed;
        this.vy = dy / dist * speed;
    }

    // Advance the ball one game tick
    public void update() {
        this.x += this.vx;
        this.y += this.vy;
        this.tick++;
    }

    // Radius accessor (used for collision boxes)
    public int getRadius() {
        return RADIUS;
    }

    /*
     * Overrides interface draw method
     * Paints the ball centered on the supplied SCREEN position: trailing
     * smoke, dark red shell, pulsing ember core.
     */
    @Override
    public void draw(Graphics2D g, double xx, double yy, int frameW, int frameH) {
        // Smoke streak behind the ball, opposite its travel direction
        g.setColor(new Color(235, 120, 90, 55));
        g.fillRect((int) (xx - vx * 1.6) - 2, (int) (yy - vy * 1.6) - 2, 5, 5);

        // Hot red shell
        g.setColor(new Color(120, 24, 22));
        g.fillOval((int) (xx - RADIUS), (int) (yy - RADIUS), RADIUS * 2, RADIUS * 2);

        // Pulsing ember core
        int pulse = (tick / 3) % 2;
        g.setColor(new Color(255, 120 + pulse * 60, 40));
        g.fillOval((int) (xx - RADIUS / 2.0), (int) (yy - RADIUS / 2.0),
                RADIUS - 1 + pulse, RADIUS - 1 + pulse);
    }

    // Methods required by the Sprite interface
    @Override
    public double getX() {
        return this.x;
    }

    @Override
    public double getY() {
        return this.y;
    }
}
