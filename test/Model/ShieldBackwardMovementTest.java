package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Regression tests for Extreme shield interactions with forced
 * backward movement, partial movement and opponent Double Blocks.
 */
class ShieldBackwardMovementTest {

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void backwardMovementStopsBeforeShield(int steps) {

        GameEngine engine = ExtremeTestSupport.engine(
                ExtremeTestSupport.plainBoard(), 2);

        GameState state = engine.state();
        Piece moving = state.piece(0);
        moving.moveTo(28);

        int target = 28 - steps;

        Piece shielded = ExtremeTestSupport.put(
                engine, 1, 0,
                state.board().positionOf(
                        moving.color(), target));

        state.cardTurn().addShield(shielded.id());

        Optional<Move> result =
                SurpriseMovement.backward(
                        state, moving.id(), steps);

        if (steps == 1) {
            assertTrue(result.isEmpty());
        } else {
            Move move = result.orElseThrow();

            assertEquals(target + 1, move.toStep());
            assertEquals(28, move.fromStep());
        }

        assertEquals(28, moving.step());
        assertTrue(state.isShielded(shielded));
    }

    @Test
    void shieldDoesNotBlockBackwardPassage() {

        GameEngine engine = ExtremeTestSupport.engine(
                ExtremeTestSupport.plainBoard(), 2);

        GameState state = engine.state();
        Piece moving = state.piece(0);
        moving.moveTo(28);

        Piece shielded = ExtremeTestSupport.put(
                engine, 1, 0,
                state.board().positionOf(
                        moving.color(), 27));

        state.cardTurn().addShield(shielded.id());

        Move move = SurpriseMovement.backward(
                state, moving.id(), 3).orElseThrow();

        assertEquals(25, move.toStep());
        assertTrue(state.isShielded(shielded));
    }

    @Test
    void consecutiveShieldedDestinationsAreSkipped() {

        GameEngine engine = ExtremeTestSupport.engine(
                ExtremeTestSupport.plainBoard(), 3);

        GameState state = engine.state();
        Piece moving = state.piece(0);
        moving.moveTo(28);

        Piece first = ExtremeTestSupport.put(
                engine, 1, 0,
                state.board().positionOf(
                        moving.color(), 25));

        Piece second = ExtremeTestSupport.put(
                engine, 2, 0,
                state.board().positionOf(
                        moving.color(), 26));

        state.cardTurn().addShield(first.id());
        state.cardTurn().addShield(second.id());

        Move move = SurpriseMovement.backward(
                state, moving.id(), 3).orElseThrow();

        assertEquals(27, move.toStep());
    }

    @Test
    void shieldAndDoubleBlockAreBothRespected() {

        GameEngine engine = ExtremeTestSupport.engine(
                ExtremeTestSupport.plainBoard(), 3);

        GameState state = engine.state();
        Piece moving = state.piece(0);
        moving.moveTo(28);

        Position blockPosition =
                state.board().positionOf(
                        moving.color(), 25);

        ExtremeTestSupport.put(
                engine, 1, 0, blockPosition);

        ExtremeTestSupport.put(
                engine, 1, 1, blockPosition);

        Piece shielded = ExtremeTestSupport.put(
                engine, 2, 0,
                state.board().positionOf(
                        moving.color(), 26));

        state.cardTurn().addShield(shielded.id());

        Move move = SurpriseMovement.backward(
                state, moving.id(), 3).orElseThrow();

        assertEquals(27, move.toStep());
    }

    @Test
    void backwardMovementWithoutShieldIsUnchanged() {

        GameEngine engine = ExtremeTestSupport.engine(
                ExtremeTestSupport.plainBoard(), 2);

        GameState state = engine.state();
        Piece moving = state.piece(0);
        moving.moveTo(28);

        Move move = SurpriseMovement.backward(
                state, moving.id(), 3).orElseThrow();

        assertEquals(25, move.toStep());
    }

    @Test
    void shieldedPieceCanStillMoveBackward() {

        GameEngine engine = ExtremeTestSupport.engine(
                ExtremeTestSupport.plainBoard(), 2);

        GameState state = engine.state();
        Piece moving = state.piece(0);
        moving.moveTo(28);

        state.cardTurn().addShield(moving.id());

        Move move = SurpriseMovement.backward(
                state, moving.id(), 3).orElseThrow();

        assertEquals(25, move.toStep());
        assertTrue(state.isShielded(moving));
    }
}