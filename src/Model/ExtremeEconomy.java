package Model;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/** Owns the coin balances and records processed monetary events for one Extreme game. */
public final class ExtremeEconomy {

    public static final int STARTING_BALANCE = 100;

    private final int[] balances;
    private final Set<String> processedEvents = new HashSet<>();

    /** Initialize a fresh game with 100 coins for each of its two to four players. */
    ExtremeEconomy(int playerCount) {
        if (playerCount < 2 || playerCount > 4) {
            throw new IllegalArgumentException("Extreme requires two to four players");
        }
        balances = new int[playerCount];
        Arrays.fill(balances, STARTING_BALANCE);
    }

    /** Return a player's current balance without allowing the caller to change it. */
    public synchronized int balanceOf(int playerIndex) {
        validatePlayer(playerIndex);
        return balances[playerIndex];
    }

    /** Check whether a player has enough coins for the full card price. */
    public synchronized boolean canAfford(int playerIndex, ExtremeCard card) {
        Objects.requireNonNull(card, "card");
        return balanceOf(playerIndex) >= card.price();
    }

    /** Check balance and transaction identity before the engine applies a card. */
    synchronized boolean canPurchase(int playerIndex, ExtremeCard card, String eventId) {
        validateEventId(eventId);
        return canAfford(playerIndex, card) && !processedEvents.contains(eventId);
    }

    /** Charge an approved card purchase once, or leave the balance unchanged if rejected. */
    synchronized boolean tryPurchase(int playerIndex, ExtremeCard card, String eventId) {
        if (!canPurchase(playerIndex, card, eventId)) {
            return false;
        }
        balances[playerIndex] -= card.price();
        processedEvents.add(eventId);
        return true;
    }

    /** Credit a positive reward exactly once for the supplied monetary event. */
    synchronized boolean credit(int playerIndex, int amount, String eventId) {
        validateTransaction(playerIndex, amount, eventId);
        if (processedEvents.contains(eventId)) {
            return false;
        }
        balances[playerIndex] = Math.addExact(balances[playerIndex], amount);
        processedEvents.add(eventId);
        return true;
    }

    /** Charge a penalty up to the player's available balance, never below zero. */
    synchronized boolean applyPenalty(int playerIndex, int amount, String eventId) {
        validateTransaction(playerIndex, amount, eventId);
        if (processedEvents.contains(eventId)) {
            return false;
        }
        balances[playerIndex] -= Math.min(amount, balances[playerIndex]);
        processedEvents.add(eventId);
        return true;
    }

    /** Reject a player index that does not belong to the current game. */
    private void validatePlayer(int playerIndex) {
        if (playerIndex < 0 || playerIndex >= balances.length) {
            throw new IllegalArgumentException("Invalid player index: " + playerIndex);
        }
    }

    /** Require a stable, non-blank identifier shared by retries of the same event. */
    private static void validateEventId(String eventId) {
        if (eventId == null || eventId.isBlank()) {
            throw new IllegalArgumentException("Monetary event requires a unique ID");
        }
    }

    /** Validate a monetary event before changing any state. */
    private void validateTransaction(int playerIndex, int amount, String eventId) {
        validatePlayer(playerIndex);
        validateEventId(eventId);
        if (amount <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
    }
}
