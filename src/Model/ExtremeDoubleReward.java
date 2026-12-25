package Model;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/** Manages the purchase, first-answer consumption and expiry of the double-reward card. */
final class ExtremeDoubleReward {

    /** The result of processing one question answer. */
    record AnswerOutcome(boolean accepted, boolean doubleRewardUsed, int coinsAwarded) {
        private static final AnswerOutcome IGNORED = new AnswerOutcome(false, false, 0);
    }

    private final ExtremeEconomy economy;
    private final ExtremeRewardRules rewards;
    private final Set<String> purchasedTurns = new HashSet<>();
    private final Set<String> closedTurns = new HashSet<>();
    private final Set<String> resolvedQuestions = new HashSet<>();

    private String activeTurnId;
    private int activePlayerIndex = -1;

    /** Keep the card state and its monetary effects within a single Extreme game. */
    ExtremeDoubleReward(ExtremeEconomy economy) {
        this.economy = Objects.requireNonNull(economy, "economy");
        this.rewards = new ExtremeRewardRules(economy);
    }

    /** Check whether the card is available before the current turn's first throw using EventIds.purchase() as turn ID. */
    synchronized boolean canPurchase(int playerIndex, String turnId,
                                     CardWindow window) {
        requireId(turnId, "turn");
        Objects.requireNonNull(window, "window");
        economy.balanceOf(playerIndex);
        return window == CardWindow.BEFORE_FIRST_THROW
                && activeTurnId == null
                && !purchasedTurns.contains(turnId)
                && !closedTurns.contains(turnId)
                && economy.canPurchase(playerIndex, ExtremeCard.DOUBLE_REWARD,
                        turnId);
    }

    /** Charge 15 coins and activate the card together, or leave all state unchanged. */
    synchronized boolean tryPurchase(int playerIndex, String turnId,
                                     CardWindow window) {
        if (!canPurchase(playerIndex, turnId, window)) {
            return false;
        }
        if (!economy.tryPurchase(playerIndex, ExtremeCard.DOUBLE_REWARD,
                turnId)) {
            return false;
        }
        purchasedTurns.add(turnId);
        activeTurnId = turnId;
        activePlayerIndex = playerIndex;
        return true;
    }

    /** Return whether the specified player has an unused double-reward effect in this turn. */
    synchronized boolean isActive(int playerIndex, String turnId) {
        return activeTurnId != null
                && activeTurnId.equals(turnId)
                && activePlayerIndex == playerIndex;
    }

    /** Process an answer once and consume the effect on the owner's first question, correct or not. */
    synchronized AnswerOutcome resolveAnswer(int playerIndex, String turnId,
                                             QuestionLevel level, boolean correct,
                                             String questionEventId) {
        requireId(turnId, "turn");
        requireId(questionEventId, "question");
        economy.balanceOf(playerIndex);
        Objects.requireNonNull(level, "level");

        if (closedTurns.contains(turnId) || resolvedQuestions.contains(questionEventId)) {
            return AnswerOutcome.IGNORED;
        }

        boolean doubled = isActive(playerIndex, turnId);
        int amount = 0;
        if (correct) {
            amount = ExtremeRewardRules.questionReward(level, doubled);
            if (!rewards.rewardQuestion(playerIndex, level, true, doubled, questionEventId)) {
                return AnswerOutcome.IGNORED;
            }
        }

        resolvedQuestions.add(questionEventId);
        if (doubled) {
            clearActive();
        }
        return new AnswerOutcome(true, doubled, amount);
    }

    /** Expire the effect at the end of its full turn, without refunding the purchase. */
    synchronized void endTurn(String turnId) {
        requireId(turnId, "turn");
        closedTurns.add(turnId);
        if (turnId.equals(activeTurnId)) {
            clearActive();
        }
    }

    /** Clear effect state but retain the purchase and event history for this game. */
    private void clearActive() {
        activeTurnId = null;
        activePlayerIndex = -1;
    }

    /** Require identifiers supplied by the engine to remain stable across repeated callbacks. */
    private static void requireId(String value, String kind) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing " + kind + " ID");
        }
    }
}
