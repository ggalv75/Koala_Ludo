package Model;

import java.util.Optional;

/** What happens to a piece that has just landed on the entry of a snake or a ladder (Extreme level). */
final class JumpRules {
    /** Prevent instantiation of the jump rules helper. */
    private JumpRules() { }

    /**
     * The movement along the jump, or empty when the piece stays on the entry square. It stays when:
     * <ul>
     *   <li>its own route does not reach the target, for example a snake close to the start square;</li>
     *   <li>an opponent's Double Block stands on the way or on the target;</li>
     *   <li>the only opponent on the target wears a shield.</li>
     * </ul>
     * The engine commits the movement like any other one, so a single opponent on the target is
     * captured by the usual rules. A piece that stayed activates the jump again only after a new landing.
     */
    static Optional<Move> follow(GameState state, Piece piece, Jump jump) {
        int target = piece.step() + jump.signedSteps();
        String owner = state.players().get(piece.ownerIndex()).name();
        boolean onRoute = jump.target().equals(state.board().positionOf(piece.color(), target));
        if (!onRoute || !MoveValidator.canLandOn(state, piece, target)) {
            state.log(owner + ": ה" + jump.kind().displayName() + " חסום, הכלי נשאר במקומו");
            return Optional.empty();
        }
        state.log(owner + ": " + jump.kind().displayName() + ", "
                + (jump.kind() == Jump.Kind.LADDER ? "עלייה" : "ירידה") + " של " + jump.length() + " צעדים");
        return Optional.of(Move.jump(piece.id(), piece.step(), target));
    }
}
