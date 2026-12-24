package Controller;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.lang.reflect.Field;

import javax.swing.AbstractButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import Model.AdminAuthenticator;
import Model.CardWindow;
import Model.ControllerTestFixtures;
import Model.Difficulty;
import Model.GameEngine;
import Model.GameHistoryRepository;
import Model.GameState;
import Model.PlayerColor;
import View.GameSounds;
import View.HistoryView;
import View.MainMenuView;

/** FR-50, FR-52: a finished game is saved once and then appears on the history screen. */
class GameControllerHistoryTest {

    @TempDir
    Path folder;

    private JFrame frame;
    private GameController controller;
    private GameHistoryRepository history;
    private Timer responder;
    private CountDownLatch dialogClosed;

    @BeforeEach
    void setUp() throws Exception {
        history = new GameHistoryRepository(folder.resolve("history.csv"));
        SwingUtilities.invokeAndWait(() -> {
            Set<Window> before = new HashSet<>(Arrays.asList(Window.getWindows()));
            controller = new GameController(GameSounds.silent(), history, AdminAuthenticator.denyAll());
            controller.start();
            for (Window window : Window.getWindows()) {
                if (!before.contains(window) && window instanceof JFrame candidate) frame = candidate;
            }
            assertNotNull(frame);
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            if (responder != null) responder.stop();
            for (Window owned : frame.getOwnedWindows()) owned.dispose();
            frame.dispose();
        });
    }

    @Test
    void finishedGameIsSavedOnceAndShownInHistory() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            startTwoPlayerGame();
            GameEngine engine = readEngine();
            int pieceId = ControllerTestFixtures.prepareWinningMove(engine);
            closeNextDialog();
            assertTrue(engine.movePiece(pieceId));
        });
        assertTrue(dialogClosed.await(10, TimeUnit.SECONDS), "the winner message should appear");

        assertEquals(2, Files.readAllLines(history.file()).size(), "header and one game row");

        SwingUtilities.invokeAndWait(() -> {
            click("results-main-menu");
            assertInstanceOf(MainMenuView.class, frame.getContentPane());
            click("menu-history");
            assertInstanceOf(HistoryView.class, frame.getContentPane());
            JTable table = find(frame.getContentPane(), JTable.class).get(0);
            assertEquals(1, table.getRowCount());
            assertEquals("Gal", table.getValueAt(0, 3));
            assertEquals("Dor", table.getValueAt(0, 4));
            click("history-back");
            assertInstanceOf(MainMenuView.class, frame.getContentPane());
        });
    }

    /** Extreme acceptance test (Koala-Extreme-Final, p. 6): one Extreme row, and nothing is left for a Hard game. */
    @Test
    void extremeGameIsSavedWithItsLevelAndTheNextHardGameStartsClean() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            startTwoPlayerGame(Difficulty.EXTREME);
            GameEngine engine = readEngine();
            ControllerTestFixtures.buyDiceLock(engine);
            int pieceId = ControllerTestFixtures.prepareWinningMove(engine);
            closeNextDialog();
            assertTrue(engine.movePiece(pieceId));
        });
        assertTrue(dialogClosed.await(10, TimeUnit.SECONDS), "the winner message should appear");

        SwingUtilities.invokeAndWait(() -> {
            click("results-main-menu");
            click("menu-history");
            JTable table = find(frame.getContentPane(), JTable.class).get(0);
            assertEquals(1, table.getRowCount());
            assertEquals("אקסטרים", table.getValueAt(0, 1));
            click("history-back");

            startTwoPlayerGame(Difficulty.HARD);
            GameState state = readEngine().state();
            assertEquals(Difficulty.HARD, state.difficulty());
            assertEquals(CardWindow.CLOSED, state.cardWindow());
            assertTrue(state.board().jumps().isEmpty());
            readEngine().rollDice();
            assertTrue(state.latestRoll().hasMultiplier());
            assertFalse(state.diceLocked());
        });
    }

    private void startTwoPlayerGame() {
        startTwoPlayerGame(Difficulty.EASY);
    }

    private void startTwoPlayerGame(Difficulty difficulty) {
        click("menu-new-game");
        click("difficulty-" + difficulty.name());
        click("player-count-2");
        String[] names = {"Gal", "Dor"};
        for (int i = 0; i < 2; i++) {
            named(JTextField.class, "player-name-" + i).setText(names[i]);
            click("player-color-" + i + "-" + PlayerColor.values()[i].name());
        }
        click("setup-start");
    }

    private GameEngine readEngine() {
        try {
            Field field = GameController.class.getDeclaredField("engine");
            field.setAccessible(true);
            return (GameEngine) field.get(controller);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    /** Presses OK on the next message box (the winner announcement). */
    private void closeNextDialog() {
        dialogClosed = new CountDownLatch(1);
        responder = new Timer(50, event -> {
            for (Window window : frame.getOwnedWindows()) {
                if (window instanceof JDialog dialog && dialog.isShowing()) {
                    responder.stop();
                    find(dialog, JOptionPane.class).forEach(pane -> pane.setValue(JOptionPane.OK_OPTION));
                    dialog.dispose();
                    dialogClosed.countDown();
                    return;
                }
            }
        });
        responder.start();
    }

    private void click(String name) {
        AbstractButton button = named(AbstractButton.class, name);
        assertTrue(button.isEnabled(), name);
        button.doClick(0);
    }

    private <T extends Component> T named(Class<T> type, String name) {
        List<T> matches = find(frame.getContentPane(), type).stream().filter(c -> name.equals(c.getName())).toList();
        assertEquals(1, matches.size(), name);
        return matches.get(0);
    }

    private static <T extends Component> List<T> find(Container container, Class<T> type) {
        List<T> matches = new ArrayList<>();
        for (Component component : container.getComponents()) {
            if (type.isInstance(component)) matches.add(type.cast(component));
            if (component instanceof Container child) matches.addAll(find(child, type));
        }
        return matches;
    }
}
