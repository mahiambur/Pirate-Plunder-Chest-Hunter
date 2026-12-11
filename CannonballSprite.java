import java.awt.*;

/**
 * CannonballSprite class
 * A small projectile fired from the ship's cannon when the player presses
 * SPACE. It flies in a straight line along the direction the ship is facing
 * (mirrored when the hull is flipped) and is drawn as a chunky pixel-art
 * iron ball with a highlight and a faint smoke streak behind it.
 *
 * @author Purdue CS
 * @version December 11, 2026
 */

class CannonballSprite implements Sprite {

    // Center position of the ball in world coordinates
    private double x;
    private double y;
    // Horizontal speed in pixels per game tick (negative = flying left)
    private final double vx;
    // Radius of the ball in pixels
    private static final int RADIUS = 7;

    /*
     * CannonballSprite constructor
     * Starts at (x, y) with the given signed horizontal velocity.
     */
    public CannonballSprite(double x, double y, double vx) {
        this.x = x;
        this.y = y;
        this.vx = vx;
    }

    // Advance the ball one game tick
    public void update() {
        this.x += this.vx;
    }

    // True once the ball has flown past the horizontal edges of the world
    public boolean isOutOfWorld(int worldW) {
        int m = RADIUS * 3;
        return this.x < -m || this.x > worldW + m;
    }

    // Radius accessor (used for collision boxes)
    public int getRadius() {
        return RADIUS;
    }

    /*
     * Overrides interface draw method
     * Paints the ball centered on (x, y): dark iron sphere, a small shine,
     * and a thin grey smoke streak trailing behind it.
     */
    @Override
    public void draw(Graphics2D g, double xx, double yy, int frameW, int frameH) {
        // xx/yy are the SCREEN position from the camera; the internal x/y
        // stay world coordinates so update() keeps the ball on its course
        double x = xx;
        double y = yy;

        // Smoke streak: fades backwards along the travel direction
        int dir = vx < 0 ? 1 : -1;
        g.setColor(new Color(220, 220, 220, 60));
        g.fillRect((int) (x + dir * RADIUS), (int) (y - 2), dir * 14, 4);

        // Iron ball
        g.setColor(new Color(28, 28, 34));
        g.fillOval((int) (x - RADIUS), (int) (y - RADIUS), RADIUS * 2, RADIUS * 2);

        // Highlight for a bit of roundness
        g.setColor(new Color(120, 120, 132));
        g.fillOval((int) (x - RADIUS / 2.0 - 1), (int) (y - RADIUS / 2.0 - 2),
                RADIUS - 2, RADIUS - 2);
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
