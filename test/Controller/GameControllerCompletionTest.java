package Controller;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.lang.reflect.Method;

import javax.swing.AbstractButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import Model.Difficulty;
import Model.ControllerTestFixtures;
import Model.GameEngine;
import Model.GameListener;
import Model.GameState;
import Model.PlayerColor;
import View.GameBoardView;
import View.MessageDialog;
import View.GameSetupView;
import View.GameSounds;
import View.ResultsView;
import View.GameSounds.SoundEffect;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

class GameControllerCompletionTest {

    private GameController controller;
    private JFrame frame;
    private GameEngine engine;

    private Timer dialogResponder;
    private CountDownLatch dialogAnswered;
    private String dialogTitle;
    private String dialogText;
    private String dialogProblem;

    /** Records requested effects so the test can check the game-over sound. */
    private final List<SoundEffect> playedSounds = new ArrayList<>();
    private final GameSounds recordingSounds = new GameSounds() {
        private boolean music = true;
        private boolean effects = true;
        @Override public void play(SoundEffect effect) { playedSounds.add(effect); }
        @Override public boolean isMusicOn() { return music; }
        @Override public void setMusicOn(boolean on) { music = on; }
        @Override public boolean isEffectsOn() { return effects; }
        @Override public void setEffectsOn(boolean on) { effects = on; }
    };

    @BeforeEach
    void setUp() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Set<Window> existingWindows = new HashSet<>(
                    Arrays.asList(Window.getWindows())
            );

            controller = new GameController(recordingSounds);
            controller.start();

            List<JFrame> newFrames = new ArrayList<>();

            for (Window window : Window.getWindows()) {
                if (!existingWindows.contains(window)
                        && window instanceof JFrame candidate) {
                    newFrames.add(candidate);
                }
            }

            assertEquals(1, newFrames.size());
            frame = newFrames.get(0);

            startTwoPlayerGame();
            engine = readControllerEngine();
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            if (dialogResponder != null) {
                dialogResponder.stop();
            }

