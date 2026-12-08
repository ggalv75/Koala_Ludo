package View;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.awt.Component;
import java.awt.Container;

import javax.swing.JButton;

/** Finds named Swing components in tests. */
final class TestComponents {
    private TestComponents() { }

    /** The button with the given name inside the container; fails the test if there is none. */
    static JButton button(Container container, String name) {
        JButton found = search(container, name);
        assertNotNull(found, "No button named " + name);
        return found;
    }

    private static JButton search(Container container, String name) {
        for (Component component : container.getComponents()) {
            if (component instanceof JButton button && name.equals(button.getName())) return button;
            if (component instanceof Container child) {
                JButton found = search(child, name);
                if (found != null) return found;
            }
        }
        return null;
    }
}
