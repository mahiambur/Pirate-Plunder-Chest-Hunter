import java.awt.*;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * CompassSprite class
 * The HUD treasure compass: eight little PixelSprite dials, one per heading,
 * loaded from the compassSprites/ direction folders. GamePanel feeds it the
 * vector from the player to the hidden chest; the compass snaps that bearing
 * to the nearest 45-degree octant (N/NE/E/SE/S/SW/W/NW) and draws the
 * matching dial, whose frames wobble gently so the needle always looks alive.
 * It is a pure screen-space HUD widget, so the ship never leaves the view.
 *
 * @author Purdue CS
 * @version December 11, 2026
 */

class CompassSprite {

    // The eight heading dial folders (each holds its own short needle anim)
    private static final String NORTH = "compassSprites/compassDueNorth";
    private static final String NORTHEAST = "compassSprites/compassNorthEast";
    private static final String EAST = "compassSprites/compassDueEast";
    private static final String SOUTHEAST = "compassSprites/compassSouthEast";
    private static final String SOUTH = "compassSprites/compassDueSouth";
    private static final String SOUTHWEST = "compassSprites/compassSouthWest";
    private static final String WEST = "compassSprites/compassDueWest";
    private static final String NORTHWEST = "compassSprites/compassNorthWest";

    // One animated dial per heading, all preloaded at construction time
    private final Map<String, PixelSprite> dials = new LinkedHashMap<>();

    /*
     * CompassSprite constructor
     * Loads every direction folder once so the HUD never touches disk while
     * sailing. The dials do not bob (they are pinned to the HUD corner).
     */
    public CompassSprite(int scale) {
        String[] folders = {NORTH, NORTHEAST, EAST, SOUTHEAST,
                SOUTH, SOUTHWEST, WEST, NORTHWEST};
        for (String folder : folders) {
            dials.put(folder, new PixelSprite(folder, 0, 0, scale, false));
        }
    }

    /*
     * pickDial()
     * Chooses the heading folder for a (dx, dy) world offset using screen
     * axes (y grows downward), rounding the bearing to the nearest 45 degrees.
     */
    public PixelSprite pickDial(double dx, double dy) {
        double deg = Math.toDegrees(Math.atan2(dy, dx));
        int octant = (int) Math.round(deg / 45.0);  // -4..+4, 0 = due east
        String folder;
        switch (octant) {
            case -4:
            case 4:
                folder = WEST;
                break;
            case -3:
                folder = NORTHWEST;
                break;
            case -2:
                folder = NORTH;
                break;
            case -1:
                folder = NORTHEAST;
                break;
            case 1:
                folder = SOUTHEAST;
                break;
            case 2:
                folder = SOUTH;
                break;
            case 3:
                folder = SOUTHWEST;
                break;
            default:
                folder = EAST;
        }
        return dials.get(folder);
    }

    /*
     * draw()
     * Paints a small brass bezel ring and the dial whose needle points along
     * (dx, dy), centered at the given HUD position.
     */
    public void draw(Graphics2D g2, double cx, double cy, double dx, double dy,
                     int frameW, int frameH) {
        PixelSprite dial = pickDial(dx, dy);
        int size = Math.max(dial.getScaledWidth(), dial.getScaledHeight());

        // Brass bezel behind the dial
        g2.setColor(new Color(212, 175, 55, 120));
        g2.fillOval((int) (cx - size * 0.62), (int) (cy - size * 0.62),
                (int) (size * 1.24), (int) (size * 1.24));
        g2.setColor(new Color(242, 224, 170));
        g2.drawOval((int) (cx - size * 0.62), (int) (cy - size * 0.62),
                (int) (size * 1.24), (int) (size * 1.24));

        dial.draw(g2, cx, cy, frameW, frameH);
    }
}
