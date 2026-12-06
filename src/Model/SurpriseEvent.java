package Model;

import java.util.Objects;

/**
 * Immutable notification that a surprise was drawn (FR-38 to FR-44).
 * Identifies the triggering player and piece, not a chosen opponent.
 * This event announces the draw; it does not confirm effect completion.
 */
public record SurpriseEvent(
        int playerIndex,
        int pieceId,
        SurpriseType type,
        boolean extraRollCancelled) {

    /** Preserve the existing constructor for ordinary surprise notifications. */
    public SurpriseEvent(int playerIndex, int pieceId, SurpriseType type) {
        this(playerIndex, pieceId, type, false);
    }

    /** The actual player-facing penalty, captured before the turn state is advanced. */
    public String displayName() {
        return extraRollCancelled ? "ביטול ההטלה הנוספת (התור הבא כרגיל)" : type.displayName();
    }

    /** Validate the event data before notifying observers. */
    public SurpriseEvent {
        if (playerIndex < 0) {
            throw new IllegalArgumentException(
                    "Player index must not be negative");
        }

        if (pieceId < 0) {
            throw new IllegalArgumentException(
                    "Piece ID must not be negative");
        }

        Objects.requireNonNull(type, "type");
        if (extraRollCancelled && type != SurpriseType.LOSE_NEXT_TURN) {
            throw new IllegalArgumentException("Only a lost-turn surprise cancels the extra roll");
        }
    }
}