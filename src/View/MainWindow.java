package View;

import javax.swing.*;
import java.awt.*;

/** The application window. The Controller tells it which screen to show. */
public final class MainWindow {
    private final JFrame frame = new JFrame("לודו קואלה");

    /** Configure the desktop window and its initial dimensions. */
    public MainWindow() {
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        frame.setSize(Math.min(1220, screen.width),Math.min(840, screen.height));
        frame.setMinimumSize(new Dimension(Math.min(1000, screen.width),Math.min(720, screen.height)));
        frame.setLocationRelativeTo(null);
    }

    /** Replace the visible screen while preserving right-to-left layout. */
    public void showScreen(JComponent screen) {
        screen.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        frame.setContentPane(screen);
        frame.revalidate();
        frame.repaint();
        if (!frame.isVisible()) frame.setVisible(true);
    }

    /** Keep the window open while the final animation and winner message are pending. */
    public void setCloseEnabled(boolean enabled) {
        frame.setDefaultCloseOperation(enabled
                ? WindowConstants.EXIT_ON_CLOSE : WindowConstants.DO_NOTHING_ON_CLOSE);
    }

    /** Parent component for dialogs. */
    public Component component() { return frame; }

    /** Dispose the application window. */
    public void close() { frame.dispose(); }
}
