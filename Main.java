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
                            "Sail your ship, dodge the seaweed, and collect treasure!\n"
                                    + "Full instructions coming soon.",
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
