package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The order of events of the Extreme card "mandatory question" (Koala-Extreme-Final, p. 3, 5 and 6).
 * Choosing the rival and buying the card belong to the card itself. Gal is the target in every test.
 * Owner: Gal (Extreme).
 */
class MandatoryQuestionTest {

    private static final int GAL = 0;
    private static final int DOR = 1;

    private QuestionRepository questions;
    private final List<QuestionLevel> asked = new ArrayList<>();

    @BeforeEach
    void loadQuestions() throws IOException { questions = QuestionRepository.fromResources(); }

    @Test
    @DisplayName("P. 3: a regular square asks a medium question; the answer moves two steps, once")
    void regularSquareAsksOneMediumQuestion() {
        for (boolean correct : List.of(true, false)) {
            asked.clear();
            GameEngine engine = engine(ExtremeTestSupport.plainBoard(), null, 3, 2);
            GameState state = engine.state();
            state.piece(0).moveTo(20);
            engine.rollDice();
            engine.movePiece(0);

            assertEquals(List.of(QuestionLevel.MEDIUM), asked);
            assertEquals(GAL, state.currentPlayerIndex(), "The turn waits for the answer");
            assertFalse(state.cardTurn().owesQuestion(GAL), "Removed before the answer moves the piece");
            ExtremeTestSupport.answer(engine, questions, correct);

            assertEquals(correct ? 25 : 21, state.piece(0).step());
            assertEquals(1, asked.size());
            assertEquals(DOR, state.currentPlayerIndex());
        }
    }

    @Test
    @DisplayName("Acceptance, p. 6: on an easy question square only the easy question is asked")
    void questionOnTheSquareSettlesTheCard() {
        GameEngine engine = engine(ExtremeTestSupport.plainBoard(), red(23), 3, 2);
        GameState state = engine.state();
        state.piece(0).moveTo(20);
        engine.rollDice();
        engine.movePiece(0);
        assertEquals(List.of(QuestionLevel.EASY), asked);
        ExtremeTestSupport.answer(engine, questions, true);
        assertEquals(24, state.piece(0).step());
        assertEquals(1, asked.size());
        assertEquals(DOR, state.currentPlayerIndex());
    }

