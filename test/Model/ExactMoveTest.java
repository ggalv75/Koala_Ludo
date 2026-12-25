package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The engine side of the Extreme card "exact move" (Koala-Extreme-Final, p. 3): one or two more steps
 * for a piece that can already move, if the longer move is legal too. Owner: Gal (Extreme).
 */
class ExactMoveTest {

    private static final int GAL = 0;
    private static final int DOR = 1;

    @ParameterizedTest(name = "+{0}")
    @DisplayName("One or two steps are added, and the longer move is the only one offered")
    @ValueSource(ints = {1, 2})
    void addsStepsToTheChosenPiece(int extra) {
        GameEngine engine = rolled(3, 2, 10, 20);
        GameState state = engine.state();
        assertEquals(2, state.legalMoves().size());

        assertTrue(CardTurnRules.extendMove(state, 0, extra));

        assertEquals(List.of(new Move(0, 10, 13 + extra, false, false)), state.legalMoves());
        assertEquals(10, state.piece(0).step(), "The piece waits until the card is paid for");
        assertFalse(engine.movePiece(1), "The purchase chose the piece");
        assertTrue(engine.movePiece(0));
        assertEquals(13 + extra, state.piece(0).step());
        assertEquals(DOR, state.currentPlayerIndex());
    }

    @Test
    @DisplayName("The die keeps its value: a six with the card still earns another throw")
    void dieValueIsKept() {
        GameEngine engine = rolled(6, 2, 10);
        GameState state = engine.state();
        assertTrue(CardTurnRules.extendMove(state, 0, 2));
        assertEquals(new DiceRoll(6, MultiplierDie.ULTRA_BOOST, 2), state.lastRoll());
        CardTurnRules.recordCardBought(state);
        engine.movePiece(0);
        assertEquals(18, state.piece(0).step());
        assertEquals(GAL, state.currentPlayerIndex());
        assertEquals(1, state.consecutiveSixes());
    }

    @Test
    @DisplayName("P. 3: allowed in an extra throw while no card was bought, once in a turn")
    void allowedInAnExtraThrowOnce() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 6, 2, 3, 2);
        GameState state = engine.state();
        assertFalse(CardTurnRules.extendMove(state, 0, 1), "Nothing was rolled yet");
        engine.rollDice();                          // 6
        engine.movePiece(0);                        // to the start square
        engine.rollDice();                          // 3
        assertTrue(CardTurnRules.extendMove(state, 0, 1));
        CardTurnRules.recordCardBought(state);
        assertFalse(CardTurnRules.extendMove(state, 0, 1), "One card in a full turn");
        assertEquals(4, state.legalMoves().get(0).toStep());
    }

    @Test
    @DisplayName("Rejected: leaving the castle, a piece without a move, a multiplier of 0, wrong number of steps")
    void rejectedMoves() {
        GameState six = rolled(6, 2).state();
        assertEquals(4, six.legalMoves().size());
        assertRejected(six, 0, 1);

        GameState regular = rolled(3, 2, 10).state();
        assertRejected(regular, 1, 1);              // in the castle
        assertRejected(regular, 4, 1);              // of the rival
        for (int extra : List.of(-1, 0, 3)) assertRejected(regular, 0, extra);

        int home = ExtremeTestSupport.plainBoard().homePathStart();
        GameState zero = rolled(3, 1, 10, home).state();
        assertRejected(zero, 0, 1);                 // 3 x (1 - 1): this piece has no distance
        assertTrue(CardTurnRules.extendMove(zero, 1, 1), "On the home path the step die still moves a piece");
    }

    @Test
    @DisplayName("Boundary: the finish can be reached exactly but not passed")
    void finishIsNotPassed() {
        int finish = ExtremeTestSupport.plainBoard().finishStep();
        GameEngine engine = rolled(3, 2, finish - 4);
        GameState state = engine.state();
        assertRejected(state, 0, 2);
        assertTrue(CardTurnRules.extendMove(state, 0, 1));
        engine.movePiece(0);
        assertTrue(state.isFinished(state.piece(0)));
    }

    @Test
    @DisplayName("An opponent's Double Block is not passed, from a full move or from a partial one")
    void blockIsNotPassed() {
        GameEngine full = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 3, 2);
        full.state().piece(0).moveTo(20);
        blockOf(full, 25);
        full.rollDice();                            // to 23
        assertRejected(full.state(), 0, 2);
        assertTrue(CardTurnRules.extendMove(full.state(), 0, 1));

        GameEngine partial = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 4, 2);
        partial.state().piece(0).moveTo(20);
        blockOf(partial, 23);
        partial.rollDice();                         // 24 is behind the block, stops at 22
        assertTrue(partial.state().legalMoves().get(0).partial());
        assertRejected(partial.state(), 0, 1);
        assertRejected(partial.state(), 0, 2);
    }

    @ParameterizedTest
    @DisplayName("Regression: no exact move at the three original levels")
    @EnumSource(value = Difficulty.class, names = "EXTREME", mode = EnumSource.Mode.EXCLUDE)
    void rejectedAtTheOriginalLevels(Difficulty difficulty) {
        Integer[] dice = difficulty.multiplierDie() == MultiplierDie.NONE ? new Integer[] {3} : new Integer[] {3, 2};
        GameEngine engine = ExtremeTestSupport.engine(difficulty, 2, dice);
        engine.state().piece(0).moveTo(10);
        engine.rollDice();
        assertRejected(engine.state(), 0, 1);
    }

    /** Gal's pieces stand on the given steps and the first throw was made. */
    private static GameEngine rolled(int die, int ultraBoost, int... steps) {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, die, ultraBoost);
        for (int i = 0; i < steps.length; i++) engine.state().piece(i).moveTo(steps[i]);
        engine.rollDice();
        assertEquals(GameState.Phase.WAITING_FOR_MOVE, engine.state().phase());
        return engine;
    }

    private static void blockOf(GameEngine engine, int redStep) {
        Position square = engine.state().board().positionOf(PlayerColor.RED, redStep);
        ExtremeTestSupport.put(engine, DOR, 0, square);
        ExtremeTestSupport.put(engine, DOR, 1, square);
    }

    /** A rejected card changes nothing, so the shop must not charge for it. */
    private static void assertRejected(GameState state, int pieceId, int extra) {
        List<Move> before = state.legalMoves();
        String lastMessage = state.lastMessage();
        assertFalse(CardTurnRules.extendMove(state, pieceId, extra));
        assertEquals(before, state.legalMoves());
        assertEquals(lastMessage, state.lastMessage());
    }
}
