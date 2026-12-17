package View;

import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression tests for the responsive layout of the game setup screen.
 */
class GameSetupViewTest {

    private static final int DEFAULT_WIDTH = 1220;
    private static final int DEFAULT_HEIGHT = 840;

    private static final int SMALL_WIDTH = 980;
    private static final int SMALL_HEIGHT = 680;

    private static final int MIN_NAME_FIELD_WIDTH = 100;

    @Test
    void playerNameFieldsRemainAccessibleInSmallWindow()
            throws Exception {

        SwingUtilities.invokeAndWait(() -> {
            GameSetupView view = createView();

            resizeAndLayout(view, SMALL_WIDTH, SMALL_HEIGHT);

            assertNameFieldsAccessible(view, 2);
            assertStartButtonAccessible(view);
        });
    }

    @Test
    void fourPlayerNameFieldsRemainAccessibleInSmallWindow()
            throws Exception {

        SwingUtilities.invokeAndWait(() -> {
            GameSetupView view = createView();

            AbstractButton fourPlayers = findNamed(
                    view, "player-count-4", AbstractButton.class);

            fourPlayers.doClick(0);

            resizeAndLayout(view, SMALL_WIDTH, SMALL_HEIGHT);

            assertNameFieldsAccessible(view, 4);
            assertStartButtonAccessible(view);
        });
    }

    @Test
    void resizingPreservesPlayerNameFieldsAndEnteredText()
            throws Exception {

        SwingUtilities.invokeAndWait(() -> {
            GameSetupView view = createView();

            resizeAndLayout(view, DEFAULT_WIDTH, DEFAULT_HEIGHT);

            JTextField first = findNamed(
                    view, "player-name-0", JTextField.class);

            JTextField second = findNamed(
                    view, "player-name-1", JTextField.class);

            first.setText("Omer");
            second.setText("Gal");

            assertNameFieldsAccessible(view, 2);

            resizeAndLayout(view, SMALL_WIDTH, SMALL_HEIGHT);

            assertNameFieldsAccessible(view, 2);
            assertStartButtonAccessible(view);

            resizeAndLayout(view, DEFAULT_WIDTH, DEFAULT_HEIGHT);

            assertNameFieldsAccessible(view, 2);
            assertStartButtonAccessible(view);

            assertEquals("Omer", first.getText());
            assertEquals("Gal", second.getText());
        });
    }

    private static GameSetupView createView() {
        GameSetupView view = new GameSetupView(
                (difficulty, names, colors) -> {},
                () -> {}
        );

        view.applyComponentOrientation(
                ComponentOrientation.RIGHT_TO_LEFT);

        return view;
    }

    private static void resizeAndLayout(
            GameSetupView view, int width, int height) {

        view.setSize(width, height);
        layoutRecursively(view);
    }

    private static void layoutRecursively(Container container) {
        container.doLayout();

        for (Component component : container.getComponents()) {
            if (component instanceof Container child) {
                layoutRecursively(child);
            }
        }
    }

    private static void assertNameFieldsAccessible(
            GameSetupView view, int playerCount) {

        for (int i = 0; i < playerCount; i++) {
            JTextField field = findNamed(
                    view, "player-name-" + i, JTextField.class);

            JPanel row = findNamed(
                    view, "player-row-" + i, JPanel.class);

            assertTrue(row.isVisible(),
                    "Player row " + i + " must remain visible");

            assertTrue(field.isVisible(),
                    "Name field " + i + " must remain visible");

            assertTrue(field.isEnabled(),
                    "Name field " + i + " must remain enabled");

            assertTrue(field.isEditable(),
                    "Name field " + i + " must remain editable");

            assertTrue(field.getWidth() >= MIN_NAME_FIELD_WIDTH,
                    "Name field " + i + " is too narrow: "
                            + field.getWidth());

            assertTrue(field.getHeight() > 0,
                    "Name field " + i + " must have positive height");
        }
    }

    private static void assertStartButtonAccessible(
            GameSetupView view) {

        JButton button = findNamed(
                view, "setup-start", JButton.class);

        assertTrue(button.isVisible());
        assertTrue(button.getWidth() > 0);
        assertTrue(button.getHeight() > 0);

        Rectangle bounds = SwingUtilities.convertRectangle(
                button.getParent(), button.getBounds(), view);

        assertTrue(
                new Rectangle(0, 0, view.getWidth(), view.getHeight())
                        .contains(bounds),
                "Start button must remain inside the setup screen");
    }

    private static <T extends Component> T findNamed(
            Container root, String name, Class<T> type) {

        T component = searchNamed(root, name, type);

        assertNotNull(component, "Component not found: " + name);

        return component;
    }

    private static <T extends Component> T searchNamed(
            Component component, String name, Class<T> type) {

        if (name.equals(component.getName())
                && type.isInstance(component)) {

            return type.cast(component);
        }

        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                T result = searchNamed(child, name, type);

                if (result != null) {
                    return result;
                }
            }
        }

        return null;
    }
}