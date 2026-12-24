package Model;

import java.util.Objects;

/**
 * One snake or ladder of the Extreme level. A piece that lands on {@code entry} moves
 * {@code length} steps along its own route to {@code target}: forward on a ladder, back on a snake.
 */
public record Jump(Position entry, Position target, Kind kind, int length) {

    /** Direction of the jump along the route. */
    public enum Kind {
        LADDER("סולם"),
        SNAKE("נחש");

        private final String displayName;

        Kind(String displayName) { this.displayName = displayName; }

        /** Name shown in the game log. */
        public String displayName() { return displayName; }
    }

    /** Reject a jump that does not lead anywhere. */
    public Jump {
        Objects.requireNonNull(entry, "entry");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(kind, "kind");
        if (entry.equals(target)) throw new IllegalArgumentException("A jump needs two different squares");
        if (length <= 0) throw new IllegalArgumentException("Jump length must be positive");
    }

    /** Route steps of the jump: positive on a ladder, negative on a snake. */
    public int signedSteps() { return kind == Kind.LADDER ? length : -length; }
}
