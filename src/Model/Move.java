package Model;

/**
 * A legal move for one piece. {@code release} is leaving the castle (FR-24);
 * {@code partial} means the piece stops right before an opponent's Double Block (FR-31).
 */
public record Move(int pieceId, int fromStep, int toStep, boolean release, boolean partial, boolean jump) {
    /** Preserve all existing five-argument movement calls. */
    public Move(int pieceId, int fromStep, int toStep, boolean release, boolean partial) {
        this(pieceId, fromStep, toStep, release, partial, false);
    }

    /** A jump is one movement event, not a series of ordinary landings. */
    static Move jump(int pieceId, int fromStep, int toStep) {
        return new Move(pieceId, fromStep, toStep, false, false, true);
    }

    /** Calculate the actual number of route steps in this move. */
    public int steps() { return release ? 0 : toStep - fromStep; }
}
