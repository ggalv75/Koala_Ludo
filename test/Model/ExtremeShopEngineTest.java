package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * The shop and the rewards inside a running game (Koala-Extreme-Final, p. 3, 4 and 5): the engine asks
 * the shop, reports every achievement once and publishes a purchase after it was paid for.
 * Owner: Gal (Extreme).
 */
class ExtremeShopEngineTest {

    private static final int GAL = 0;
    private static final int DOR = 1;

    @Test
    @DisplayName("P. 3: the base exit is paid for and then published, and the player rolls as usual")
    void baseExitThroughTheEngine() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 3, 2);
        GameState state = engine.state();
        List<String> events = new ArrayList<>();
        engine.addListener(new GameListener() {
            @Override
            public void onPieceMoved(Move move) { events.add("piece " + move.pieceId() + ", coins " + coins(engine, GAL)); }
            @Override
            public void onStateChanged(GameState changed) { events.add("refresh"); }
        });

        assertTrue(buy(engine, ExtremeCard.BASE_EXIT, "piece:2").successful());

        assertEquals(List.of("piece 2, coins 50", "refresh"), events);
        assertEquals(0, state.piece(2).step());
        assertEquals(CardWindow.CLOSED, state.cardWindow());
        engine.rollDice();                          // 3
        assertTrue(engine.movePiece(2));
        assertEquals(3, state.piece(2).step());
        assertEquals(DOR, state.currentPlayerIndex(), "The card earns no extra throw");
    }

    @Test
    @DisplayName("A rejected purchase changes nothing and refreshes nothing")
    void rejectedPurchase() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2);
        Position start = red(0);
        ExtremeTestSupport.put(engine, DOR, 0, start);
        ExtremeTestSupport.put(engine, DOR, 1, start);
        engine.addListener(new GameListener() {
            @Override
            public void onStateChanged(GameState changed) { fail("Nothing changed"); }
        });
        assertFalse(buy(engine, ExtremeCard.BASE_EXIT, "piece:0").successful());
        assertEquals(100, coins(engine, GAL));
        assertEquals(CardWindow.BEFORE_FIRST_THROW, engine.state().cardWindow());
    }

    @Test
    @DisplayName("Snake immunity is sold by the shop: 20 coins, and the snake does not work")
    void snakeImmunityThroughTheShop() {
        Board board = ExtremeTestSupport.plainBoard(new Jump(red(28), red(22), Jump.Kind.SNAKE, 6));
        GameEngine engine = ExtremeTestSupport.engine(board, 2, 1, 2);
        engine.state().piece(0).moveTo(27);
        assertTrue(buy(engine, ExtremeCard.SNAKE_IMMUNITY, "none").successful());
        engine.rollDice();
        engine.movePiece(0);
        assertEquals(28, engine.state().piece(0).step());
        assertEquals(80, coins(engine, GAL));
    }

    @Test
    @DisplayName("P. 4: 30 coins for the captures of one move, and again for a capture in the extra throw")
    void captureIsRewardedOncePerMove() {
        Board board = ExtremeTestSupport.plainBoard(new Jump(red(20), red(28), Jump.Kind.LADDER, 8));
        GameEngine engine = ExtremeTestSupport.engine(board, 4, 6, 2, 3, 2);
        engine.state().piece(0).moveTo(14);
        ExtremeTestSupport.put(engine, 1, 0, red(20));
        ExtremeTestSupport.put(engine, 2, 0, red(28));
        ExtremeTestSupport.put(engine, 3, 0, red(31));
        engine.rollDice();                          // 6
        engine.movePiece(0);                        // captures on 20 and on 28
        assertEquals(130, coins(engine, GAL));
        engine.rollDice();                          // 3
        engine.movePiece(0);                        // captures on 31
        assertEquals(160, coins(engine, GAL));
        assertEquals(100, coins(engine, DOR), "No coins move between players");
    }

    @Test
    @DisplayName("P. 4: 50 coins for a piece that reaches the finish, none for entering the home path")
    void finishIsRewarded() {
        Board board = ExtremeTestSupport.plainBoard();
        GameEngine engine = ExtremeTestSupport.engine(board, 2, 6, 2, 3, 2);
        engine.state().piece(0).moveTo(board.homePathStart() - 6);
        engine.state().piece(1).moveTo(board.finishStep() - 3);
        engine.rollDice();                          // 6
        engine.movePiece(0);
        assertEquals(100, coins(engine, GAL));
        engine.rollDice();                          // 3
        engine.movePiece(1);
        assertEquals(150, coins(engine, GAL));
    }

    @Test
    @DisplayName("Acceptance, p. 6: double reward and a correct hard answer, 100 to 185; a wrong answer pays nothing")
    void answersAreRewarded() throws IOException {
        QuestionRepository questions = QuestionRepository.fromResources();
        for (boolean correct : List.of(true, false)) {
            GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 3, 2);
            engine.configureQuestions(new QuestionService(questions),
                    square -> red(23).equals(square) ? Optional.of(QuestionLevel.HARD) : Optional.empty());
            List<Integer> balanceWhenPublished = new ArrayList<>();
            engine.addListener(new GameListener() {
                @Override
                public void onQuestionAnswered(QuestionService.AnswerResult result, int pieceId) {
                    balanceWhenPublished.add(coins(engine, GAL));
                }
            });
            engine.state().piece(0).moveTo(20);
            assertTrue(buy(engine, ExtremeCard.DOUBLE_REWARD, "none").successful());
            engine.rollDice();
            engine.movePiece(0);
            ExtremeTestSupport.answer(engine, questions, correct);
            assertEquals(correct ? 185 : 85, coins(engine, GAL));
            assertEquals(List.of(correct ? 185 : 85), balanceWhenPublished, "Listeners see the new balance");
        }
    }

    @Test
    @DisplayName("The board can mark which cards affect each player, now or in the next turn")
    void activeCardsOfEachPlayer() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 3, 2, 3);
        GameState state = engine.state();
        Player gal = state.players().get(GAL);
        Player dor = state.players().get(DOR);
        assertEquals(Set.of(), engine.cardsOn(gal));

        for (ExtremeCard card : List.of(ExtremeCard.DOUBLE_REWARD, ExtremeCard.CONDITIONAL_REROLL,
                ExtremeCard.SNAKE_IMMUNITY)) {
            GameEngine other = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2);
            assertTrue(buy(other, card, "none").successful());
            assertEquals(Set.of(card), other.cardsOn(other.state().players().get(GAL)));
            assertEquals(Set.of(), other.cardsOn(other.state().players().get(DOR)));
        }

        state.cardTurn().addShield(0);
        state.cardTurn().addOwedQuestion(DOR);
        assertTrue(buy(engine, ExtremeCard.DICE_LOCK, "player:1").successful());
        assertEquals(Set.of(ExtremeCard.SHIELD), engine.cardsOn(gal));
        assertEquals(Set.of(ExtremeCard.DICE_LOCK, ExtremeCard.MANDATORY_QUESTION), engine.cardsOn(dor));
        engine.rollDice();                          // Gal: no move
        assertEquals(Set.of(ExtremeCard.DICE_LOCK, ExtremeCard.MANDATORY_QUESTION), engine.cardsOn(dor));
        engine.rollDice();                          // Dor: no move
        assertEquals(Set.of(), engine.cardsOn(gal));
        assertEquals(Set.of(), engine.cardsOn(dor));
    }

    @Test
    @DisplayName("P. 6: a new game starts from 100 coins")
    void newGameStartsAgain() {
        GameEngine first = ExtremeTestSupport.engine(Difficulty.EXTREME, 2);
        assertTrue(buy(first, ExtremeCard.CONDITIONAL_REROLL, "none").successful());
        assertEquals(70, coins(first, GAL));
        GameEngine second = ExtremeTestSupport.engine(Difficulty.EXTREME, 2);
        assertEquals(100, coins(second, GAL));
        assertTrue(buy(second, ExtremeCard.CONDITIONAL_REROLL, "none").successful());
    }

    @ParameterizedTest
    @DisplayName("Regression, p. 6: the original levels sell nothing and pay nothing")
    @EnumSource(value = Difficulty.class, names = "EXTREME", mode = EnumSource.Mode.EXCLUDE)
    void originalLevelsHaveNoShop(Difficulty difficulty) {
        Integer[] dice = difficulty.multiplierDie() == MultiplierDie.NONE ? new Integer[] {3} : new Integer[] {3, 2};
        GameEngine engine = ExtremeTestSupport.engine(difficulty, 2, dice);
        for (ExtremeCard card : ExtremeCard.values()) {
            assertFalse(buy(engine, card, "none").successful());
        }
        engine.state().piece(0).moveTo(engine.state().board().finishStep() - 3);
        engine.rollDice();
        engine.movePiece(0);
        assertEquals(100, coins(engine, GAL), "The finish pays nothing");
        assertEquals(0, engine.cardShop().balance());
    }

    private static ExtremeCardShop.PurchaseResult buy(GameEngine engine, ExtremeCard card, String target) {
        ExtremeCardShop.Snapshot shop = engine.cardShop();
        return engine.buyCard(new ExtremeCardShop.PurchaseRequest(shop.turnId(), shop.playerIndex(), card, target));
    }

    private static int coins(GameEngine engine, int player) {
        return engine.coinsOf(engine.state().players().get(player));
    }

    private static Position red(int step) {
        return new HardBoardLayout().routes().get(PlayerColor.RED).get(step);
    }
}
