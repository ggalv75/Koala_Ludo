package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Ids of the monetary events, as the engine numbers turns, moves and landings (Koala-Extreme-Final,
 * p. 4 and 5), checked together with the balances of {@link ExtremeEconomy}. Owner: Gal (Extreme).
 */
class EventIdsTest {

    private static final int GAL = 0;
    private static final int CAPTURE_REWARD = 30;

    @Test
    @DisplayName("P. 5: a double click on a card charges once, and the next turn may buy again")
    void doubleClickChargesOnce() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 3, 2, 3, 2);
        EventIds ids = engine.state().eventIds();
        ExtremeEconomy economy = new ExtremeEconomy(2);

        assertTrue(economy.tryPurchase(GAL, ExtremeCard.CONDITIONAL_REROLL, ids.purchase()));
        assertFalse(economy.tryPurchase(GAL, ExtremeCard.CONDITIONAL_REROLL, ids.purchase()));
        assertEquals(70, economy.balanceOf(GAL));

        engine.rollDice();                          // Gal: no move
        engine.rollDice();                          // Dor: no move
        assertEquals(GAL, engine.state().currentPlayerIndex());
        assertTrue(economy.tryPurchase(GAL, ExtremeCard.CONDITIONAL_REROLL, ids.purchase()));
        assertEquals(40, economy.balanceOf(GAL));
    }

    @Test
    @DisplayName("P. 3: the purchase id stays the same for the whole turn, also in an extra throw")
    void purchaseIdCoversTheWholeTurn() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 6, 2, 4, 2);
        EventIds ids = engine.state().eventIds();
        String first = ids.purchase();
        engine.rollDice();                          // 6
        assertEquals(first, ids.purchase());
        engine.movePiece(0);
        engine.rollDice();                          // 4, the extra throw
        assertEquals(first, ids.purchase());
        engine.movePiece(0);
        assertEquals(1, engine.state().currentPlayerIndex());
        assertNotEquals(first, ids.purchase());
    }

    @Test
    @DisplayName("Example, p. 4: 100, a card for 45, two captures in one move and one in the extra throw give 115")
    void exampleOfTheSpecification() {
        Position ladderStart = red(20);
        Position ladderEnd = red(28);
        Board board = ExtremeTestSupport.plainBoard(new Jump(ladderStart, ladderEnd, Jump.Kind.LADDER, 8));
        GameEngine engine = ExtremeTestSupport.engine(board, 4, 6, 2, 3, 2);
        GameState state = engine.state();
        ExtremeEconomy economy = new ExtremeEconomy(4);
        List<Integer> balances = new ArrayList<>();
        engine.addListener(new GameListener() {
            @Override
            public void onPieceInteraction(PieceInteractionEvent event) {
                if (event.capture() == null) return;
                economy.credit(GAL, CAPTURE_REWARD, state.eventIds().capture(GAL));
                balances.add(economy.balanceOf(GAL));
            }
        });
        state.piece(0).moveTo(13);
        ExtremeTestSupport.put(engine, 1, 0, ladderStart);
        ExtremeTestSupport.put(engine, 2, 0, ladderEnd);
        ExtremeTestSupport.put(engine, 3, 0, red(31));

        engine.rollDice();                          // 6 x (2 - 1)
        assertTrue(CardTurnRules.extendMove(state, 0, 1));
        assertTrue(economy.tryPurchase(GAL, ExtremeCard.EXACT_MOVE, state.eventIds().purchase()));
        CardTurnRules.recordCardBought(state);
        assertTrue(engine.movePiece(0));            // 13 + 6 + 1 = 20, ladder to 28
        engine.rollDice();                          // 3 x (2 - 1)
        assertTrue(engine.movePiece(0));            // 31

        assertEquals(List.of(85, 85, 115), balances);
    }

    @Test
    @DisplayName("P. 5: two players who capture in the same move are two events")
    void captureIdBelongsToOnePlayer() {
        EventIds ids = new EventIds();
        ids.startMove();
        assertNotEquals(ids.capture(0), ids.capture(1));
        assertEquals(ids.capture(0), ids.capture(0));
    }

    @Test
    @DisplayName("P. 5 and 6: a question, a surprise and the same question again are three separate events")
    void returningToTheSameQuestionIsANewEvent() throws IOException {
        QuestionRepository questions = QuestionRepository.fromResources();
        Board board = ExtremeTestSupport.boardWithSurpriseAt(red(22));
        GameEngine engine = ExtremeTestSupport.engine(board, 2, new Dice(new TestSupport.ScriptedRandom(1, 2)),
                new SurpriseSelector(new TestSupport.ScriptedRandom(31, 61))); // three steps back, then a lost turn
        engine.configureQuestions(new QuestionService(questions),
                square -> red(19).equals(square) ? Optional.of(QuestionLevel.HARD) : Optional.empty());
        GameState state = engine.state();
        List<String> events = new ArrayList<>();
        engine.addListener(new GameListener() {
            @Override
            public void onQuestionAnswered(QuestionService.AnswerResult result, int pieceId) {
                events.add(state.eventIds().answer());
            }
        });
        state.piece(0).moveTo(18);
        engine.rollDice();
        engine.movePiece(0);                        // 19, hard question

        answerCorrectly(engine, questions);         // 22, surprise, back to 19
        assertEquals(19, state.piece(0).step());
        assertEquals(GameState.Phase.WAITING_FOR_QUESTION_ANSWER, state.phase());
        answerCorrectly(engine, questions);         // 22 again, the lost turn ends the move

        assertEquals(2, events.size());
        assertNotEquals(events.get(0), events.get(1));
    }

    @Test
    @DisplayName("P. 4: the surprise strategy sees the id of its own landing, and the next surprise has another")
    void surpriseIdBelongsToItsLanding() {
        EventIds ids = new EventIds();
        ids.startLanding();
        String first = ids.surprise();
        assertEquals(first, ids.surprise());
        assertNotEquals(first, ids.answer());
        ids.startLanding();
        assertNotEquals(first, ids.surprise());
    }

    @Test
    @DisplayName("P. 4: every piece earns the finish reward once")
    void finishIdBelongsToThePiece() {
        EventIds ids = new EventIds();
        String first = ids.finish(0);
        ids.startTurn();
        ids.startMove();
        ids.startLanding();
        assertEquals(first, ids.finish(0));
        assertNotEquals(first, ids.finish(1));
    }

    private static Position red(int step) {
        return new HardBoardLayout().routes().get(PlayerColor.RED).get(step);
    }

    private static void answerCorrectly(GameEngine engine, QuestionRepository questions) {
        int id = engine.state().activeQuestion().orElseThrow().id();
        int choice = 0;
        while (!questions.isCorrect(id, choice)) choice++;
        assertTrue(engine.submitQuestionAnswer(choice).isPresent());
    }
}
