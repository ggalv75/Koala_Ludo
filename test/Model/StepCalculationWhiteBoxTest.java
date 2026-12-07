package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * White-box test WB-05 (iteration3_tests_Koala): one input that executes every statement of the
 * per-piece loop in {@link MoveValidator#legalMoves} (statement coverage).
 * Easy board: home path starts at 51, finish is 56.
 */
class StepCalculationWhiteBoxTest {

    @Test
    void wb05_everyStatementOfTheStepLoop() {
        GameState state = TestSupport.newState(2);
        List<Piece> pieces = state.piecesOf(state.players().get(0));
        // piece 0 stays in the castle (node 3), piece 1 has finished (node 4 true),
        // piece 2 is on the track and gets 3 x (1 - 1) = 0 steps (node 5 true),
        // piece 3 is on its home path and moves by the step die only (nodes 6 false, 7).
        pieces.get(1).moveTo(56);
        pieces.get(2).moveTo(10);
        pieces.get(3).moveTo(51);

        List<Move> moves = MoveValidator.legalMoves(state, new DiceRoll(3, MultiplierDie.BOOST, 1));

        assertEquals(List.of(new Move(pieces.get(3).id(), 51, 54, false, false)), moves);
    }
}
