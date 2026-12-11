import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * PixelSprite class
 * A sprite backed by an ordered sequence of PNG frames loaded from a folder.
 * Cycles through the frames to animate, applies a pixel-art scale factor,
 * and adds a gentle bobbing motion.
 *
 * @author Purdue CS
 * @version December 10, 2026
 */

class PixelSprite implements Sprite {

    // All animation frames for this sprite, drawn in order and looped
    private final List<BufferedImage> frames = new ArrayList<>();
    // Index of the frame currently being drawn
    private int frameIndex = 0;
    // Counter used to slow down the frame cycling
    private int tick = 0;
    // Number of repaints each frame stays on screen
    private int ticksPerFrame = 4;

    // x y coordinate
    private double x;
    private double y;
    // Integer pixel-art scale factor (32px source * scale)
    private final int scale;
    // Bobbing animation tracker
    private double bobStep = 0;
    // Whether this sprite sways up and down while drawing
    private final boolean bobbing;
    // When true the frame is mirrored along the vertical axis (faces left)
    private boolean flipped = false;
    // When false the first frame is held static (no animation cycling)
    private boolean animate = true;

    /*
     * PixelSprite constructor
     * Loads every PNG in the given directory, sorted numerically by the
     * trailing digits of its name, and stores them as animation frames.
     */
    public PixelSprite(String directory, double x, double y, int scale) {
        this(directory, x, y, scale, true);
    }

    /*
     * PixelSprite constructor with explicit bob control
     */
    public PixelSprite(String directory, double x, double y, int scale, boolean bobbing) {
        this.x = x;
        this.y = y;
        this.scale = Math.max(1, scale);
        this.bobbing = bobbing;
        loadFrames(new File(directory));
    }

    /*
     * Reads all .png files from a folder and sorts them by the number
     * embedded in their name (sprite_seaweed0.png, sprite_seaweed1.png, ...)
     */
    private void loadFrames(File dir) {
        File[] files = dir.listFiles((d, name) -> name.toLowerCase().endsWith(".png"));
        if (files == null) {
            System.err.println("Could not read sprite folder: " + dir.getPath());
            return;
        }
        List<File> sorted = new ArrayList<>(List.of(files));
        sorted.sort(Comparator.comparingInt(f -> trailingNumber(f.getName())));
        for (File f : sorted) {
            try {
                frames.add(ImageIO.read(f));
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    // Pulls the integer out of a file name like sprite_MahimaPirateShip3.png
    private static int trailingNumber(String name) {
        StringBuilder digits = new StringBuilder();
        for (char c : name.toCharArray()) {
            if (Character.isDigit(c)) {
                digits.append(c);
            } else {
                digits.setLength(0);
            }
        }
        return digits.length() == 0 ? 0 : Integer.parseInt(digits.toString());
    }

    /*
     * Overrides interface draw method
     * Advances the animation frame every few ticks and draws the current
     * frame centered on the supplied (xx, yy) screen position, scaled for
     * pixel-art sharpness. The sprite's internal x/y stay untouched so they
     * can keep tracking world coordinates while the camera scrolls.
     */
    @Override
    public void draw(Graphics2D g, double xx, double yy, int frameW, int frameH) {
        if (frames.isEmpty()) {
            return;
        }

        // Advance animation loop
        if (this.animate) {
            this.tick++;
            if (this.tick >= this.ticksPerFrame) {
                this.tick = 0;
                this.frameIndex = (this.frameIndex + 1) % frames.size();
            }
        }

        // Optional gentle bobbing on the y axis, scaled to the sprite size
        // so big sprites (the ship) rock noticeably while small ones only sway
        int bobOffset = 0;
        if (this.bobbing) {
            this.bobStep += 0.11;
            double amp = Math.max(3.0, getScaledHeight() * 0.06);
            bobOffset = (int) (Math.sin(this.bobStep) * amp);
        }

        BufferedImage img = frames.get(this.frameIndex);
        int w = img.getWidth() * this.scale;
        int h = img.getHeight() * this.scale;
        double centerX = xx;
        double centerY = yy + bobOffset;

        // Draw centered on (xx, yy); mirror horizontally when flipped so the
        // pixel art keeps its crisp nearest-neighbor scaling
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        AffineTransform base = null;
        if (this.flipped) {
            base = g.getTransform();
            g.translate(centerX, centerY);
            g.scale(-1, 1);
            g.translate(-centerX, -centerY);
        }
        g.drawImage(img, (int) (centerX - w / 2.0), (int) (centerY - h / 2.0), w, h, null);
        if (base != null) {
            g.setTransform(base);
        }
    }

    // Method to get x value for draw
    @Override
    public double getX() {
        return this.x;
    }

    // Method to get y value for draw
    @Override
    public double getY() {
        return this.y;
    }

    // Allow the game panel to move the sprite around
    public void setX(double x) {
        this.x = x;
    }

    public void setY(double y) {
        this.y = y;
    }

    // Mirror the sprite along its vertical axis (used for ship facing)
    public void setFlipped(boolean flipped) {
        this.flipped = flipped;
    }

    public boolean isFlipped() {
        return this.flipped;
    }

    // Rewind the animation to the first frame (used for one-shot firing anim)
    public void resetFrame() {
        this.frameIndex = 0;
        this.tick = 0;
    }

    // Jump to a specific frame (used for the one-shot chest opening anim)
    public void setFrameIndex(int index) {
        if (frames.isEmpty()) {
            return;
        }
        this.frameIndex = Math.max(0, Math.min(frames.size() - 1, index));
        this.tick = 0;
    }

    // Turn frame cycling on/off (off = sprite holds its first frame still)
    public void setAnimate(boolean animate) {
        this.animate = animate;
    }

    // Number of frames currently loaded for this sprite
    public int getFrameCount() {
        return frames.size();
    }

    /*
     * Appends every PNG from another folder to the end of this sprite's
     * frame list, so one sprite can hold several animation sets: the closed
     * chest plus its lid-opening frames, or an enemy ship's cruise frame
     * plus its muzzle-flash firing sequence.
     */
    public void loadExtraFrames(String directory) {
        loadFrames(new File(directory));
    }

    // Number of visible pixels across at the current scale
    public int getScaledWidth() {
        return frames.isEmpty() ? 0 : frames.get(0).getWidth() * this.scale;
    }

    public int getScaledHeight() {
        return frames.isEmpty() ? 0 : frames.get(0).getHeight() * this.scale;
    }
}
