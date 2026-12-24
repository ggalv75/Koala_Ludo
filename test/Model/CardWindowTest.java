package Model;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * State transitions of the purchase window in one turn (Koala-Extreme-Final, p. 3 and 5):
 * BEFORE_FIRST_THROW - throw - CHOOSING_PIECE - move - CLOSED, and again from the start in the next
 * turn. A purchase closes the window until then. Owner: Gal (Extreme).
 */
class CardWindowTest {

    @Test
    @DisplayName("The window follows the turn, and an extra throw opens the exact move only")
    void windowFollowsTheTurn() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 6, 2, 4, 2);
        GameState state = engine.state();
        assertEquals(CardWindow.BEFORE_FIRST_THROW, state.cardWindow());
        engine.rollDice();                          // 6
        assertEquals(CardWindow.CHOOSING_PIECE, state.cardWindow());
        engine.movePiece(0);
        assertEquals(CardWindow.CLOSED, state.cardWindow(), "Waiting for the extra throw");
        engine.rollDice();                          // 4
        assertEquals(CardWindow.CHOOSING_PIECE, state.cardWindow());
        engine.movePiece(0);
        assertEquals(1, state.currentPlayerIndex());
        assertEquals(CardWindow.BEFORE_FIRST_THROW, state.cardWindow(), "A new turn starts from the beginning");
    }

    @Test
    @DisplayName("One card in a full turn: a purchase closes the window also after an extra throw")
    void onePurchaseInATurn() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 6, 2, 4, 2);
        GameState state = engine.state();
        CardTurnRules.recordCardBought(state);
        assertEquals(CardWindow.CLOSED, state.cardWindow());
        assertThrows(IllegalStateException.class, () -> CardTurnRules.recordCardBought(state));
        assertFalse(CardTurnRules.armConditionalReroll(state));
        engine.rollDice();
        assertEquals(CardWindow.CLOSED, state.cardWindow());
        engine.movePiece(0);
        engine.rollDice();
        assertEquals(CardWindow.CLOSED, state.cardWindow());
        engine.movePiece(0);
        assertEquals(CardWindow.BEFORE_FIRST_THROW, state.cardWindow(), "The next player may buy");
    }

    @Test
    @DisplayName("Closed while a landing is resolved and when the game is over")
    void closedOutsideThrowAndChoice() {
        GameState state = ExtremeTestSupport.engine(Difficulty.EXTREME, 2).state();
        for (GameState.Phase phase : GameState.Phase.values()) {
            if (phase == GameState.Phase.WAITING_FOR_ROLL || phase == GameState.Phase.WAITING_FOR_MOVE) continue;
            state.setPhase(phase);
            assertEquals(CardWindow.CLOSED, state.cardWindow(), phase.name());
        }
    }

    @ParameterizedTest
    @DisplayName("Regression: always closed at the three original levels")
    @EnumSource(value = Difficulty.class, names = "EXTREME", mode = EnumSource.Mode.EXCLUDE)
    void closedAtTheOriginalLevels(Difficulty difficulty) {
        GameState state = ExtremeTestSupport.engine(difficulty, 2).state();
        assertEquals(CardWindow.CLOSED, state.cardWindow());
        assertThrows(IllegalStateException.class, () -> CardTurnRules.recordCardBought(state));
    }
}
