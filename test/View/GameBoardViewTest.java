
package View;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import Model.Difficulty;
import Model.ExtremeCard;
import Model.ExtremeCardShop;
import Model.GameEngine;
import Model.PlayerColor;

class GameBoardViewTest {

    private GameBoardView view;
    private GameEngine engine;
    private AtomicLong elapsedSeconds;

    private int rollCalls;
    private int exitCalls;
    private int pieceClickCalls;

    @BeforeEach
    void setUp() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            PlayerColor[] colors = PlayerColor.values();

            engine = new GameEngine(
                    Difficulty.EASY,
                    List.of("דור", "גל"),
                    List.of(colors[0], colors[1])
            );

            elapsedSeconds = new AtomicLong(65);

            view = new GameBoardView(
                    elapsedSeconds::get,
                    () -> rollCalls++,
                    pieceId -> pieceClickCalls++,
                    () -> exitCalls++
            );

            view.onStateChanged(engine.state());
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        SwingUtilities.invokeAndWait(this::disposeBoard);
    }

    // =========================================================
    // Existing board tests
    // =========================================================

    @Test
    void displaysInitialGameInformation() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            List<String> texts = labelTexts();

            assertTrue(texts.contains(
                    "רמת קושי: " + Difficulty.EASY.displayName()));

            assertTrue(texts.contains("התור של דור"));
            assertTrue(texts.contains("ממתין להטלה"));
            assertPlayerRow("דור", "0/4 בבית");
            assertPlayerRow("גל", "0/4 בבית");

            JButton rollButton = findButton("roll-button");

            assertEquals("הטלת קובייה", rollButton.getText());
            assertTrue(rollButton.isEnabled());

            assertEquals(0, rollCalls);
            assertEquals(0, exitCalls);
            assertEquals(0, pieceClickCalls);
        });
    }

    @Test
    void refreshesDisplayedTimeFromSuppliedElapsedSeconds()
            throws Exception {

        SwingUtilities.invokeAndWait(() -> {
            assertTrue(labelTexts().contains("00:01:05"));

            elapsedSeconds.set(3661);
            view.onStateChanged(engine.state());

            List<String> texts = labelTexts();

            assertTrue(texts.contains("01:01:01"),
                    "התצוגה צריכה להתעדכן לזמן החדש");

            assertFalse(texts.contains("00:01:05"),
                    "הזמן הקודם צריך להתחלף");
        });
    }

    @Test
    void rollButtonInvokesOnlyRollAction() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JButton rollButton = findButton("roll-button");

            assertTrue(rollButton.isEnabled());

            rollButton.doClick(0);

            // The real roll is requested only after the die animation ends.
            assertEquals(0, rollCalls,
                    "ההטלה נשלחת רק בסוף אנימציית הקובייה");

            assertFalse(rollButton.isEnabled(),
                    "הכפתור חסום בזמן שהקובייה מתגלגלת");

            rollButton.doClick(0);
        });

        awaitRollCalls(1);

        SwingUtilities.invokeAndWait(() -> {
            assertEquals(1, rollCalls,
                    "לחיצה כפולה בזמן אנימציה מפעילה הטלה אחת בלבד");

            assertEquals(0, exitCalls);
            assertEquals(0, pieceClickCalls);
        });
    }

    @Test
    void exitButtonInvokesOnlyExitAction() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JButton exitButton = findButton("board-exit");

            assertTrue(exitButton.isEnabled());

            exitButton.doClick(0);

            assertEquals(1, exitCalls);
            assertEquals(0, rollCalls);
            assertEquals(0, pieceClickCalls);
        });
    }

    @Test
    void displaysGameLogAsReadOnly() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            List<JTextArea> textAreas =
                    findComponents(view, JTextArea.class);

            assertEquals(1, textAreas.size());

            JTextArea log = textAreas.get(0);

            assertFalse(log.isEditable(),
                    "המשתמש לא אמור לערוך את יומן המשחק");

            assertFalse(log.getText().isBlank(),
                    "היומן צריך להציג את הודעת תחילת המשחק");

            assertEquals(
                    String.join("\n", engine.state().recentLog()),
                    log.getText()
            );
        });
    }

    @Test
    void timerAutomaticallyUpdatesDisplayedTime() throws Exception {
        CountDownLatch timerReadTime = new CountDownLatch(1);
        GameBoardView[] timedView = new GameBoardView[1];

        try {
            SwingUtilities.invokeAndWait(() -> {
                timedView[0] = new GameBoardView(
                        () -> {
                            timerReadTime.countDown();
                            return 3661L;
                        },
                        () -> { },
                        pieceId -> { },
                        () -> { }
                );
            });

            assertTrue(timerReadTime.await(5, TimeUnit.SECONDS),
                    "הטיימר צריך לבקש את זמן המשחק בתוך חמש שניות");

            SwingUtilities.invokeAndWait(() -> {
                List<String> texts =
                        findComponents(timedView[0], JLabel.class)
                                .stream()
                                .map(JLabel::getText)
                                .toList();

                assertTrue(texts.contains("01:01:01"),
                        "השעון צריך להתעדכן אוטומטית לזמן שסופק");
            });
        } finally {
            SwingUtilities.invokeAndWait(() -> {
                if (timedView[0] != null) {
                    timedView[0].stopClock();
                }
            });
        }
    }

    // =========================================================
    // Extreme shop integration and regression tests
    // =========================================================

    /** The shop must be visible and enabled only in Extreme. */
    @Test
    void shopIsVisibleOnlyInExtreme() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (Difficulty difficulty : Difficulty.values()) {
                createShopBoard(difficulty, () -> { });

                JButton shop = findButton("shop-button");

                assertEquals(
                        difficulty.hasCards(),
                        shop.isVisible(),
                        "Incorrect shop visibility for " + difficulty
                );

                assertEquals(
                        difficulty.hasCards(),
                        shop.isEnabled(),
                        "Incorrect shop availability for " + difficulty
                );
            }
        });
    }

    /** Every player's displayed balance must match the Model. */
    @Test
    void displaysActualCoinBalanceForEveryPlayer() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            createShopBoard(Difficulty.EXTREME, () -> { });

            for (var player : engine.state().players()) {
                JLabel balance = findLabel(
                        "coin-balance-" + player.index()
                );

                assertEquals(
                        engine.coinsOf(player) + " מטבעות",
                        balance.getText(),
                        "Incorrect balance for " + player.name()
                );
            }
        });
    }

    /** The original difficulty levels must not display coin balances. */
    @Test
    void originalLevelsDoNotDisplayCoinBalances() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (Difficulty difficulty : Difficulty.values()) {
                if (difficulty.hasCards()) {
                    continue;
                }

                createShopBoard(difficulty, () -> { });

                assertTrue(
                        findComponents(view, JLabel.class)
                                .stream()
                                .noneMatch(label ->
                                        label.getName() != null
                                        && label.getName()
                                                .startsWith("coin-balance-")),
                        "Unexpected coin balance in " + difficulty
                );
            }
        });
    }

    /** Opening the shop must not trigger unrelated board actions. */
    @Test
    void shopButtonInvokesOnlyShopAction() throws Exception {
        AtomicInteger shopCalls = new AtomicInteger();

        SwingUtilities.invokeAndWait(() -> {
            createShopBoard(
                    Difficulty.EXTREME,
                    shopCalls::incrementAndGet
            );

            findButton("shop-button").doClick(0);

            assertEquals(1, shopCalls.get());
            assertEquals(0, rollCalls);
            assertEquals(0, pieceClickCalls);
            assertEquals(0, exitCalls);
        });
    }

    /** The open shop must block rolling and repeated shop opening. */
    @Test
    void openShopBlocksDiceAndRepeatedShopOpening() throws Exception {
        AtomicInteger shopCalls = new AtomicInteger();

        SwingUtilities.invokeAndWait(() -> {
            createShopBoard(
                    Difficulty.EXTREME,
                    shopCalls::incrementAndGet
            );

            view.setShopOpen(true);

            assertFalse(findButton("shop-button").isEnabled());
            assertFalse(findButton("roll-button").isEnabled());
            assertFalse(view.canOpenShop());

            findButton("shop-button").doClick(0);
            findButton("roll-button").doClick(0);

            assertEquals(0, shopCalls.get());
            assertEquals(0, rollCalls);

            view.setShopOpen(false);

            assertTrue(findButton("shop-button").isEnabled());
            assertTrue(findButton("roll-button").isEnabled());
            assertTrue(view.canOpenShop());
        });
    }

    /** The shop must remain unavailable during dice animation. */
    @Test
    void shopIsBlockedDuringDiceAnimation() throws Exception {
        AtomicInteger shopCalls = new AtomicInteger();

        SwingUtilities.invokeAndWait(() -> {
            createShopBoard(
                    Difficulty.EXTREME,
                    shopCalls::incrementAndGet
            );

            findButton("roll-button").doClick(0);

            assertFalse(findButton("shop-button").isEnabled());
            assertFalse(view.canOpenShop());

            findButton("shop-button").doClick(0);

            assertEquals(0, shopCalls.get());
            assertEquals(0, rollCalls);
        });
    }

    /** A real purchase must update the displayed balance via the Observer. */
    @Test
    void successfulPurchaseRefreshesPlayerBalance() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            createShopBoard(Difficulty.EXTREME, () -> { });

            var player = engine.state().currentPlayer();

            int before = engine.coinsOf(player);

            assertEquals(
                    before + " מטבעות",
                    findLabel("coin-balance-" + player.index()).getText()
            );

            var snapshot = engine.cardShop();

            var result = engine.buyCard(
                    new ExtremeCardShop.PurchaseRequest(
                            snapshot.turnId(),
                            snapshot.playerIndex(),
                            ExtremeCard.SNAKE_IMMUNITY,
                            ExtremeCardShop.NO_TARGET.id()
                    )
            );

            assertTrue(result.successful(), result.message());

            int expected =
                    before - ExtremeCard.SNAKE_IMMUNITY.price();

            assertEquals(expected, engine.coinsOf(player));

            JLabel balance = findLabel(
                    "coin-balance-" + player.index()
            );

            assertEquals(
                    expected + " מטבעות",
                    balance.getText(),
                    "The displayed balance must refresh after purchase"
            );

            assertFalse(
                    findButton("shop-button").isEnabled(),
                    "A second purchase must not be available in the same turn"
            );
        });
    }

    /** A disposed board must never allow opening the shop. */
    @Test
    void disposedBoardCannotOpenShop() throws Exception {
        AtomicInteger shopCalls = new AtomicInteger();

        SwingUtilities.invokeAndWait(() -> {
            createShopBoard(
                    Difficulty.EXTREME,
                    shopCalls::incrementAndGet
            );

            view.stopClock();

            assertFalse(view.canOpenShop());
            assertFalse(findButton("shop-button").isEnabled());

            findButton("shop-button").doClick(0);

            assertEquals(0, shopCalls.get());
        });
    }

    // =========================================================
    // Additional Extreme regression tests
    // =========================================================

    /** Active card effects must be displayed after a successful purchase. */
    @Test
    void successfulPurchaseDisplaysActiveCardEffect() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            createShopBoard(Difficulty.EXTREME, () -> { });

            var player = engine.state().currentPlayer();
            var snapshot = engine.cardShop();

            var result = engine.buyCard(
                    new ExtremeCardShop.PurchaseRequest(
                            snapshot.turnId(),
                            snapshot.playerIndex(),
                            ExtremeCard.SNAKE_IMMUNITY,
                            ExtremeCardShop.NO_TARGET.id()
                    )
            );

            assertTrue(result.successful(), result.message());

            assertTrue(
                    engine.cardsOn(player)
                            .contains(ExtremeCard.SNAKE_IMMUNITY)
            );

            JLabel effects = findLabel(
                    "active-cards-" + player.index()
            );

            assertTrue(effects.getText().contains(ExtremeCard.SNAKE_IMMUNITY.displayName()));
            assertNull(effects.getToolTipText(), "The active card must be readable without hovering");
        });
    }

    /** Multiple effects remain visible at the minimum window size, without tooltips. */
    @Test
    void severalActiveCardsShowTheirNamesWithoutClipping() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            disposeBoard();
            engine = new GameEngine(Difficulty.EXTREME,
                    List.of("דור", "גל", "עומר", "דיאנה"),
                    java.util.Arrays.asList(PlayerColor.values()));
            var effects = java.util.EnumSet.of(ExtremeCard.SHIELD, ExtremeCard.DICE_LOCK,
                    ExtremeCard.MANDATORY_QUESTION, ExtremeCard.DOUBLE_REWARD,
                    ExtremeCard.CONDITIONAL_REROLL, ExtremeCard.SNAKE_IMMUNITY);
            view = new GameBoardView(elapsedSeconds::get, () -> {}, id -> {}, () -> {},
                    GameSounds.silent(), () -> {}, engine::coinsOf,
                    player -> player.index() == 0 ? effects : java.util.Set.of());
            view.applyComponentOrientation(java.awt.ComponentOrientation.RIGHT_TO_LEFT);
            view.setSize(984, 681);
            view.onStateChanged(engine.state());
            layoutTree(view);
            layoutTree(view);
            JLabel label = findLabel("active-cards-0");
            for (ExtremeCard card : effects) {
                assertTrue(label.getText().contains(card.displayName()), card.displayName());
            }
            assertNull(label.getToolTipText());
            assertTrue(label.getHeight() >= label.getPreferredSize().height,
                    "All card names must fit vertically");
            assertTrue(label.getWidth() >= label.getPreferredSize().width,
                    "All card names must fit horizontally");
            var players = findComponents(view, javax.swing.JPanel.class).stream()
                    .filter(panel -> "board-players-list".equals(panel.getName())).findFirst().orElseThrow();
            var lastBalance = findLabel("coin-balance-3");
            assertTrue(new java.awt.Rectangle(0, 0, players.getWidth(), players.getHeight())
                    .contains(SwingUtilities.convertRectangle(lastBalance.getParent(), lastBalance.getBounds(), players)),
                    "The scrollable player section must contain the last player too");
            assertTrue(new java.awt.Rectangle(0, 0, players.getWidth(), players.getHeight())
                    .contains(SwingUtilities.convertRectangle(label.getParent(), label.getBounds(), players)),
                    "The player list must contain the entire effect label");
            assertTrue(findComponents(view, JLabel.class).stream()
                    .noneMatch(l -> "active-cards-1".equals(l.getName())));
            effects.clear();
            view.onStateChanged(engine.state());
            assertTrue(findComponents(view, JLabel.class).stream()
                    .noneMatch(l -> "active-cards-0".equals(l.getName())));
        });
    }

    private static void layoutTree(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container nested) layoutTree(nested);
        }
    }

    /** A rejected repeated purchase must not change the displayed balance. */
    @Test
    void rejectedPurchaseDoesNotChangeDisplayedBalance() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            createShopBoard(Difficulty.EXTREME, () -> { });

            var player = engine.state().currentPlayer();
            var snapshot = engine.cardShop();

            var request = new ExtremeCardShop.PurchaseRequest(
                    snapshot.turnId(),
                    snapshot.playerIndex(),
                    ExtremeCard.SNAKE_IMMUNITY,
                    ExtremeCardShop.NO_TARGET.id()
            );

            assertTrue(engine.buyCard(request).successful());

            int balanceAfterPurchase = engine.coinsOf(player);

            var repeatedPurchase = engine.buyCard(request);

            assertFalse(repeatedPurchase.successful());

            assertEquals(
                    balanceAfterPurchase,
                    engine.coinsOf(player)
            );

            assertEquals(
                    balanceAfterPurchase + " מטבעות",
                    findLabel(
                            "coin-balance-" + player.index()
                    ).getText()
            );
        });
    }

    /** A new game must display its own initial balances and shop state. */
    @Test
    void newExtremeGameResetsShopAndBalances() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            createShopBoard(Difficulty.EXTREME, () -> { });

            var player = engine.state().currentPlayer();
            int initialBalance = engine.coinsOf(player);

            var snapshot = engine.cardShop();

            var result = engine.buyCard(
                    new ExtremeCardShop.PurchaseRequest(
                            snapshot.turnId(),
                            snapshot.playerIndex(),
                            ExtremeCard.SNAKE_IMMUNITY,
                            ExtremeCardShop.NO_TARGET.id()
                    )
            );

            assertTrue(result.successful(), result.message());
            assertTrue(engine.coinsOf(player) < initialBalance);
            assertFalse(findButton("shop-button").isEnabled());

            createShopBoard(Difficulty.EXTREME, () -> { });

            var newPlayer = engine.state().currentPlayer();

            assertEquals(
                    initialBalance,
                    engine.coinsOf(newPlayer)
            );

            assertEquals(
                    initialBalance + " מטבעות",
                    findLabel(
                            "coin-balance-" + newPlayer.index()
                    ).getText()
            );

            assertTrue(findButton("shop-button").isEnabled());
            assertTrue(engine.cardsOn(newPlayer).isEmpty());
        });
    }

    /** Extreme must display balances for every supported player count. */
    @Test
    void displaysCoinBalancesForTwoThreeAndFourPlayers()
            throws Exception {

        SwingUtilities.invokeAndWait(() -> {
            for (int count = 2; count <= 4; count++) {
                createShopBoard(
                        Difficulty.EXTREME,
                        () -> { },
                        count
                );

                long balanceLabels =
                        findComponents(view, JLabel.class)
                                .stream()
                                .filter(label ->
                                        label.getName() != null
                                        && label.getName()
                                                .startsWith("coin-balance-"))
                                .count();

                assertEquals(
                        count,
                        balanceLabels,
                        "Incorrect number of balances for " + count + " players"
                );

                for (var player : engine.state().players()) {
                    assertEquals(
                            engine.coinsOf(player) + " מטבעות",
                            findLabel(
                                    "coin-balance-" + player.index()
                            ).getText()
                    );
                }
            }
        });
    }

    // =========================================================
    // Test helpers
    // =========================================================

    /** Creates a board with real Extreme shop data providers. */
    private void createShopBoard(
            Difficulty difficulty,
            Runnable onShopOpen) {

        createShopBoard(difficulty, onShopOpen, 2);
    }

    /** Creates a board for the requested number of players. */
    private void createShopBoard(
            Difficulty difficulty,
            Runnable onShopOpen,
            int playerCount) {

        disposeBoard();

        PlayerColor[] colors = PlayerColor.values();

        List<String> names = List.of(
                "דור", "גל", "עומר", "דיאנה"
        ).subList(0, playerCount);

        List<PlayerColor> selectedColors = new ArrayList<>();

        for (int i = 0; i < playerCount; i++) {
            selectedColors.add(colors[i]);
        }

        engine = new GameEngine(
                difficulty,
                names,
                selectedColors
        );

        view = new GameBoardView(
                elapsedSeconds::get,
                () -> rollCalls++,
                pieceId -> pieceClickCalls++,
                () -> exitCalls++,
                GameSounds.silent(),
                onShopOpen,
                engine::coinsOf,
                engine::cardsOn
        );

        engine.addListener(view);
        view.onStateChanged(engine.state());
    }

    /** Removes the observer and stops timers before replacing a board. */
    private void disposeBoard() {
        if (view != null) {
            if (engine != null) {
                engine.removeListener(view);
            }

            view.stopClock();
            view = null;
        }
    }

    /** Verify that a player name and finish counter appear in the same row. */
    private void assertPlayerRow(
            String playerName,
            String expectedProgress) {

        JLabel nameLabel = findComponents(view, JLabel.class)
                .stream()
                .filter(label -> playerName.equals(label.getText()))
                .findFirst()
                .orElseThrow(() ->
                        new AssertionError(
                                "Player not displayed: " + playerName
                        ));

        Container playerRow = nameLabel.getParent();

        assertNotNull(
                nameLabel.getIcon(),
                "Player color icon is missing: " + playerName
        );

        assertTrue(
                findComponents(playerRow, JLabel.class)
                        .stream()
                        .anyMatch(label ->
                                expectedProgress.equals(label.getText())),
                "Incorrect finish counter for player: " + playerName
        );
    }

    private List<String> labelTexts() {
        return findComponents(view, JLabel.class)
                .stream()
                .map(JLabel::getText)
                .toList();
    }

    private JButton findButton(String name) {
        List<JButton> matches =
                findComponents(view, JButton.class)
                        .stream()
                        .filter(button -> name.equals(button.getName()))
                        .toList();

        assertEquals(
                1,
                matches.size(),
                "צריך להימצא כפתור אחד עם המזהה " + name
        );

        return matches.get(0);
    }

    private JLabel findLabel(String name) {
        List<JLabel> matches =
                findComponents(view, JLabel.class)
                        .stream()
                        .filter(label -> name.equals(label.getName()))
                        .toList();

        assertEquals(
                1,
                matches.size(),
                "צריך להימצא Label אחד עם המזהה " + name
        );

        return matches.get(0);
    }

    /** Polls on the EDT until the animated roll reaches the Controller. */
    private void awaitRollCalls(int expected) throws Exception {
        long deadline = System.currentTimeMillis() + 5000;
        int[] current = new int[1];

        do {
            SwingUtilities.invokeAndWait(() -> current[0] = rollCalls);

            if (current[0] >= expected) {
                return;
            }

            Thread.sleep(20);
        } while (System.currentTimeMillis() < deadline);

        fail("ההטלה לא נשלחה בתוך חמש שניות");
    }

    private <T extends Component> List<T> findComponents(
            Container container,
            Class<T> type) {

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
