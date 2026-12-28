package Model;

import java.util.Objects;
import java.util.Optional;

/** Calculates surprise movement without changing the game state. */
public final class SurpriseMovement {

    private SurpriseMovement() { }

    /**
     * Calculate backward movement, respecting the start square,
     * home-path boundary and opponent Double Blocks.
     * In Extreme, shorten the movement when its destination
     * would require capturing a shielded opponent.
     * Castle and finished pieces cannot move backward.
     */
    public static Optional<Move> backward(
            GameState state, int pieceId, int steps) {

        Objects.requireNonNull(state, "state");

        if (steps <= 0) {
            throw new IllegalArgumentException(
                    "Steps must be positive");
        }

        Piece piece = state.piece(pieceId);

        if (piece.isInCastle() || state.isFinished(piece)) {
            return Optional.empty();
        }

        int minimumStep =
                piece.step() >= state.board().homePathStart()
                        ? state.board().homePathStart()
                        : 0;

        int target = Math.max(
                minimumStep, piece.step() - steps);

        int reachable =
                MoveValidator.furthestLegalBackwardLanding(
                        state, piece, target);

        if (reachable == piece.step()) {
            return Optional.empty();
        }

        return Optional.of(new Move(
                piece.id(),
                piece.step(),
                reachable,
                false,
                reachable != target));
    }

    /**
     * Log text of a backward movement: the steps the piece really moves.
     * A shield, a Double Block or the start square may shorten the movement,
     * and then the planned distance is added in parentheses.
     */
    static String describeBackward(Move move, int plannedSteps) {
        int actualSteps = Math.abs(move.steps());
        return "תנועה לאחור: " + actualSteps
                + (actualSteps == plannedSteps
                        ? "" : " (במקום " + plannedSteps + ")");
    }

    /**
     * Calculate a direct move to the finish.
     * This surprise bypasses blocks and the exact-step requirement.
     */
    public static Optional<Move> directFinish(
            GameState state, int pieceId) {

        Objects.requireNonNull(state, "state");
        Piece piece = state.piece(pieceId);

        if (piece.isInCastle() || state.isFinished(piece)) {
            return Optional.empty();
        }

        return Optional.of(new Move(
                piece.id(),
                piece.step(),
                state.board().finishStep(),
                false,
                false));
    }

    /** Calculate a return to the castle for an active piece. */
    public static Optional<Move> returnToCastle(
            GameState state, int pieceId) {

        Objects.requireNonNull(state, "state");
        Piece piece = state.piece(pieceId);

        if (piece.isInCastle() || state.isFinished(piece)) {
            return Optional.empty();
        }

        return Optional.of(new Move(
                piece.id(),
                piece.step(),
                Piece.IN_CASTLE,
                false,
                false));
    }
}