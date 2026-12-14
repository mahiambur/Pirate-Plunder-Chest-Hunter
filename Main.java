import java.awt.*;
import javax.swing.*;

/**
 * Main class
 * Creates the SwingUtilities invoke later
 * Shows the entry screen first; clicking START swaps in the main game screen
 *
 * @author Purdue CS
 * @version December 10, 2026
 */

public class Main {

    // Main method for the program
    public static void main(String[] args) {
        // Run the GUI
        createGUI();
    }

    /*
     * Declares the invokeLater()
     * Sets up the JFrame, shows EntryPanel first, and switches to the
     * main GamePanel when the user clicks the START button on the artwork
     */
    private static void createGUI() {
        SwingUtilities.invokeLater(() -> {
            // Initialize JFrame
            JFrame frame = new JFrame("Pirate Plunder Chest Hunter");

            // Card layout lets us flip between the entry and game screens
            JPanel root = new JPanel(new CardLayout());
            GamePanel gamePanel = new GamePanel();
            // The HOME button on the game screen sails back to this entry card
            gamePanel.setActions(() ->
                    ((CardLayout) root.getLayout()).show(root, "entry"));
            EntryPanel entryPanel = new EntryPanel(new EntryPanel.EntryActions() {
                @Override
                public void onStart() {
                    // Fresh world each time START is pressed, then swap screens
                    gamePanel.startNewVoyage();
                    ((CardLayout) root.getLayout()).show(root, "game");
                    gamePanel.requestFocusInWindow();
                }

                @Override
                public void onInstructions() {
                    JOptionPane.showMessageDialog(frame,
                            "Sail your ship, dodge the seaweed, and collect treasure!\n" +
                            "1.) WASD to move your ship, orientation matters when shooting cannons\n" +
                            "2.) Spacebar to shoot cannons - they can destroy enemies and obstacles. Active obstacles such as seaweed will either move or be animated. Dormant ones will be static and cannot harm you.\n" + 
                            "3.) Compass power ups around the map give you a 3 second compass on the bottom left indicating direction of treasure\n" +
                            "4.) There a 3 levels in total, each one harder than the previous one. Collect all the treasure in each level to finish the game\n" +
                            "\n" +
                            "Demo instructions: the button on the top right in the main game screen will let you skip through levels\n" 
                                    ,
                            "How to Play",
                            JOptionPane.INFORMATION_MESSAGE);
                }
            });

            root.add(entryPanel, "entry");
            root.add(gamePanel, "game");

            // Show the entry screen first
            ((CardLayout) root.getLayout()).show(root, "entry");

            // Set up the frame parameters and make visible
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setSize(800, 600);
            frame.setLocationRelativeTo(null);
            frame.add(root);
            frame.setVisible(true);
        });
    }
}
