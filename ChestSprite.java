import java.awt.*;

/**
 * ChestSprite class
 * A procedurally drawn treasure chest (no PNG art exists for chests yet).
 * In the top-down ocean it floats in place with a gentle bob, and is drawn
 * in chunky pixel-art style: brown body, darker lid, gold band and lock.
 * Positions are world coordinates; the game panel translates them to the
 * screen through the camera, so draw() never writes back to x/y.
 *
 * @author Purdue CS
 * @version December 11, 2026
 */

class ChestSprite implements Sprite {

    // Center position of the chest in world coordinates
    private final double x;
    private final double y;
    // Full width of the chest in pixels
    private final int size;
    // Bobbing phase tracker
    private double bobStep;

    /*
     * ChestSprite constructor
     */
    public ChestSprite(double x, double y, int size) {
        this.x = x;
        this.y = y;
        this.size = size;
        this.bobStep = Math.random() * Math.PI * 2; // random phase so chests differ
    }

    // Size of the chest's square bounding box
    public int getSize() {
        return this.size;
    }

    /*
     * Overrides interface draw method
     * Paints the chest centered on the given screen position (xx, yy). Units
     * of the 16x16 "design grid" are scaled up by size/16 so proportions
     * stay correct at any size.
     */
    @Override
    public void draw(Graphics2D g, double xx, double yy, int frameW, int frameH) {
        // Gentle bob while floating
        int bob = (int) (Math.sin(this.bobStep += 0.09) * 2);
        int u = Math.max(1, this.size / 16);            // design-grid unit
        int w = u * 16;
        int h = u * 12;
        int left = (int) (xx - w / 2.0);
        int top = (int) (yy - h / 2.0) + bob;

        // Chest body (lower two thirds)
        g.setColor(new Color(138, 90, 43));
        g.fillRect(left, top + u * 4, w, h - u * 4);

        // Lid (rounded top third)
        g.setColor(new Color(95, 61, 28));
        g.fillRoundRect(left, top, w, u * 6, u * 4, u * 4);

        // Gold trim line between lid and body
        g.setColor(new Color(242, 193, 78));
        g.fillRect(left, top + u * 4, w, u);

        // Vertical gold band down the middle
        g.fillRect(left + w / 2 - u, top, u * 2, h);

        // Lock plate on the band
        g.setColor(new Color(255, 216, 120));
        g.fillRect(left + w / 2 - u * 2, top + u * 4, u * 4, u * 3);
        g.setColor(new Color(95, 61, 28));
        g.fillRect(left + w / 2 - u / 2 - u, top + u * 5, u + u, u);

        // Dark outline pass to keep it readable against the water
        g.setColor(new Color(60, 38, 16));
        g.drawRect(left, top, w - 1, h - 1);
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
