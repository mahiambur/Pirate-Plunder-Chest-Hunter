import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.swing.JPanel;

/**
 * EntryPanel class
 * The first screen a user sees. Paints the "Pirate Plunder Chest Hunter"
 * entry background and defines two invisible click hot-spots lined up with
 * the START and INSTRUCTIONS buttons drawn in the artwork.
 *
 * Button rectangles are authored in the image's native 1920x1080 space and
 * are scaled proportionally to whatever size the panel is displayed at.
 *
 * @author Purdue CS
 * @version December 10, 2026
 */

class EntryPanel extends JPanel {

    // Native resolution of the entry background artwork
    private static final double DESIGN_W = 1920.0;
    private static final double DESIGN_H = 1080.0;

    // Hot-spot for the START button drawn in the image (top-left, width, height)
    private static final Rectangle2D START_SPOT =
            new Rectangle2D.Double(731.5, 714.4, 288.1, 137.2);
    // Hot-spot for the INSTRUCTIONS button drawn in the image
    private static final Rectangle2D INSTRUCTIONS_SPOT =
            new Rectangle2D.Double(25.6, 44.4, 267.0, 127.1);

    // The entry screen artwork
    private final BufferedImage background;
    // What to do when the user picks a button
    private final EntryActions actions;

    /*
     * Simple callback contract so Main can decide what happens on each click
     */
    public interface EntryActions {
        void onStart();

        void onInstructions();
    }

    /*
     * EntryPanel constructor
     * Loads the background image and installs the mouse handling for hot-spots
     */
    public EntryPanel(EntryActions actions) {
        this.actions = actions;
        setFocusable(true);
        setBackground(new Color(9, 42, 71)); // deep ocean fallback color

        BufferedImage img = null;
        try {
            img = ImageIO.read(new File("Entry Screen BG/Pirate Plunder Chest Hunter.png"));
        } catch (IOException e) {
            e.printStackTrace();
        }
        this.background = img;

        MouseHandler handler = new MouseHandler();
        addMouseListener(handler);
        addMouseMotionListener(handler);
    }

    /*
     * Draws the background scaled to fill the panel, keeping aspect ratio
     * and centering the image (any leftover edges show the ocean color).
     */
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (background == null) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        double scale = Math.min(getWidth() / (double) background.getWidth(),
                getHeight() / (double) background.getHeight());
        int w = (int) (background.getWidth() * scale);
        int h = (int) (background.getHeight() * scale);
        int x = (getWidth() - w) / 2;
        int y = (getHeight() - h) / 2;

        g2.drawImage(background, x, y, w, h, null);
    }

    /*
     * Converts one of the design-space hot-spots into actual panel pixels
     */
    private Rectangle2D scaled(Rectangle2D spot) {
        if (background == null) {
            return spot;
        }
        double scale = Math.min(getWidth() / (double) background.getWidth(),
                getHeight() / (double) background.getHeight());
        double imgX = (getWidth() - background.getWidth() * scale) / 2.0;
        double imgY = (getHeight() - background.getHeight() * scale) / 2.0;
        double fx = imgX + (spot.getX() / DESIGN_W) * (background.getWidth() * scale);
        double fy = imgY + (spot.getY() / DESIGN_H) * (background.getHeight() * scale);
        double fw = (spot.getWidth() / DESIGN_W) * (background.getWidth() * scale);
        double fh = (spot.getHeight() / DESIGN_H) * (background.getHeight() * scale);
        return new Rectangle2D.Double(fx, fy, fw, fh);
    }

    /*
     * Mouse handling: clicks on the START or INSTRUCTIONS artwork regions
     * trigger their callbacks; hovering shows a hand cursor.
     */
    private class MouseHandler extends MouseAdapter {
        @Override
        public void mouseClicked(MouseEvent e) {
            Point p = e.getPoint();
            if (scaled(START_SPOT).contains(p)) {
                actions.onStart();
            } else if (scaled(INSTRUCTIONS_SPOT).contains(p)) {
                actions.onInstructions();
            }
        }

        @Override
        public void mouseMoved(MouseEvent e) {
            Point p = e.getPoint();
            boolean overButton = scaled(START_SPOT).contains(p)
                    || scaled(INSTRUCTIONS_SPOT).contains(p);
            setCursor(overButton ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                    : Cursor.getDefaultCursor());
        }
    }
}
