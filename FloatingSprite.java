/**
 * FloatingSprite class
 * A PixelSprite anchored in world coordinates that bobs in place on the
 * surface of the ocean and can optionally drift with a slow velocity.
 * Used for hazards (rocks, drifting seaweed) and power-ups (hearts,
 * compasses) so they reuse the animated PNG loading in PixelSprite.
 *
 * @author Purdue CS
 * @version December 11, 2026
 */

class FloatingSprite extends PixelSprite {

    // Drift velocity in pixels per game tick (0 = parked in place)
    private double vx;
    private double vy;
    // What this floating thing does when collected (used by the power-up logic)
    private final String kind;

    /*
     * FloatingSprite constructor
     * Same parameters as PixelSprite plus the drift velocity.
     */
    public FloatingSprite(String directory, double x, double y, int scale, boolean bobbing,
                          double vx, double vy) {
        this(directory, x, y, scale, bobbing, vx, vy, "");
    }

    /*
     * FloatingSprite constructor with a kind tag
     * "heart" / "compass" let GamePanel tell power-ups apart on collision.
     */
    public FloatingSprite(String directory, double x, double y, int scale, boolean bobbing,
                          double vx, double vy, String kind) {
        super(directory, x, y, scale, bobbing);
        this.vx = vx;
        this.vy = vy;
        this.kind = kind;
    }

    // Kind tag accessor
    public String getKind() {
        return this.kind;
    }

    // Advance the sprite one game tick
    public void update() {
        setX(getX() + vx);
        setY(getY() + vy);
    }

    /*
     * Keeps a drifting sprite inside the world: clamp to the edge and
     * reverse the offending velocity component so it bounces back.
     */
    public void bounce(int worldW, int worldH, int margin) {
        if (getX() < margin) {
            setX(margin);
            vx = Math.abs(vx);
        } else if (getX() > worldW - margin) {
            setX(worldW - margin);
            vx = -Math.abs(vx);
        }
        if (getY() < margin) {
            setY(margin);
            vy = Math.abs(vy);
        } else if (getY() > worldH - margin) {
            setY(worldH - margin);
            vy = -Math.abs(vy);
        }
    }
}