    @Test
    @DisplayName("P. 5: the square is resolved first, and the question moves the piece from its last place")
    void questionComesAfterTheChain() {
        Board board = ExtremeTestSupport.plainBoard(new Jump(red(22), red(28), Jump.Kind.LADDER, 6));
        GameEngine engine = engine(board, null, 2, 2);
        engine.state().piece(0).moveTo(20);
        engine.rollDice();
        engine.movePiece(0);
        assertEquals(28, engine.state().piece(0).step());
        assertEquals(List.of(QuestionLevel.MEDIUM), asked);
        ExtremeTestSupport.answer(engine, questions, true);
        assertEquals(30, engine.state().piece(0).step());
    }
    @Test
    @DisplayName("A question bought through the shop is asked on the rival's next shared-track landing")
    void shopPurchaseTriggersMandatoryQuestionForTheRival() throws IOException {
        GameEngine engine = ExtremeTestSupport.engine(
                ExtremeTestSupport.plainBoard(), 2, 3, 2, 3, 2);
        GameState state = engine.state();
        Piece dorPiece = state.piecesOf(state.players().get(DOR)).get(0);
        dorPiece.moveTo(20);

        engine.configureQuestions(
                new QuestionService(questions),
                square -> Optional.empty());

        List<QuestionLevel> asked = new ArrayList<>();
        engine.addListener(new GameListener() {
            @Override
            public void onQuestionRequested(Question question, int pieceId) {
                asked.add(question.level());
            }
        });

        ExtremeCardShop.Snapshot shop = engine.cardShop();
        ExtremeCardShop.Offer offer = shop.offers().stream()
                .filter(item -> item.card() == ExtremeCard.MANDATORY_QUESTION)
                .findFirst()
                .orElseThrow();

        assertTrue(offer.available(), offer.reason());

        ExtremeCardShop.PurchaseResult result = engine.buyCard(
                new ExtremeCardShop.PurchaseRequest(
                        shop.turnId(), shop.playerIndex(),
                        ExtremeCard.MANDATORY_QUESTION, "player:" + DOR));

        assertTrue(result.successful(), result.message());
        assertEquals(60, engine.coinsOf(state.players().get(GAL)));
        assertTrue(state.cardTurn().owesQuestion(DOR));

        engine.rollDice(); // Gal has no movable pieces; the turn passes.
        assertEquals(DOR, state.currentPlayerIndex());

        engine.rollDice();
        assertTrue(engine.movePiece(dorPiece.id()));

        assertEquals(List.of(QuestionLevel.MEDIUM), asked);
        assertFalse(state.cardTurn().owesQuestion(DOR));
        assertEquals(DOR, state.currentPlayerIndex());

        ExtremeTestSupport.answer(engine, questions, true);

        assertEquals(25, dorPiece.step());
        assertEquals(135, engine.coinsOf(state.players().get(DOR)));
        assertEquals(GAL, state.currentPlayerIndex());
    }
    @Test
    @DisplayName("Mandatory Question and Double Reward combine on the rival's turn")
    void mandatoryQuestionUsesDoubleRewardWhenTargetBuysIt() throws IOException {
        GameEngine engine = ExtremeTestSupport.engine(
                ExtremeTestSupport.plainBoard(), 2, 3, 2, 3, 2);
        GameState state = engine.state();

        Piece dorPiece = state.piecesOf(state.players().get(DOR)).get(0);
        dorPiece.moveTo(20);

        engine.configureQuestions(
                new QuestionService(questions),
                square -> Optional.empty());

        List<QuestionLevel> asked = new ArrayList<>();
        engine.addListener(new GameListener() {
            @Override
            public void onQuestionRequested(Question question, int pieceId) {
                asked.add(question.level());
            }
        });

        ExtremeCardShop.Snapshot galShop = engine.cardShop();
        ExtremeCardShop.PurchaseResult mandatoryPurchase = engine.buyCard(
                new ExtremeCardShop.PurchaseRequest(
                        galShop.turnId(),
                        galShop.playerIndex(),
                        ExtremeCard.MANDATORY_QUESTION,
                        "player:" + DOR));

        assertTrue(mandatoryPurchase.successful(), mandatoryPurchase.message());
        assertEquals(60, engine.coinsOf(state.players().get(GAL)));
        assertTrue(state.cardTurn().owesQuestion(DOR));

        engine.rollDice(); // Gal has no movable pieces; the turn passes to Dor.
        assertEquals(DOR, state.currentPlayerIndex());
        assertTrue(state.cardTurn().owesQuestion(DOR));

        ExtremeCardShop.Snapshot dorShop = engine.cardShop();
        ExtremeCardShop.PurchaseResult doubleRewardPurchase = engine.buyCard(
                new ExtremeCardShop.PurchaseRequest(
                        dorShop.turnId(),
                        dorShop.playerIndex(),
                        ExtremeCard.DOUBLE_REWARD,
                        ExtremeCardShop.NO_TARGET.id()));

        assertTrue(doubleRewardPurchase.successful(), doubleRewardPurchase.message());
        assertEquals(85, engine.coinsOf(state.players().get(DOR)));

        engine.rollDice();
        assertTrue(engine.movePiece(dorPiece.id()));

        assertEquals(List.of(QuestionLevel.MEDIUM), asked);
        assertFalse(state.cardTurn().owesQuestion(DOR));

        ExtremeTestSupport.answer(engine, questions, true);

        assertEquals(25, dorPiece.step());
        assertEquals(155, engine.coinsOf(state.players().get(DOR)));
        assertEquals(60, engine.coinsOf(state.players().get(GAL)));
        assertEquals(GAL, state.currentPlayerIndex());
    }
    @Test
    @DisplayName("P. 5: a question later in the chain settles the card too")
    void questionLaterInTheChainSettlesTheCard() {
        Board board = ExtremeTestSupport.boardWithSurpriseAt(red(23));
        GameEngine engine = engine(board, red(20), new SurpriseSelector(new TestSupport.ScriptedRandom(57)), 2, 2);
        engine.state().piece(0).moveTo(21);
        engine.rollDice();
        engine.movePiece(0);                        // surprise on 23, three steps back to the question
        assertEquals(List.of(QuestionLevel.EASY), asked);
        ExtremeTestSupport.answer(engine, questions, true);
        assertEquals(21, engine.state().piece(0).step());
        assertEquals(1, asked.size());
        assertEquals(DOR, engine.state().currentPlayerIndex());
    }

