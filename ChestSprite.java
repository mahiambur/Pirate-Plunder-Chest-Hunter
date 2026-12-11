import java.awt.*;

/**
 * ChestSprite class
 * The single hidden treasure chest, built from the treasureChestSprite/
 * assets: the closed gilded chest (treasureChestSprite/sprite_chest0.png)
 * followed by the five lid-raising frames in treasureChestSprite/openChest/
 * that reveal the gold inside. It bobs gently on the surface until the ship
 * sails over it or a cannonball strikes it; then the lid plays its one-shot
 * opening animation, holds open for a beat, and the chest vanishes.
 * Positions are world coordinates; the game panel translates them through
 * the camera before drawing.
 *
 * @author Purdue CS
 * @version December 11, 2026
 */

class ChestSprite extends PixelSprite {

    // treasureChestSprite/ holds 6 frames: closed -> 5 lid-lift steps to open
    private static final int OPEN_FRAME_COUNT = 6;
    private static final int OPEN_TICKS_PER_FRAME = 4;  // ~0.25s per lid step
    private static final int OPEN_HOLD_TICKS = 40;      // linger open ~2.5s

    // One-shot opening animation trackers
    private boolean opening = false;
    private boolean animDone = false;
    private int animTick = 0;
    private int holdTick = 0;

    /*
     * ChestSprite constructor
     * Loads the closed chest frame plus the openChest lid frames, holds the
     * closed first frame, and bobs in place.
     */
    public ChestSprite(double x, double y, int scale) {
        super("treasureChestSprite", x, y, scale, true);
        loadExtraFrames("treasureChestSprite/openChest");
        setAnimate(false);   // frozen on the closed frame until claimed
        setFrameIndex(0);
    }

    // Kick off the one-shot lid-opening animation (idempotent)
    public void startOpening() {
        if (!opening) {
            opening = true;
            animTick = 0;
            setFrameIndex(0);
        }
    }

    // True once the chest has been claimed and its lid is moving
    public boolean isOpening() {
        return opening;
    }

    // True once the lid is fully open and has finished its hold, so the
    // game panel can remove the chest from the world
    public boolean isOpenedAndDone() {
        return animDone && holdTick >= OPEN_HOLD_TICKS;
    }

    /*
     * Overrides PixelSprite draw method
     * Steps through the opening frames manually (animation is otherwise
     * switched off), then keeps holding the final open frame.
     */
    @Override
    public void draw(Graphics2D g, double xx, double yy, int frameW, int frameH) {
        if (opening && !animDone) {
            animTick++;
            int idx = animTick / OPEN_TICKS_PER_FRAME;
            if (idx >= OPEN_FRAME_COUNT - 1) {
                idx = OPEN_FRAME_COUNT - 1;
                animDone = true;
            }
            setFrameIndex(idx);
        } else if (animDone) {
            holdTick++;
        }
        super.draw(g, xx, yy, frameW, frameH);
    }
}
