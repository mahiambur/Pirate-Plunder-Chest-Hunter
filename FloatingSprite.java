/**
 * FloatingSprite class
 * A PixelSprite anchored in world coordinates that bobs in place on the
 * surface of the ocean and can optionally drift with a slow velocity or
 * sway on a fixed little beat around the spot it was planted on. Used for
 * hazards (rocks, swaying seaweed) and power-ups (hearts, compasses) so
 * they reuse the animated PNG loading in PixelSprite.
 *
 * @author Purdue CS
 * @version December 12, 2026
 */

class FloatingSprite extends PixelSprite {

    // Drift velocity in pixels per game tick (0 = parked in place)
    private double vx;
    private double vy;
    // Optional sway: the sprite slides back and forth around its home spot
    // on a sine of its own (amplitude px, rate rad/tick); 0 = no sway
    private double homeX;
    private double homeY;
    private double swayAmp = 0;
    private double swayRate = 0;
    private double swayPhase = 0;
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

    // Plant the sprite on a sway: it glides back and forth (with a slight
    // vertical wander) around its current position, on an amplitude and
    // rate chosen once at spawn. The motion is entirely self-contained —
    // it never reacts to where the player is sailing.
    public void setSway(double amplitude, double rate) {
        this.homeX = getX();
        this.homeY = getY();
        this.swayAmp = amplitude;
        this.swayRate = rate;
        this.swayPhase = Math.random() * Math.PI * 2;
    }

    // Advance the sprite one game tick
    public void update() {
        if (swayAmp > 0) {
            this.swayPhase += swayRate;
            setX(homeX + Math.sin(swayPhase) * swayAmp);
            setY(homeY + Math.sin(swayPhase * 0.55 + 1.3) * swayAmp * 0.3);
            return;
        }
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
