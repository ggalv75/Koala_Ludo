package Model;

import java.util.HashSet;
import java.util.Set;

/**
 * Turn bookkeeping that is not part of the board: the six streak (FR-20), a pending
 * UltraBoost surprise throw (FR-21), one kept for another player's next turn (FR-44), an extra roll kept for later (FR-19) and players who lose
 * their next turn (FR-22). Changed only through {@link TurnManager}.
 */
final class TurnState {
    private int consecutiveSixes;
    private boolean specialRollPending;
    private boolean extraRollOwed;
    private boolean turnForfeited;
    private final Set<Integer> playersLosingNextTurn = new HashSet<>();
    private final Set<Integer> playersWithDeferredSpecialRoll = new HashSet<>();

    /** Current streak of sixes on the step die. */
    int consecutiveSixes() { return consecutiveSixes; }
    /** Update the six streak after a regular throw. */
    void setConsecutiveSixes(int count) { consecutiveSixes = count; }

    /** FR-21: the next throw of the current player is the UltraBoost surprise throw. */
    boolean specialRollPending() { return specialRollPending; }
    /** Set or clear the pending UltraBoost surprise throw. */
    void setSpecialRollPending(boolean pending) { specialRollPending = pending; }

    /** Returns true once if the special throw was pending, and clears it. */
    boolean takeSpecialRoll() {
        boolean pending = specialRollPending;
        specialRollPending = false;
        return pending;
    }

    /** FR-44, FR-25: another player's UltraBoost surprise throw waits for that player's next turn. */
    void deferSpecialRoll(int playerIndex) { playersWithDeferredSpecialRoll.add(playerIndex); }

    /** Check whether a player has an UltraBoost surprise throw waiting for their next turn. */
    boolean hasDeferredSpecialRoll(int playerIndex) { return playersWithDeferredSpecialRoll.contains(playerIndex); }

    /** Returns true once for a player whose deferred surprise throw starts this turn, and clears it. */
    boolean takeDeferredSpecialRoll(int playerIndex) { return playersWithDeferredSpecialRoll.remove(playerIndex); }

    /** FR-19: a six whose extra roll waits until the surprise throw is done. */
    void oweExtraRoll() { extraRollOwed = true; }

    /** Returns true once if an extra roll is owed, and clears it. */
    boolean takeOwedExtraRoll() {
        boolean owed = extraRollOwed;
        extraRollOwed = false;
        return owed;
    }

    /** FR-22: the current player lost the turn, so any extra roll in this turn is cancelled. */
    boolean turnForfeited() { return turnForfeited; }

    /** Whether the penalty consumes an earned six bonus instead of a future turn. */
    boolean cancelsExtraRoll(boolean isCurrentPlayer, boolean sixEarnedExtraRoll) {
        return isCurrentPlayer && (sixEarnedExtraRoll || extraRollOwed);
    }

    /** FR-22: an earned six bonus satisfies the penalty; otherwise skip the next regular turn. */
    boolean loseNextTurn(int playerIndex, boolean isCurrentPlayer, boolean sixEarnedExtraRoll) {
        boolean cancelsExtraRoll = cancelsExtraRoll(isCurrentPlayer, sixEarnedExtraRoll);
        if (!cancelsExtraRoll) {
            playersLosingNextTurn.add(playerIndex);
            // The skipped turn also cancels any deferred throw belonging to that player.
            playersWithDeferredSpecialRoll.remove(playerIndex);
        }
        if (isCurrentPlayer) {
            turnForfeited = true;
            specialRollPending = false;
            extraRollOwed = false;
        }
        return cancelsExtraRoll;
    }

    /** Check whether a player is waiting to lose a turn. */
    boolean losesNextTurn(int playerIndex) { return playersLosingNextTurn.contains(playerIndex); }

    /** Returns true once for a player who loses this turn, and clears the penalty. */
    boolean takeLostTurn(int playerIndex) { return playersLosingNextTurn.remove(playerIndex); }

    /** A new turn starts: everything that belonged to the previous player's turn is cleared. */
    void startNewTurn() {
        consecutiveSixes = 0;
        specialRollPending = false;
        extraRollOwed = false;
        turnForfeited = false;
    }
}
