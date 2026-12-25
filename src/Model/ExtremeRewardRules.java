package Model;

import java.util.Objects;

/** Defines the monetary rewards and penalties unique to Extreme mode. */
final class ExtremeRewardRules {

    static final int CAPTURE_REWARD = 30;
    static final int FINISH_REWARD = 50;
    static final int SURPRISE_SMALL_REWARD = 30;
    static final int SURPRISE_LARGE_REWARD = 50;
    static final int SURPRISE_PENALTY = 30;

    private final ExtremeEconomy economy;

    /** Bind reward rules to the economy of a single Extreme game. */
    ExtremeRewardRules(ExtremeEconomy economy) {
        this.economy = Objects.requireNonNull(economy, "economy");
    }

    /** Return the reward for a correct answer, including an approved double-reward effect. */
    static int questionReward(QuestionLevel level, boolean doubled) {
        Objects.requireNonNull(level, "level");
        int base = switch (level) {
            case EASY -> 20;
            case MEDIUM -> 35;
            case HARD -> 50;
        };
        return doubled ? 2 * base : base;
    }

    /** Grant coins only for a correct answer; repeated delivery cannot grant a second reward. */
    boolean rewardQuestion(int playerIndex, QuestionLevel level, boolean correct,
                           boolean doubled, String questionEventId) {
        String eventId = requireEventId(questionEventId);
        int reward = questionReward(level, doubled);
        if (!correct) {
            return false;
        }
        return economy.credit(playerIndex, reward, eventId);
    }

    /** Grant one capture reward per complete move, even if the move captures several pieces. */
    boolean rewardCapture(int playerIndex, String captureEventId) {
        return economy.credit(playerIndex, CAPTURE_REWARD, requireEventId(captureEventId));
    }

    /** Grant one reward per piece that reaches its actual finish position. */
    boolean rewardFinish(int playerIndex, String finishEventId) {
        return economy.credit(playerIndex, FINISH_REWARD, requireEventId(finishEventId));
    }

    /** Apply the monetary outcome of an already resolved surprise landing exactly once. */
    boolean applySurpriseCoins(int playerIndex, int coinChange, String surpriseEventId) {
        String eventId = requireEventId(surpriseEventId);
        return switch (coinChange) {
            case SURPRISE_SMALL_REWARD, SURPRISE_LARGE_REWARD ->
                    economy.credit(playerIndex, coinChange, eventId);
            case -SURPRISE_PENALTY ->
                    economy.applyPenalty(playerIndex, SURPRISE_PENALTY, eventId);
            default -> throw new IllegalArgumentException("Invalid Extreme surprise coin change: " + coinChange);
        };
    }

    /** Use the authoritative engine event ID unchanged. */
    private static String requireEventId(String sourceId) {
        if (sourceId == null || sourceId.isBlank()) {
            throw new IllegalArgumentException("Reward requires a valid event ID");
        }
        return sourceId;
    }
}
