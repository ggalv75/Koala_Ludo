package Model;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * FR-44 with FR-18, FR-19, FR-22: an UltraBoost surprise drawn by an opponent's piece during
 * someone else's turn gives that opponent an extra throw at the start of their next turn. The
 * project file calls it an extra turn ("תור נוסף"), so the opponent's regular throw still follows
 * it. Before the QA fix of 17.12 the special throw took the place of the regular throw.
 * Owner: Gal.
 */
class DeferredUltraBoostTurnTest {

    private static final int GAL = 0;
    private static final int DOR = 1;

    /** Gal's move in a chain sent Dor's piece to an UltraBoost surprise; Gal's turn then ends. */
    private static GameState dorStartsWithTheSpecialThrow(GameState state) {
        TurnManager.grantSpecialRoll(state, state.players().get(DOR));
        TurnManager.passTurn(state);
        assertEquals(DOR, state.currentPlayerIndex());
        assertTrue(state.specialRollPending());
        assertTrue(state.turnState().takeSpecialRoll(), "Dor throws the special throw (as rollDice does)");
        return state;
    }

    @Test
    @DisplayName("FR-44, FR-18: with no legal move after the special throw, the regular throw still comes")
    void noLegalMoveAfterTheSpecialThrowStillGivesTheRegularThrow() {
        GameEngine engine = TestSupport.newEngine(2, 3, 2, 4, 5); // Gal 3; Dor special 2 x UltraBoost 4; Dor 5
        GameState state = engine.state();
        TurnManager.grantSpecialRoll(state, state.players().get(DOR));

        engine.rollDice();                    // Gal: no piece can leave the castle with 3
        assertEquals(DOR, state.currentPlayerIndex());
        engine.rollDice();                    // Dor's special throw: no piece can leave the castle

        assertEquals(MultiplierDie.ULTRA_BOOST, state.latestRoll().multiplierDie());
        assertEquals(DOR, state.currentPlayerIndex(), "Dor keeps the turn for the regular throw");
        assertEquals(GameState.Phase.WAITING_FOR_ROLL, state.phase());
        assertFalse(state.specialRollPending());

        engine.rollDice();                    // Dor's regular throw: 5, no legal move
        assertEquals(MultiplierDie.NONE, state.latestRoll().multiplierDie(), "the regular Easy die");
        assertEquals(GAL, state.currentPlayerIndex(), "after the regular throw the turn passes");
    }

    @Test
    @DisplayName("FR-44: after a move with the special throw, the regular throw comes, then the turn passes")
    void regularThrowFollowsTheMoveOfTheSpecialThrow() {
        GameState state = dorStartsWithTheSpecialThrow(TestSupport.newState(2));
        Player dor = state.players().get(DOR);

        assertEquals(TurnManager.AfterMove.ROLL_AGAIN,
                TurnManager.afterMove(state, dor, new DiceRoll(3, MultiplierDie.ULTRA_BOOST, 2)));
        assertEquals(TurnManager.AfterMove.PASS_TURN, TurnManager.afterMove(state, dor, new DiceRoll(4)));
    }

    @Test
    @DisplayName("FR-44, FR-19: a six on the special throw gives the extra roll and the regular throw")
    void sixOnTheSpecialThrowGivesBothThrows() {
        GameState state = dorStartsWithTheSpecialThrow(TestSupport.newState(2));
        Player dor = state.players().get(DOR);

        assertEquals(TurnManager.AfterMove.ROLL_AGAIN,
                TurnManager.afterMove(state, dor, new DiceRoll(6, MultiplierDie.ULTRA_BOOST, 2)));
        assertEquals(TurnManager.AfterMove.ROLL_AGAIN, TurnManager.afterMove(state, dor, new DiceRoll(4)),
                "the regular throw that was kept");
        assertEquals(TurnManager.AfterMove.PASS_TURN, TurnManager.afterMove(state, dor, new DiceRoll(4)));
    }

    @Test
    @DisplayName("FR-22: a lost turn drawn by the special throw cancels the kept regular throw, not the next turn")
    void lostTurnDuringTheSpecialThrowCancelsTheKeptThrow() {
        GameState state = dorStartsWithTheSpecialThrow(TestSupport.newState(2));
        Player dor = state.players().get(DOR);
        state.setLastRoll(new DiceRoll(3, MultiplierDie.ULTRA_BOOST, 2));

        TurnManager.loseNextTurn(state, dor);

        assertEquals(TurnManager.AfterMove.PASS_TURN, TurnManager.afterMove(state, dor, state.lastRoll()));
        assertFalse(state.turnState().losesNextTurn(DOR), "the kept throw paid for the penalty");
        TurnManager.passTurn(state);
        TurnManager.passTurn(state);
        assertEquals(DOR, state.currentPlayerIndex(), "Dor plays the next turn as usual");
    }

    @Test
    @DisplayName("FR-21: the player's own UltraBoost surprise still ends the turn after the special throw")
    void ownSurpriseThrowIsStillTheLastThrowOfTheTurn() {
        GameState state = TestSupport.newState(2);
        Player gal = state.players().get(GAL);
        TurnManager.grantSpecialRoll(state, gal);
        assertEquals(TurnManager.AfterMove.SPECIAL_ROLL, TurnManager.afterMove(state, gal, new DiceRoll(4)));
        assertTrue(state.turnState().takeSpecialRoll());

        assertEquals(TurnManager.AfterMove.PASS_TURN,
                TurnManager.afterMove(state, gal, new DiceRoll(3, MultiplierDie.ULTRA_BOOST, 2)));
    }

    @Test
    @DisplayName("FR-22, FR-44: a player whose turn is skipped gets neither the special nor a kept throw")
    void skippedTurnKeepsNothingForLater() {
        GameState state = TestSupport.newState(3);
        TurnManager.grantSpecialRoll(state, state.players().get(DOR));
        TurnManager.loseNextTurn(state, state.players().get(DOR));

        TurnManager.passTurn(state);

        assertEquals(2, state.currentPlayerIndex(), "Dor is skipped");
        assertFalse(state.specialRollPending());
        assertEquals(0, state.turnState().owedExtraRolls());
    }
}
