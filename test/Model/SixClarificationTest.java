package Model;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Clock;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Regression coverage for the lecturer's two six-roll clarifications. */
class SixClarificationTest {
    private GameEngine engine(Difficulty difficulty) {
        return new GameEngine(difficulty, List.of("Red", "Green"),
                List.of(PlayerColor.RED, PlayerColor.GREEN), new Random(23), new Dice() {
                    @Override public DiceRoll roll() { return new DiceRoll(6); }
                    @Override public int rollMultiplier(MultiplierDie die) { return 2; }
                }, Clock.systemUTC());
    }

    private void block(GameState state, int redStep) {
        Position square = state.board().positionOf(PlayerColor.RED, redStep);
        int greenStep = state.board().route(PlayerColor.GREEN).indexOf(square);
        assertTrue(greenStep >= 0);
        state.piece(4).moveTo(greenStep);
        state.piece(5).moveTo(greenStep);
    }

    @ParameterizedTest @EnumSource(Difficulty.class)
    void twoSixesWithoutLegalMoveKeepTurnAndThirdPasses(Difficulty difficulty) {
        GameEngine engine = engine(difficulty);
        block(engine.state(), 0);
        for (int i = 0; i < 2; i++) {
            engine.rollDice();
            assertEquals(0, engine.state().currentPlayerIndex());
            assertEquals(GameState.Phase.WAITING_FOR_ROLL, engine.state().phase());
        }
        engine.rollDice();
        assertEquals(1, engine.state().currentPlayerIndex());
    }

    @ParameterizedTest @EnumSource(Difficulty.class)
    void sixOffersReleaseAndPartialMovementWhenNoFullBoardMove(Difficulty difficulty) {
        GameEngine engine = engine(difficulty);
        GameState state = engine.state();
        state.piece(0).moveTo(2);
        block(state, 4);
        engine.rollDice();
        assertTrue(state.legalMoves().stream().anyMatch(m -> m.release()));
        assertTrue(state.legalMoves().stream().anyMatch(m -> m.pieceId() == 0 && m.partial() && m.toStep() == 3));
        assertTrue(engine.movePiece(0));
        assertEquals(3, state.piece(0).step());
    }

    @ParameterizedTest @EnumSource(Difficulty.class)
    void fullBoardMoveStillSuppressesPartialButAllowsRelease(Difficulty difficulty) {
        GameEngine engine = engine(difficulty);
        GameState state = engine.state();
        state.piece(0).moveTo(2);
        state.piece(1).moveTo(10);
        block(state, 4);
        engine.rollDice();
        assertTrue(state.legalMoves().stream().anyMatch(m -> m.release()));
        assertTrue(state.legalMoves().stream().anyMatch(m -> m.pieceId() == 1 && !m.partial()));
        assertFalse(state.legalMoves().stream().anyMatch(m -> m.pieceId() == 0));
    }
}
