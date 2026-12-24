package Model;

/** Extreme level: the parts of a turn in which the player may buy a shop card. */
public enum CardWindow {
    /** The turn has started and nothing was rolled yet: every card except the exact move. */
    BEFORE_FIRST_THROW,
    /** The dice were rolled and the player has not chosen a piece yet: the exact move only. */
    CHOOSING_PIECE,
    /** Another level, a card was already bought in this turn, or a throw or landing is in progress. */
    CLOSED
}
