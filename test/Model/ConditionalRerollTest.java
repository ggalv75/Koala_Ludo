package Model;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Extreme card "conditional reroll" (Koala-Extreme-Final, p. 3, 5 and 6). The dice are scripted as
 * step die, UltraBoost die and then the second step die; a roll that is not expected finds no value
 * and fails the test. Owner: Gal (Extreme).
 */
class ConditionalRerollTest {

    @ParameterizedTest(name = "{0} is rolled again, {1} is final")
    @DisplayName("1 or 2 on the step die is rolled again, the second result is final and the multiplier stays")
    @CsvSource({"1,5", "2,6", "2,1", "1,1", "2,2"})
    void lowStepIsRolledOnceMore(int first, int second) {
        GameEngine engine = ExtremeTestSupport.engine(Difficulty.EXTREME, 2, first, 4, second);
        assertTrue(CardTurnRules.armConditionalReroll(engine.state()));

        engine.rollDice();

        assertEquals(new DiceRoll(second, MultiplierDie.ULTRA_BOOST, 4), engine.state().latestRoll());
    }

    @ParameterizedTest(name = "{0} stays")
    @DisplayName("Boundary: 3 or more is not rolled again and the card expires")
    @ValueSource(ints = {3, 4, 5})
    void higherStepStaysAndTheCardExpires(int first) {
        GameEngine engine = ExtremeTestSupport.engine(Difficulty.EXTREME, 2, first, 4);
        CardTurnRules.armConditionalReroll(engine.state());

        engine.rollDice();

        assertEquals(new DiceRoll(first, MultiplierDie.ULTRA_BOOST, 4), engine.state().latestRoll());
        assertFalse(engine.state().cardTurn().rerollArmed());
    }

    @Test
    @DisplayName("Only the first throw of the turn: a 1 in the extra throw is not rolled again")
    void extraThrowIsNotRolledAgain() {
        GameEngine engine = ExtremeTestSupport.engine(Difficulty.EXTREME, 2, 6, 2, 1, 3);
        CardTurnRules.armConditionalReroll(engine.state());
        engine.rollDice();
        assertTrue(engine.movePiece(0));

        engine.rollDice();

        assertEquals(new DiceRoll(1, MultiplierDie.ULTRA_BOOST, 3), engine.state().latestRoll());
    }

    @Test
    @DisplayName("Acceptance, p. 6: 2 becomes 6 with coefficient 0, so only a release is possible and it earns a throw")
    void rerolledSixWithCoefficientZeroReleasesAndRollsAgain() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 2, 1, 6);
        GameState state = engine.state();
        state.piece(1).moveTo(10);
        CardTurnRules.armConditionalReroll(state);

        engine.rollDice();

        assertEquals(0, state.lastRoll().factor());
        assertTrue(state.legalMoves().stream().allMatch(Move::release), "Coefficient 0: nothing moves on the track");
        assertTrue(engine.movePiece(0));
        assertEquals(0, state.piece(0).step());
        assertEquals(10, state.piece(1).step());
        assertEquals(0, state.currentPlayerIndex());
        assertEquals(GameState.Phase.WAITING_FOR_ROLL, state.phase());
    }

    @Test
    @DisplayName("Acceptance, p. 6: the rerolled six is the first of three; the third six cancels the throw")
    void rerolledSixCountsTowardTheStreak() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 2, 1, 6, 6, 1, 6, 5);
        GameState state = engine.state();
        CardTurnRules.armConditionalReroll(state);
        engine.rollDice();
        assertEquals(1, state.consecutiveSixes());
        engine.movePiece(0);
        engine.rollDice();
        assertEquals(2, state.consecutiveSixes());
        engine.movePiece(1);

        engine.rollDice();

        assertEquals(1, state.currentPlayerIndex(), "The turn passes");
        assertEquals(0, state.piece(0).step(), "The third six moves nothing");
    }

    @Test
    @DisplayName("With locked dice the step die is rolled again and there is still no multiplier")
    void worksWithLockedDice() {
        GameEngine engine = ExtremeTestSupport.engine(Difficulty.EXTREME, 2, 3, 2, 1, 5);
        GameState state = engine.state();
        CardTurnRules.lockDice(state, state.players().get(1));
        engine.rollDice();                          // Gal: 3, no piece on the board
        assertTrue(CardTurnRules.armConditionalReroll(state));

        engine.rollDice();                          // Dor: 1, then 5

        assertEquals(new DiceRoll(5), state.latestRoll());
    }

    @Test
    @DisplayName("Rejected: twice, after the first throw, and while a piece is being chosen")
    void rejectedOutsideTheFirstWindow() {
        GameEngine engine = ExtremeTestSupport.engine(Difficulty.EXTREME, 2, 6, 2);
        GameState state = engine.state();
        assertTrue(CardTurnRules.armConditionalReroll(state));
        assertFalse(CardTurnRules.armConditionalReroll(state));
        engine.rollDice();
        assertEquals(GameState.Phase.WAITING_FOR_MOVE, state.phase());
        assertFalse(CardTurnRules.armConditionalReroll(state));
        engine.movePiece(0);
        assertEquals(GameState.Phase.WAITING_FOR_ROLL, state.phase());
        assertFalse(CardTurnRules.armConditionalReroll(state), "The extra throw is not the first one");
    }

    @ParameterizedTest
    @DisplayName("Regression: the card does not exist at the three original levels")
    @EnumSource(value = Difficulty.class, names = "EXTREME", mode = EnumSource.Mode.EXCLUDE)
    void rejectedAtTheOriginalLevels(Difficulty difficulty) {
        GameEngine engine = ExtremeTestSupport.engine(difficulty, 2);
        assertFalse(CardTurnRules.armConditionalReroll(engine.state()));
        assertFalse(engine.state().cardTurn().rerollArmed());
    }
}