            if (frame != null) {
                if (frame.getContentPane()
                        instanceof GameBoardView boardView) {
                    boardView.stopClock();
                }

                for (Window owned : frame.getOwnedWindows()) {
                    owned.dispose();
                }

                frame.dispose();
            }
        });
    }
    
    @Test
    void repeatedStartRequestsDoNotReplaceActiveGame() throws Exception {
        Method startGame = GameController.class.getDeclaredMethod(
                "startGame",
                Difficulty.class,
                List.class,
                List.class
        );

        startGame.setAccessible(true);

        SwingUtilities.invokeAndWait(() -> {
            GameEngine originalEngine = readControllerEngine();
            Container originalView = frame.getContentPane();

            for (int i = 0; i < 100; i++) {
                try {
                    startGame.invoke(
                            controller,
                            Difficulty.EASY,
                            List.of("Omer", "Gal"),
                            List.of(PlayerColor.values()[0],
                                    PlayerColor.values()[1])
                    );
                } catch (ReflectiveOperationException exception) {
                    throw new AssertionError(exception);
                }

                assertSame(originalEngine, readControllerEngine(),
                        "The active game engine must not be replaced");

                assertSame(originalView, frame.getContentPane(),
                        "The active game view must not be replaced");
            }
        });
    }

    @Test
    void exitIsBlockedUntilResultsAppear() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AbstractButton exit = findNamed(AbstractButton.class, "board-exit");
            assertTrue(exit.isEnabled());
            int pieceId = ControllerTestFixtures.prepareWinningMove(engine);
            assertTrue(engine.movePiece(pieceId));
            assertEquals(GameState.Phase.GAME_OVER, engine.state().phase());
            assertFalse(exit.isEnabled());
            assertEquals(JFrame.DO_NOTHING_ON_CLOSE, frame.getDefaultCloseOperation());
            exit.doClick(0);
            frame.dispatchEvent(new java.awt.event.WindowEvent(frame,
                    java.awt.event.WindowEvent.WINDOW_CLOSING));
            assertTrue(frame.isShowing());
            assertInstanceOf(GameBoardView.class, frame.getContentPane());
        });
        waitForResults();
        SwingUtilities.invokeAndWait(() -> {
            assertInstanceOf(ResultsView.class, frame.getContentPane());
            assertEquals(JFrame.EXIT_ON_CLOSE, frame.getDefaultCloseOperation());
            clickButton("results-main-menu");
            assertInstanceOf(View.MainMenuView.class, frame.getContentPane());
        });
    }

    @Test
    void winningMoveShowsResultsAfterAnimation()
            throws Exception {

        SwingUtilities.invokeAndWait(() -> {
            GameBoardView boardView = assertInstanceOf(
                    GameBoardView.class,
                    frame.getContentPane()
            );

            int pieceId =
                    ControllerTestFixtures.prepareWinningMove(engine);

            assertTrue(engine.movePiece(pieceId));

            assertEquals(GameState.Phase.GAME_OVER,
                    engine.state().phase());

            assertSame(boardView, frame.getContentPane(),
                    "יש להמתין לסיום האנימציה לפני החלפת המסך");
        });

        waitForResults();

        SwingUtilities.invokeAndWait(() -> {
            ResultsView results = assertInstanceOf(
                    ResultsView.class,
                    frame.getContentPane()
            );

            List<String> labels =
                    findComponents(results, JLabel.class)
                            .stream()
                            .map(JLabel::getText)
                            .toList();

            assertTrue(labels.contains("מקום 1:  שחקן 1"));

            assertTrue(labels.contains(
                    "מקום 2:  שחקן 2"));
            clickButton("results-main-menu");

            assertInstanceOf(
                    View.MainMenuView.class,
                    frame.getContentPane()
            );
        });
    }

    @Test
    void gameOverSoundPlaysOnceWhenResultsAppear() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            int pieceId = ControllerTestFixtures.prepareWinningMove(engine);
            assertTrue(engine.movePiece(pieceId));
            assertFalse(playedSounds.contains(SoundEffect.GAME_OVER),
                    "the fanfare waits until the final animation ends");
        });

        waitForResults();

        SwingUtilities.invokeAndWait(() -> assertEquals(1,
                playedSounds.stream().filter(SoundEffect.GAME_OVER::equals).count()));
    }

    @Test
    void unexpectedErrorShowsMessageAndKeepsGameWindowOpen()
            throws Exception {

        PrintStream originalErrorStream = System.err;
        ByteArrayOutputStream capturedErrors =
                new ByteArrayOutputStream();

        try (PrintStream testErrorStream = new PrintStream(
                capturedErrors, true, StandardCharsets.UTF_8)) {

            try {
                System.setErr(testErrorStream);

                SwingUtilities.invokeAndWait(() -> {
                    GameBoardView boardView = assertInstanceOf(
                            GameBoardView.class,
                            frame.getContentPane()
                    );

                    GameListener failingListener = new GameListener() {
                        @Override
                        public void onStateChanged(GameState state) {
                            throw new IllegalStateException(
                                    "Controller test failure");
                        }
                    };

                    engine.addListener(failingListener);

                    startDialogResponder();
                    clickButton("roll-button");

                    assertSame(boardView, frame.getContentPane());
                    assertTrue(frame.isShowing());
                });

                awaitDialog();

                SwingUtilities.invokeAndWait(() -> {
                    assertEquals("שגיאה", dialogTitle);

                    assertTrue(dialogText.contains(
                            "אירעה שגיאה לא צפויה"));

                    assertTrue(dialogText.contains(
                            "Controller test failure"));

                    assertTrue(frame.isShowing());

                    assertInstanceOf(
                            GameBoardView.class,
                            frame.getContentPane()
                    );
                });

                testErrorStream.flush();

                String errorOutput =
                        capturedErrors.toString(StandardCharsets.UTF_8);

                assertTrue(errorOutput.contains(
                        "java.lang.IllegalStateException: "
                        + "Controller test failure"),
                        "הבקר צריך לתעד את התקלה הצפויה");
            } finally {
                System.setErr(originalErrorStream);
            }
        }
    }
    private void startTwoPlayerGame() {
        clickButton("menu-new-game");

        assertInstanceOf(GameSetupView.class, frame.getContentPane());

        clickButton("player-count-2");

        PlayerColor[] availableColors = PlayerColor.values();

        for (int i = 0; i < 2; i++) {
            findNamed(JTextField.class, "player-name-" + i)
                    .setText("שחקן " + (i + 1));

            clickButton("player-color-" + i + "-"
                    + availableColors[i].name());
        }

        clickButton("setup-start");

        assertInstanceOf(
                GameBoardView.class,
                frame.getContentPane()
        );
    }

    private GameEngine readControllerEngine() {
        try {
            Field field =
                    GameController.class.getDeclaredField("engine");

            field.setAccessible(true);

            GameEngine result =
                    (GameEngine) field.get(controller);

            assertNotNull(result);

            return result;
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(
                    "Could not access the active game for the test",
                    exception
            );
        }
    }

    private void startDialogResponder() {
        dialogAnswered = new CountDownLatch(1);
        dialogProblem = null;

        dialogResponder = new Timer(50,event -> {
            for (Window window : frame.getOwnedWindows()) {
                if (window instanceof MessageDialog dialog && dialog.isShowing()) {
                    ((Timer) event.getSource()).stop();

                    dialogTitle = dialog.getTitle();

                    dialogText = findComponents(dialog,JLabel.class)
                    		.stream()
                            .map(JLabel::getText)
                            .filter(Objects::nonNull)
                            .reduce("",(left,right) -> left + "\n" + right);

                    List<AbstractButton> buttons = findComponents(dialog,AbstractButton.class)
                            .stream()
                            .filter(button -> "message-ok".equals(button.getName()))
                            .toList();

                    if (buttons.size() == 1 && buttons.get(0).isEnabled()) {
                        buttons.get(0).doClick(0);

                        if (dialog.isShowing()) {
                            dialogProblem = "חלון ההודעה לא נסגר לאחר לחיצה על אישור";
                            dialog.dispose();
                        }
                    } else {
                        dialogProblem = "לא נמצא כפתור אישור יחיד ופעיל";
                        dialog.dispose();
                    }

                    dialogAnswered.countDown();
                    return;
                }
            }
        });

        dialogResponder.start();
    }
    private void awaitDialog() throws InterruptedException {
        assertTrue(
                dialogAnswered.await(10, TimeUnit.SECONDS),
                "חלון ההודעה צריך להופיע בתוך עשר שניות"
        );

        assertNull(dialogProblem, dialogProblem);
    }

    private void clickButton(String name) {
        AbstractButton button = findNamed(AbstractButton.class, name);

        assertTrue(button.isEnabled(),
                "הכפתור צריך להיות פעיל " + name);

        button.doClick(0);
    }
    
    /** Waits for the results screen after the final animation. */
    private void waitForResults() throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        java.util.concurrent.atomic.AtomicBoolean resultsShown = new java.util.concurrent.atomic.AtomicBoolean(false);
        while (System.nanoTime() < deadline) {
            SwingUtilities.invokeAndWait(() -> resultsShown.set(frame.getContentPane() instanceof ResultsView));
            if (resultsShown.get()) {
                return;
            }
            Thread.sleep(50);
        }
        fail("The results screen should appear after the final animation");
    }

    /** Finds exactly one component by its stable name, not its visible text. */
    private <T extends Component> T findNamed(Class<T> type, String name) {
        List<T> matches =
                findComponents(frame.getContentPane(), type)
                        .stream()
                        .filter(component ->
                                name.equals(component.getName()))
                        .toList();

        assertEquals(1, matches.size(),
                "צריך להימצא רכיב אחד עם המזהה " + name);

        return matches.get(0);
    }

    private <T extends Component> List<T> findComponents(
            Container container, Class<T> type) {

        List<T> matches = new ArrayList<>();

        for (Component component : container.getComponents()) {
            if (type.isInstance(component)) {
                matches.add(type.cast(component));
            }

            if (component instanceof Container childContainer) {
                matches.addAll(findComponents(childContainer, type));
            }
        }

        return matches;
    }
}