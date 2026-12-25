package Model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** Prepares an Extreme castle release for the engine without a die roll or landing effects. */
final class ExtremeBaseExit {

    private ExtremeBaseExit() { }

    /** Return the releases allowed before the first roll, without moving any piece. */
    static List<Move> eligibleMoves(GameState state) {
        if (state.cardWindow() != CardWindow.BEFORE_FIRST_THROW || state.currentPlayer().isFinished()) {
            return List.of();
        }
        List<Move> moves = new ArrayList<>();
        for (Piece piece : state.piecesOf(state.currentPlayer())) {
            if (!piece.isInCastle()) continue;
            Position start = state.board().positionOf(piece.color(), 0);
            if (start != null && !InteractionRules.hasOpponentDoubleBlock(state, piece.ownerIndex(), start)) {
                moves.add(new Move(piece.id(), Piece.IN_CASTLE, 0, true, false));
            }
        }
        return List.copyOf(moves);
    }

    /** Revalidate a selected castle piece immediately before asking the engine to release it. */
    static Optional<Move> prepare(GameState state, int pieceId) {
        return eligibleMoves(state).stream().filter(move -> move.pieceId() == pieceId).findFirst();
    }

    /** Engine-side commit helper: move only the approved castle piece, without resolving a landing. */
    static boolean commitWithoutLanding(GameState state, Move approvedMove) {
        if (approvedMove == null) return false;
        Optional<Move> current = prepare(state, approvedMove.pieceId());
        if (current.isEmpty() || !current.get().equals(approvedMove)) return false;
        state.piece(approvedMove.pieceId()).moveTo(0);
        return true;
    }

    /** Delegate a validated release to the engine; a rejected release changes nothing. */
    static boolean activate(GameState state, int pieceId, Predicate<Move> engineRelease) {
        return prepare(state, pieceId).map(engineRelease::test).orElse(false);
    }
}
