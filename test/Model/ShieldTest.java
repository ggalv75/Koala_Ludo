package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The engine side of the Extreme card "shield" (Koala-Extreme-Final, p. 2, 3 and 5): no movement may
 * land where it would have to capture the piece, until the owner's next turn. Choosing the piece and
 * buying the card belong to the card itself. Owner: Gal (Extreme).
 */
class ShieldTest {

    private static final int GAL = 0;
    private static final int DOR = 1;

    @Test
    @DisplayName("A landing on the shield is not offered; another piece can move and the square can be passed")
    void landingIsNotLegalButPassingIs() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 3, 2);
        GameState state = engine.state();
        state.piece(0).moveTo(20);
        state.piece(1).moveTo(21);
        shieldAt(engine, 23);
        engine.rollDice();                          // 3: 20 to 23, 21 to 24
        assertEquals(List.of(new Move(1, 21, 24, false, false)), state.legalMoves());
        assertFalse(CardTurnRules.extendMove(state, 0, 1), "The exact move adds steps to a legal move only");
    }

    @Test
    @DisplayName("The exact move, a jump, an answer and a surprise do not land on the shield either")
    void everyMovementRespectsTheShield() throws IOException {
        GameEngine exact = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 3, 2);
        exact.state().piece(0).moveTo(20);
        shieldAt(exact, 24);
        exact.rollDice();
        assertFalse(CardTurnRules.extendMove(exact.state(), 0, 1));
        assertTrue(CardTurnRules.extendMove(exact.state(), 0, 2));

        Jump ladder = new Jump(red(22), red(28), Jump.Kind.LADDER, 6);
        GameEngine jump = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(ladder), 2, 2, 2);
        jump.state().piece(0).moveTo(20);
        Piece onTarget = shieldAt(jump, 28);
        jump.rollDice();
        jump.movePiece(0);
        assertEquals(22, jump.state().piece(0).step(), "P. 2: the piece stays on the entry");
        assertFalse(onTarget.isInCastle());

        GameEngine surprise = ExtremeTestSupport.engine(ExtremeTestSupport.boardWithSurpriseAt(red(22)), 2,
                new Dice(new TestSupport.ScriptedRandom(2, 2)),
                new SurpriseSelector(new TestSupport.ScriptedRandom(57))); // three steps back
        surprise.state().piece(0).moveTo(20);
        shieldAt(surprise, 19);
        surprise.rollDice();
        surprise.movePiece(0);
        // Extreme: forced backward movement stops at the furthest legal landing before the shield.
        assertEquals(20, surprise.state().piece(0).step());
        assertEquals(DOR, surprise.state().currentPlayerIndex());

        QuestionRepository questions = QuestionRepository.fromResources();
        GameEngine question = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 2, 2);
        question.configureQuestions(new QuestionService(questions),
                square -> red(22).equals(square) ? Optional.of(QuestionLevel.EASY) : Optional.empty());
        question.state().piece(0).moveTo(20);
        shieldAt(question, 23);
        question.rollDice();
        question.movePiece(0);
        ExtremeTestSupport.answer(question, questions, true);
        assertEquals(22, question.state().piece(0).step());
        assertEquals(DOR, question.state().currentPlayerIndex());
    }

    @Test
    @DisplayName("Without the shield the same landing captures")
    void sameLandingWithoutTheShieldCaptures() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 3, 2);
        engine.state().piece(0).moveTo(20);
        Piece rival = ExtremeTestSupport.put(engine, DOR, 0, red(23));
        engine.rollDice();
        engine.movePiece(0);
        assertTrue(rival.isInCastle());
    }

    @Test
    @DisplayName("P. 5: the shield lasts through the rival's turn and ends when the owner's turn comes")
    void shieldEndsAtTheOwnersNextTurn() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 3, 2, 3, 2);
        GameState state = engine.state();
        state.cardTurn().addShield(0);
        engine.rollDice();                          // Gal: no move
        assertEquals(DOR, state.currentPlayerIndex());
        assertTrue(state.isShielded(state.piece(0)));
        engine.rollDice();                          // Dor: no move
        assertEquals(GAL, state.currentPlayerIndex());
        assertFalse(state.isShielded(state.piece(0)));
    }

    @Test
    @DisplayName("P. 5: the shield is removed before the skip is checked, so a lost turn ends it too")
    void shieldEndsAlsoInALostTurn() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 3, 3, 2, 3, 2, 3, 2);
        GameState state = engine.state();
        state.cardTurn().addShield(0);
        TurnManager.loseNextTurn(state, state.players().get(GAL));
        engine.rollDice();
        engine.rollDice();
        assertTrue(state.isShielded(state.piece(0)));
        engine.rollDice();                          // Omer; Gal is skipped
        assertEquals(DOR, state.currentPlayerIndex());
        assertFalse(state.isShielded(state.piece(0)));
    }

    @Test
    @DisplayName("P. 3 and 4: a surprise may send the piece to the castle, and the shield stays until its time")
    void surpriseStillReturnsThePieceToTheCastle() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.boardWithSurpriseAt(red(22)), 2,
                new Dice(new TestSupport.ScriptedRandom(2, 2)),
                new SurpriseSelector(new TestSupport.ScriptedRandom(82))); // return to the castle
        GameState state = engine.state();
        state.piece(0).moveTo(20);
        state.cardTurn().addShield(0);
        engine.rollDice();
        engine.movePiece(0);
        assertTrue(state.piece(0).isInCastle());
        assertTrue(state.isShielded(state.piece(0)));
    }

    /** A piece of Dor with a shield, on the given step of Gal's route. */
    private static Piece shieldAt(GameEngine engine, int redStep) {
        Piece piece = ExtremeTestSupport.put(engine, DOR, 0, red(redStep));
        engine.state().cardTurn().addShield(piece.id());
        return piece;
    }

    private static Position red(int step) {
        return new HardBoardLayout().routes().get(PlayerColor.RED).get(step);
    }
}
