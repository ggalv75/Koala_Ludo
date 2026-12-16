package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * White-box test WB-05 (iteration3_tests_Koala): the per-piece loop of
 * {@link MoveValidator#legalMoves} (statement coverage, 14 nodes in the control flow graph).
 *
 * <p>Medium board, where the Boost die is really rolled (Difficulty.MEDIUM): the home path
 * starts at step 110 and the finish is step 115. A player has only 4 pieces and each piece
 * takes one branch of the loop, so one input cannot reach all 6 branch ends. WB-05-TC05 is the
 * test case of the document (11 of 14 nodes); the second input runs the 3 nodes it leaves out,
 * so together the two inputs execute every statement and every edge of the loop.
 */
class StepCalculationWhiteBoxTest {

    private GameState state;
    private List<Piece> pieces;

    @BeforeEach
    void setUp() {
        Board board = BoardFactory.create(Difficulty.MEDIUM, new Random(TestSupport.BOARD_SEED));
        state = new GameState(board, List.of(
                new Player(0, "Gal", PlayerColor.values()[0]),
                new Player(1, "Dor", PlayerColor.values()[1])));
        pieces = state.piecesOf(state.currentPlayer());
    }

    @Test
    void wb05_tc05_boostOneOnTheMediumBoard() {
        assertEquals(110, state.board().homePathStart());
        assertEquals(115, state.board().finishStep());
        // piece 1 stays in the castle: no six, no release (node 3)
        pieces.get(1).moveTo(20);  // shared track: 3 x (1 - 1) = 0 steps, FR-16 (node 7)
        pieces.get(2).moveTo(112); // home path: 3 steps only, 112 + 3 = 115 is the finish, FR-17 + FR-26 (node 11)
        pieces.get(3).moveTo(113); // home path: 113 + 3 = 116 is past the finish, FR-26 (node 9)

        List<Move> moves = MoveValidator.legalMoves(state, new DiceRoll(3, MultiplierDie.BOOST, 1));

        assertEquals(List.of(new Move(pieces.get(2).id(), 112, 115, false, false)), moves);
    }

    @Test
    void wb05_nodesLeftByTc05_finishedAndDoubleBlock() {
        pieces.get(0).moveTo(115); // already finished (node 5)
        pieces.get(1).moveTo(20);  // 3 x (2 - 1) = 3 steps, a Double Block on 22 stops it on 21 (nodes 12 T, 13)
        pieces.get(2).moveTo(30);  // a Double Block right in front, on 31: no move at all (node 12 F)
        // piece 4 stays in the castle (node 3)
        placeOpponentDoubleBlock(22, 0, 1);
        placeOpponentDoubleBlock(31, 2, 3);

        List<Move> moves = MoveValidator.legalMoves(state, new DiceRoll(3, MultiplierDie.BOOST, 2));

        assertEquals(List.of(new Move(pieces.get(1).id(), 20, 21, false, true)), moves);
    }

    /** Puts two opponent pieces on the square that is step {@code activeStep} of the current player. */
    private void placeOpponentDoubleBlock(int activeStep, int firstPiece, int secondPiece) {
        Board board = state.board();
        Player opponent = state.players().get(1);
        Position square = board.positionOf(state.currentPlayer().color(), activeStep);
        int opponentStep = -1;
        for (int step = 0; step < board.homePathStart(); step++) {
            if (square.equals(board.positionOf(opponent.color(), step))) {
                opponentStep = step;
                break;
            }
        }
        assertTrue(opponentStep >= 0, "the square must be on the shared track");
        List<Piece> opponentPieces = state.piecesOf(opponent);
        opponentPieces.get(firstPiece).moveTo(opponentStep);
        opponentPieces.get(secondPiece).moveTo(opponentStep);
        assertTrue(InteractionRules.hasOpponentDoubleBlock(state, 0, square));
    }
}