    @Test
    @DisplayName("P. 5: dropped when the chain returned the piece to the castle")
    void droppedInTheCastle() {
        Board board = ExtremeTestSupport.boardWithSurpriseAt(red(23));
        GameEngine engine = engine(board, null, new SurpriseSelector(new TestSupport.ScriptedRandom(82)), 3, 2);
        engine.state().piece(0).moveTo(20);
        engine.rollDice();
        engine.movePiece(0);
        assertTrue(engine.state().piece(0).isInCastle());
        assertTrue(asked.isEmpty());
        assertEquals(DOR, engine.state().currentPlayerIndex());
    }

    @Test
    @DisplayName("P. 3: a landing on the home path does not count, so the card waits for the extra throw")
    void homePathDoesNotCount() {
        Board board = ExtremeTestSupport.plainBoard();
        GameEngine engine = engine(board, null, 6, 2, 3, 2);
        GameState state = engine.state();
        state.piece(0).moveTo(board.homePathStart() - 6);
        state.piece(1).moveTo(20);
        engine.rollDice();                          // 6
        engine.movePiece(0);                        // to the home path
        assertTrue(asked.isEmpty());
        assertTrue(state.cardTurn().owesQuestion(GAL));
        engine.rollDice();                          // 3
        engine.movePiece(1);
        assertEquals(List.of(QuestionLevel.MEDIUM), asked);
    }

    @Test
    @DisplayName("P. 5: unused, it ends with the target's turn, played or lost")
    void endsWithTheTurnOfTheTarget() {
        GameEngine played = engine(ExtremeTestSupport.plainBoard(), null, 3, 2);
        played.rollDice();                          // no move
        assertFalse(played.state().cardTurn().owesQuestion(GAL));

        GameEngine lost = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 3, 2);
        GameState state = lost.state();
        Player dor = state.players().get(DOR);
        state.cardTurn().addOwedQuestion(DOR);
        TurnManager.loseNextTurn(state, dor);
        assertTrue(state.cardTurn().owesQuestion(DOR));
        lost.rollDice();                            // Gal: no move; Dor is skipped
        assertEquals(GAL, state.currentPlayerIndex());
        assertFalse(state.cardTurn().owesQuestion(DOR));
    }

    private GameEngine engine(Board board, Position easyQuestion, Integer... dice) {
        return engine(board, easyQuestion, new SurpriseSelector(), dice);
    }

    /** Gal owes a question from the start of the turn. */
    private GameEngine engine(Board board, Position easyQuestion, SurpriseSelector surprises, Integer... dice) {
        GameEngine engine = ExtremeTestSupport.engine(board, 2,
                new Dice(new TestSupport.ScriptedRandom(dice)), surprises);
        engine.configureQuestions(new QuestionService(questions),
                square -> square.equals(easyQuestion) ? Optional.of(QuestionLevel.EASY) : Optional.empty());
        engine.addListener(new GameListener() {
            @Override
            public void onQuestionRequested(Question question, int pieceId) { asked.add(question.level()); }
        });
        engine.state().cardTurn().addOwedQuestion(GAL);
        return engine;
    }

    private static Position red(int step) {
        return new HardBoardLayout().routes().get(PlayerColor.RED).get(step);
    }
}
