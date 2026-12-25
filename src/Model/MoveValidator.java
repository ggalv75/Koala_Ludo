package Model;

import java.util.*;

/** Finds the legal moves for a roll: FR-23, FR-24, FR-26, FR-27, FR-31 (step count: FR-16, FR-17). */
public final class MoveValidator {
    /** Prevent direct instantiation of the validator. */
    private MoveValidator() { }

    /** Offer full legal moves first, otherwise allowed moves stopping before a block. */
    public static List<Move> legalMoves(GameState state, DiceRoll roll) {
        Board board = state.board();
        Player player = state.currentPlayer();
        List<Move> full = new ArrayList<>();
        List<Move> releases = new ArrayList<>();
        List<Move> partial = new ArrayList<>();
        for (Piece piece : state.piecesOf(player)) {
            if (piece.isInCastle()) {
                releaseMove(state, piece, roll).ifPresent(releases::add);
                continue;
            }
            if (state.isFinished(piece)) continue;
            int steps = stepsFor(piece, roll, board);
            if (steps == 0) continue; // FR-16: multiplier 1 gives coefficient 0, the piece cannot move
            int target = piece.step() + steps;
            if (target > board.finishStep()) continue; // FR-26: the finish needs an exact roll
            int reachable = furthestReachable(state, piece, target);
            if (InteractionRules.shieldForbidsLanding(state, piece, reachable)) continue;
            if (reachable == target) {
                full.add(new Move(piece.id(), piece.step(), target, false, false));
            } else if (reachable > piece.step()) {
                partial.add(new Move(piece.id(), piece.step(), reachable, false, true));
            }
        }
        // A castle release on six is an alternative to a partial board move
        // when no on-board piece can complete its full move.
        List<Move> choices = new ArrayList<>(full.isEmpty() ? partial : full);
        choices.addAll(releases);
        choices.sort(Comparator.comparingInt(Move::pieceId));
        return List.copyOf(choices);
    }

    /**
     * The same move with one or two more steps (Extreme, the exact move card), or empty when the card
     * cannot be used on it. The longer move follows the rules of a full move: it does not pass an
     * opponent's Double Block or the finish and does not land on a shield. Leaving the castle has no distance to add to.
     */
    static Optional<Move> extendedMove(GameState state, Move move, int extraSteps) {
        if (move.release() || extraSteps < 1 || extraSteps > GameRules.MAX_EXTRA_STEPS) return Optional.empty();
        int target = move.toStep() + extraSteps;
        if (target > state.board().finishStep()
                || !canLandOn(state, state.piece(move.pieceId()), target)) return Optional.empty();
        return Optional.of(new Move(move.pieceId(), move.fromStep(), target, false, false));
    }

    /** Release a pawn only on six and only when its entry is not blocked. */
    static Optional<Move> releaseMove(GameState state, Piece piece, DiceRoll roll) {
        if (!roll.isSix()) return Optional.empty();
        Position start = state.board().positionOf(piece.color(), 0);
        if (InteractionRules.hasOpponentDoubleBlock(state, piece.ownerIndex(), start)) return Optional.empty();
        return Optional.of(new Move(piece.id(), Piece.IN_CASTLE, 0, true, false));
    }

    /**
     * FR-16, FR-17: a piece on the shared track moves die x (N - 1) squares; a piece already on
     * its home path moves by the step die only. Each piece gets its own count, so with pieces on
     * both parts of the route the player chooses between the two (Ludo Project-V2, p. 5, notes).
     */
    static int stepsFor(Piece piece, DiceRoll roll, Board board) {
        return piece.step() >= board.homePathStart() ? roll.homePathSteps() : roll.trackSteps();
    }

    /** Whether the piece gets to the step itself: no block on the way and no shield on the landing square. */
    static boolean canLandOn(GameState state, Piece piece, int target) {
        return furthestReachable(state, piece, target) == target
                && !InteractionRules.shieldForbidsLanding(state, piece, target);
    }
    
    /**
     * Finds the furthest legal landing for forced backward movement.
     * In Extreme, a shield prevents landing but does not block passage.
     * If the reachable destination is shielded, shorten the movement
     * until a legal landing is found.
     */
    static int furthestLegalBackwardLanding(GameState state, Piece piece, int target) {

        int reachable = furthestReachable(state, piece, target);

        if (!state.difficulty().hasCards()) {
            return reachable;
        }

        while (reachable < piece.step() && InteractionRules.shieldForbidsLanding(state, piece, reachable)) {
            reachable++;
        }

        return reachable;
    }

    /** Walks square by square towards the target and stops before the first opponent Double Block (FR-31). */
    static int furthestReachable(GameState state, Piece piece, int target) {
        Board board = state.board();
        int direction = target >= piece.step() ? 1 : -1;
        int step = piece.step();
        while (step != target) {
            int next = step + direction;
            Position square = board.positionOf(piece.color(), next);
            if (InteractionRules.hasOpponentDoubleBlock(state, piece.ownerIndex(), square)) break;
            step = next;
        }
        return step;
    }
}
