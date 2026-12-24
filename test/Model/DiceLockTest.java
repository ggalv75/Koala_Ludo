package Model;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * The engine side of the Extreme card "dice lock" (Koala-Extreme-Final, p. 1, 3 and 5): the rival
 * rolls the step die only, in the next turn in which the rival really rolls. A throw that rolled an
 * UltraBoost die by mistake would shift the scripted values. Owner: Gal (Extreme).
 */
class DiceLockTest {

    private static final int GAL = 0;
    private static final int DOR = 1;

    @Test
    @DisplayName("The lock covers the extra throw too and ends with the turn")
    void lockCoversTheWholeTurnAndExpires() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 3, 2, 6, 4, 3, 2, 5, 3);
        GameState state = engine.state();
        assertTrue(CardTurnRules.lockDice(state, state.players().get(DOR)));
        assertFalse(state.diceLocked(), "The buyer's own dice are not locked");
        engine.rollDice();                          // Gal: 3 with UltraBoost 2, no move

        assertTrue(state.diceLocked());
        assertEquals(MultiplierDie.NONE, state.nextThrowMultiplier());
        engine.rollDice();                          // Dor: 6, step die only
        assertEquals(new DiceRoll(6), state.lastRoll());
        assertTrue(engine.movePiece(4), "A six still releases a piece");
        assertEquals(DOR, state.currentPlayerIndex(), "A six still earns another throw");
        engine.rollDice();                          // Dor: 4, still locked
        assertEquals(new DiceRoll(4), state.lastRoll());
        assertTrue(engine.movePiece(4));
        assertEquals(4, state.piece(4).step());

        engine.rollDice();                          // Gal: 3 with UltraBoost 2
        assertEquals(DOR, state.currentPlayerIndex());
        assertFalse(state.diceLocked(), "Used once");
        engine.rollDice();                          // Dor: 5 with UltraBoost 3
        assertEquals(new DiceRoll(5, MultiplierDie.ULTRA_BOOST, 3), state.latestRoll());
    }

    @Test
    @DisplayName("Acceptance, p. 6: a rival who loses a turn is locked in the turn after it")
    void lockWaitsForATurnInWhichTheRivalRolls() {
        GameEngine engine = ExtremeTestSupport.engine(Difficulty.EXTREME, 2, 3, 2, 3, 2, 5);
        GameState state = engine.state();
        Player dor = state.players().get(DOR);
        CardTurnRules.lockDice(state, dor);
        TurnManager.loseNextTurn(state, dor);

        engine.rollDice();                          // Gal: 3; Dor is skipped
        assertEquals(GAL, state.currentPlayerIndex());
        assertFalse(state.diceLocked());
        assertTrue(state.cardTurn().lockWaitsFor(DOR));

        engine.rollDice();                          // Gal: 3
        assertEquals(DOR, state.currentPlayerIndex());
        assertTrue(state.diceLocked());
        engine.rollDice();                          // Dor: 5, step die only
        assertEquals(new DiceRoll(5), state.latestRoll());
    }

    @Test
    @DisplayName("P. 4: the UltraBoost surprise throw also uses the step die only while the dice are locked")
    void surpriseThrowIsLockedToo() {
        GameEngine engine = ExtremeTestSupport.engine(Difficulty.EXTREME, 2, 3, 2, 6);
        GameState state = engine.state();
        Player dor = state.players().get(DOR);
        CardTurnRules.lockDice(state, dor);
        TurnManager.grantSpecialRoll(state, dor);   // waits for the start of Dor's turn
        engine.rollDice();
        assertTrue(state.specialRollPending());

        engine.rollDice();

        assertEquals(new DiceRoll(6), state.lastRoll());
        assertEquals(0, state.consecutiveSixes(), "FR-21: the surprise throw is outside the six streak");
        assertFalse(state.specialRollPending());
    }

    @Test
    @DisplayName("Rejected: the buyer, a player who finished, a second lock on the same rival, after the first throw")
    void rejectedTargets() {
        GameEngine engine = ExtremeTestSupport.engine(Difficulty.EXTREME, 3, 6, 2);
        GameState state = engine.state();
        Player omer = state.players().get(2);
        omer.assignRank(1, true);
        assertFalse(CardTurnRules.lockDice(state, state.currentPlayer()));
        assertFalse(CardTurnRules.lockDice(state, omer));
        assertTrue(CardTurnRules.lockDice(state, state.players().get(DOR)));
        assertFalse(CardTurnRules.lockDice(state, state.players().get(DOR)));

        GameEngine rolled = ExtremeTestSupport.engine(Difficulty.EXTREME, 2, 6, 2);
        rolled.rollDice();
        assertFalse(CardTurnRules.lockDice(rolled.state(), rolled.state().players().get(DOR)));
    }

    @ParameterizedTest
    @DisplayName("Regression: no dice lock at the three original levels")
    @EnumSource(value = Difficulty.class, names = "EXTREME", mode = EnumSource.Mode.EXCLUDE)
    void rejectedAtTheOriginalLevels(Difficulty difficulty) {
        GameState state = ExtremeTestSupport.engine(difficulty, 2).state();
        assertFalse(CardTurnRules.lockDice(state, state.players().get(DOR)));
        assertFalse(state.cardTurn().lockWaitsFor(DOR));
        assertEquals(difficulty.multiplierDie(), state.nextThrowMultiplier());
    }
}
