package Controller;

import static org.junit.jupiter.api.Assertions.*;
import Model.*;
import View.*;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.AbstractButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JPasswordField;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Real Swing navigation wired to an isolated encrypted database. */
class GameControllerDatabaseIntegrationTest {
    private static final String PASSWORD = "Only-A-Test-Admin-Password-27!";
    private static QuestionRepository seed;
    @TempDir Path directory;
    private ApplicationData data;
    private GameController controller;
    private JFrame frame;
    private Timer responder;
    private String dialogProblem;
    private int setupDialogs;
    private int loginDialogs;
    private int wrongLogins;
    private int messages;

    @BeforeAll static void loadSeed() throws Exception { seed = QuestionRepository.fromResources(); }

    @BeforeEach void setUp() throws Exception {
        data = ApplicationData.open(directory.resolve("application"), seed);
        SwingUtilities.invokeAndWait(() -> {
            Set<Window> before = new HashSet<>(Arrays.asList(Window.getWindows()));
            controller = new GameController(GameSounds.silent(),
                    new GameHistoryRepository(directory.resolve("history.csv")), data);
            controller.start();
            frame = Arrays.stream(Window.getWindows())
                    .filter(window -> !before.contains(window) && window instanceof JFrame)
                    .map(window -> (JFrame) window).findFirst().orElseThrow();
        });
    }

