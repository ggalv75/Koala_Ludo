package Model;

import java.util.HashSet;
import java.util.Set;

/**
 * Turn bookkeeping of the Extreme shop cards, kept apart from {@link TurnState}, which holds the
 * rules of all levels. Everything here belongs to one full turn and is cleared when the next turn
 * starts, except a dice lock that still waits for the player it was bought against.
 * Changed only through {@link CardTurnRules} and {@link DiceThrow}.
 */
final class CardTurnState {
    private boolean cardBought;
    private boolean throwMade;
    private boolean rerollArmed;
    private boolean diceLocked;
    private boolean snakeImmunityActive;
    private final Set<Integer> playersWithWaitingLock = new HashSet<>();

    /** One card may be bought in a full turn. */
    boolean cardBought() { return cardBought; }
    /** Use up the purchase of this turn. */
    void setCardBought() { cardBought = true; }

    /** Whether the dice were already rolled in this turn. */
    boolean throwMade() { return throwMade; }

    /** The conditional reroll waits for the first throw of this turn. */
    boolean rerollArmed() { return rerollArmed; }
    /** Prepare the conditional reroll for the first throw. */
    void armReroll() { rerollArmed = true; }

    /** A throw starts. Returns true once if the reroll card was waiting for it, and uses the card up. */
    boolean takeRerollForThrow() {
        throwMade = true;
        boolean armed = rerollArmed;
        rerollArmed = false;
        return armed;
    }

    /** Snake immunity covers every landing by the active player's pieces this turn. */
    boolean snakeImmunityActive() { return snakeImmunityActive; }
    void activateSnakeImmunity() { snakeImmunityActive = true; }

    /** The current player rolls the step die only, in every throw of this turn. */
    boolean diceLocked() { return diceLocked; }

    /** A lock that starts with the next turn in which the player really rolls. */
    boolean lockWaitsFor(int playerIndex) { return playersWithWaitingLock.contains(playerIndex); }
    /** Keep a lock for the player's next turn. */
    void addWaitingLock(int playerIndex) { playersWithWaitingLock.add(playerIndex); }

    /** A new turn starts: the previous turn's effects end and a lock waiting for this player begins. */
    void startNewTurn(int playerIndex) {
        cardBought = false;
        throwMade = false;
        rerollArmed = false;
        snakeImmunityActive = false;
        diceLocked = playersWithWaitingLock.remove(playerIndex);
    }
}
