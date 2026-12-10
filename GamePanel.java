import java.awt.*;
import java.util.ArrayList;
import javax.swing.*;

/**
 * GamePanel class
 * The main game screen (placeholder for now). Extends JPanel, paints an
 * ocean backdrop, and animates the pirate ship, shooting ship, and seaweed
 * sprite folders through the shared Sprite list.
 *
 * @author Purdue CS
 * @version December 10, 2026
 */

class GamePanel extends JPanel {
    // A list that contains the sprites to be animated
    private final ArrayList<Sprite> sprites;

    public GamePanel() {
        sprites = new ArrayList<>();
        setFocusable(true);
        setBackground(Color.decode("#0a3b66")); // deep ocean blue

        // Place pixel-art sprites at fractional positions of the panel so
        // the scene survives resizes. Scale 4 keeps the 32px art crisp.
        addSprite(new PixelSprite("pirateSprite", 240, 430, 4));
        addSprite(new PixelSprite("pirateSpriteShoot", 420, 430, 4));
        addSprite(new PixelSprite("seaweedSprite", 120, 520, 4, false));
        addSprite(new PixelSprite("seaweedSprite", 620, 530, 4, false));
        addSprite(new PixelSprite("seaweedSprite", 720, 515, 4, false));

        // Sets a basic timer that calls repaint on a set interval
        new Timer(64, e -> {
            repaint();
        }).start();
    }

    // Method to add sprites to the game panel
    public void addSprite(Sprite s) {
        this.sprites.add(s);
    }

    // Method that loops through all sprites and draws them every time repaint is called by the timer
    @Override
    protected void paintComponent(Graphics g) {
        // This super call is required!
        super.paintComponent(g);

        // Simple water-line so the placeholder screen reads as a sea scene
        Graphics2D g2 = (Graphics2D) g;
        g2.setColor(Color.decode("#155a8a"));
        g2.fillRect(0, (int) (getHeight() * 0.72), getWidth(), getHeight());

        // Loop through sprites and call draw on each
        for (Sprite s : sprites) {
            s.draw(g2, s.getX(), s.getY(), getWidth(), getHeight());
        }

        // Placeholder title text until the real game is built
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 28));
        String msg = "Main Game - coming soon!";
        int tx = (getWidth() - g2.getFontMetrics().stringWidth(msg)) / 2;
        g2.drawString(msg, tx, 60);
    }

}