    @AfterEach void tearDown() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            if (responder != null) responder.stop();
            if (frame != null) {
                if (frame.getContentPane() instanceof GameBoardView board) board.stopClock();
                for (Window owned : frame.getOwnedWindows()) owned.dispose();
                frame.dispose();
            }
        });
        if (data != null) data.close();
    }

    @Test void firstSetupThenLoginOpensDianasManagementAndBackRevokesAccess() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            respondToDialogs(false);
            click("menu-questions");
            assertNull(dialogProblem);
            assertEquals(1, setupDialogs);
            assertEquals(1, loginDialogs);
            assertInstanceOf(QuestionManagementView.class, frame.getContentPane());
            JTable table = descendants(frame.getContentPane(), JTable.class).get(0);
            assertEquals(seed.size(), table.getRowCount());
            assertTrue(data.authentication().isAuthenticated());
            descendants(frame.getContentPane(), AbstractButton.class).stream()
                    .filter(button -> "חזרה".equals(button.getText())).findFirst().orElseThrow().doClick(0);
            assertInstanceOf(MainMenuView.class, frame.getContentPane());
            assertFalse(data.authentication().isAuthenticated());
        });
        assertFalse(data.administrators().needsInitialSetup());
        assertThrows(SecurityException.class, () -> data.questionManagement().getAllQuestions());
    }

    @Test void existingAdministratorLogsInWithoutSeeingSetupAgain() throws Exception {
        data.administrators().initializeFirstAdministrator("dor-admin", PASSWORD.toCharArray());
        SwingUtilities.invokeAndWait(() -> {
            respondToDialogs(false);
            click("menu-questions");
            assertNull(dialogProblem);
            assertEquals(0, setupDialogs);
            assertEquals(1, loginDialogs);
            assertInstanceOf(QuestionManagementView.class, frame.getContentPane());
        });
    }

    @Test void cancellingFirstSetupKeepsMainMenuAndDoesNotCreateAdministrator() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            respondToDialogs(true);
            click("menu-questions");
            assertNull(dialogProblem);
            assertEquals(1, setupDialogs);
            assertEquals(0, loginDialogs);
            assertInstanceOf(MainMenuView.class, frame.getContentPane());
        });
        assertTrue(data.administrators().needsInitialSetup());
        assertFalse(data.authentication().isAuthenticated());
    }

    @Test void blockedLoginStaysBlockedUntilTheGameIsRestarted() throws Exception {
        data.administrators().initializeFirstAdministrator("dor-admin", PASSWORD.toCharArray());
        SwingUtilities.invokeAndWait(() -> {
            loginWithWrongPassword(2);
            click("menu-questions"); // two wrong passwords, then cancel
            assertNull(dialogProblem);
            assertEquals(2, wrongLogins);
            assertEquals(0, messages);

            loginWithWrongPassword(3);
            click("menu-questions"); // one more wrong password blocks the login
            assertNull(dialogProblem);
            assertEquals(3, wrongLogins);
            assertEquals(1, messages);

            click("menu-questions"); // only the message; the login window does not open
            assertNull(dialogProblem);
            assertEquals(3, wrongLogins);
            assertEquals(2, messages);
            assertInstanceOf(MainMenuView.class, frame.getContentPane());
            assertFalse(data.authentication().authenticate("dor-admin", PASSWORD.toCharArray()));
        });
        data.close();
        data = ApplicationData.open(directory.resolve("application"), seed); // the next run
        assertTrue(data.authentication().authenticate("dor-admin", PASSWORD.toCharArray()));
    }

    @ParameterizedTest
    @EnumSource(value = Difficulty.class, names = {"MEDIUM", "HARD"})
    void newGameReceivesEditedDatabaseQuestions(Difficulty difficulty) throws Exception {
        data.administrators().initializeFirstAdministrator("dor-admin", PASSWORD.toCharArray());
        assertTrue(data.authentication().authenticate("dor-admin", PASSWORD.toCharArray()));
        for (var entry : data.questionManagement().getAllQuestions()) {
            if (entry.draft().level() == QuestionLevel.EASY) {
                var original = entry.draft();
                data.questionManagement().updateQuestion(entry.id(), new QuestionDraft(
                        original.topic(), "DB-" + entry.id(), original.options(), original.level(), 2));
            }
        }
        data.authentication().logout();
        SwingUtilities.invokeAndWait(() -> {
            respondToDialogs(false);
            click("menu-new-game");
            click("player-count-2");
            click("difficulty-" + difficulty.name());
            named(frame.getContentPane(), JTextField.class, "player-name-0").setText("Dor");
            named(frame.getContentPane(), JTextField.class, "player-name-1").setText("Gal");
            click("player-color-0-" + PlayerColor.values()[0].name());
            click("player-color-1-" + PlayerColor.values()[1].name());
            click("setup-start");
            responder.stop();
            assertNull(dialogProblem);
            assertInstanceOf(GameBoardView.class, frame.getContentPane());
            try {
                Field engineField = GameController.class.getDeclaredField("engine");
                engineField.setAccessible(true);
                GameEngine engine = (GameEngine) engineField.get(controller);
                Field serviceField = GameEngine.class.getDeclaredField("questionService");
                serviceField.setAccessible(true);
                QuestionService questions = (QuestionService) serviceField.get(engine);
                Question selected = questions.startQuestion(QuestionLevel.EASY);
                assertEquals("DB-" + selected.id(), selected.text());
                assertTrue(questions.submitAnswer(2).correct());
            } catch (ReflectiveOperationException error) {
                throw new AssertionError(error);
            }
        });
    }

    private void respondToDialogs(boolean cancelSetup) {
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15);
        responder = new Timer(50, event -> {
            try {
                if (System.nanoTime() > deadline) throw new AssertionError("Dialog response timed out");
                for (Window window : frame.getOwnedWindows()) {
                    if (!(window instanceof JDialog dialog) || !dialog.isShowing()) continue;
                    if (dialog instanceof AdminSetupDialog) {
                        setupDialogs++;
                        if (cancelSetup) {
                            named(dialog, AbstractButton.class, "admin-setup-cancel").doClick(0);
                            responder.stop();
                        } else {
                            named(dialog, JTextField.class, "admin-setup-username").setText("dor-admin");
                            named(dialog, JPasswordField.class, "admin-setup-password").setText(PASSWORD);
                            named(dialog, JPasswordField.class, "admin-setup-confirmation").setText(PASSWORD);
                            named(dialog, JPasswordField.class, "admin-setup-code")
                                    .setText(java.nio.file.Files.readAllLines(data.setupCodeFile()).get(1));
                            named(dialog, AbstractButton.class, "admin-setup-submit").doClick(0);
                        }
                    } else if (dialog instanceof AdminLoginDialog) {
                        loginDialogs++;
                        named(dialog, JTextField.class, "admin-username").setText("dor-admin");
                        named(dialog, JPasswordField.class, "admin-password").setText(PASSWORD);
                        named(dialog, AbstractButton.class, "admin-login").doClick(0);
                        responder.stop();
                    } else {
                        throw new AssertionError("Unexpected dialog: " + dialog.getTitle());
                    }
                    return;
                }
            } catch (Throwable problem) {
                dialogProblem = problem.toString();
                responder.stop();
                for (Window window : frame.getOwnedWindows()) window.dispose();
            }
        });
        responder.start();
    }

    /** Types wrong passwords until the given total, then cancels; closes any message that appears. */
    private void loginWithWrongPassword(int total) {
        if (responder != null) responder.stop();
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15);
        responder = new Timer(50, event -> {
            try {
                if (System.nanoTime() > deadline) throw new AssertionError("Dialog response timed out");
                for (Window window : frame.getOwnedWindows()) {
                    if (!window.isShowing()) continue;
                    if (window instanceof MessageDialog message) {
                        messages++;
                        named(message, AbstractButton.class, "message-ok").doClick(0);
                    } else if (window instanceof AdminLoginDialog login && wrongLogins < total) {
                        wrongLogins++;
                        named(login, JTextField.class, "admin-username").setText("dor-admin");
                        named(login, JPasswordField.class, "admin-password").setText("wrong-password");
                        named(login, AbstractButton.class, "admin-login").doClick(0);
                    } else if (window instanceof AdminLoginDialog login) {
                        named(login, AbstractButton.class, "admin-cancel").doClick(0);
                    }
                    return;
                }
            } catch (Throwable problem) {
                dialogProblem = problem.toString();
                responder.stop();
                for (Window window : frame.getOwnedWindows()) window.dispose();
            }
        });
        responder.start();
    }

    private void click(String name) {
        AbstractButton button = named(frame.getContentPane(), AbstractButton.class, name);
        assertTrue(button.isEnabled(), name);
        button.doClick(0);
    }

    private static <T extends Component> T named(Container root, Class<T> type, String name) {
        return descendants(root, type).stream().filter(component -> name.equals(component.getName()))
                .findFirst().orElseThrow(() -> new AssertionError("Missing component: " + name));
    }

    private static <T extends Component> List<T> descendants(Container root, Class<T> type) {
        List<T> result = new ArrayList<>();
        for (Component child : root.getComponents()) {
            if (type.isInstance(child)) result.add(type.cast(child));
            if (child instanceof Container container) result.addAll(descendants(container, type));
        }
        return result;
    }
}
