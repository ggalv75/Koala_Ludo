package Model;

import java.util.HashSet;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Turn bookkeeping of the Extreme shop cards, kept apart from {@link TurnState}, which holds the
 * rules of all levels. Everything here belongs to one full turn and is cleared when the next turn
 * starts, except the effects that wait for another player's turn or last until the owner's next one:
 * the dice lock, the shield and the mandatory question.
 * Changed only through {@link CardTurnRules} and {@link DiceThrow}.
 */
final class CardTurnState {
    private boolean cardBought;
    private boolean throwMade;
    private boolean rerollArmed;
    private boolean diceLocked;
    private boolean snakeImmunityActive;
    private final Set<Integer> playersWithWaitingLock = new HashSet<>();
    private final Set<Integer> shieldedPieces = new HashSet<>();
    private final Set<Integer> playersOwingQuestion = new HashSet<>();
    private OptionalInt pieceDueQuestion = OptionalInt.empty();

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

    /** The piece cannot be captured until its owner's next turn starts. */
    boolean isShielded(int pieceId) { return shieldedPieces.contains(pieceId); }
    /** Put a shield on a piece. */
    void addShield(int pieceId) { shieldedPieces.add(pieceId); }
    /** Returns true if the piece had a shield. */
    boolean removeShield(int pieceId) { return shieldedPieces.remove(pieceId); }

    /** The player must answer a question after the next landing on the shared track. */
    boolean owesQuestion(int playerIndex) { return playersOwingQuestion.contains(playerIndex); }
    /** Make the player answer a question in the next turn. */
    void addOwedQuestion(int playerIndex) { playersOwingQuestion.add(playerIndex); }
    /** Returns true if the player still owed a question. */
    boolean removeOwedQuestion(int playerIndex) { return playersOwingQuestion.remove(playerIndex); }

    /** The piece that landed and has to answer when its chain of landings ends. */
    void setPieceDueQuestion(int pieceId) { pieceDueQuestion = OptionalInt.of(pieceId); }
    /** Returns the piece that has to answer, once. Any question in the chain settles the debt. */
    OptionalInt takePieceDueQuestion() {
        OptionalInt due = pieceDueQuestion;
        pieceDueQuestion = OptionalInt.empty();
        return due;
    }

    /** A new turn starts: the previous turn's effects end and a lock waiting for this player begins. */
    void startNewTurn(int playerIndex) {
        cardBought = false;
        throwMade = false;
        rerollArmed = false;
        snakeImmunityActive = false;
        diceLocked = playersWithWaitingLock.remove(playerIndex);
    }
}
