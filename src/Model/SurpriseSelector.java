package Model;

import java.util.Objects;
import java.util.Random;

/** Draws a surprise according to the selected difficulty. */
public final class SurpriseSelector {
    private final Random random;

    /** Create a selector for normal gameplay. */
    public SurpriseSelector() {
        this(new Random());
    }

    /** Inject the random source so tests can verify every outcome reliably. */
    public SurpriseSelector(Random random) {
        this.random = Objects.requireNonNull(random);
    }

    /** Draw using the original probabilities. */
    public SurpriseType draw() {
        int ticket = random.nextInt(100);
        int cumulativeWeight = 0;

        for (SurpriseType type : SurpriseType.values()) {
            cumulativeWeight += type.probabilityPercent();
            if (ticket < cumulativeWeight) {
                return type;
            }
        }

        throw new IllegalStateException(
                "Surprise probabilities must cover all 100 tickets.");
    }

    /** Draw using Extreme probabilities only when the game is on Extreme. */
    public SurpriseType draw(Difficulty difficulty) {
        Objects.requireNonNull(difficulty, "difficulty");

        if (!difficulty.hasCards()) {
            return draw();
        }

        int ticket = random.nextInt(100);

        if (ticket < 25) {
            return SurpriseType.WIN_50_COINS;
        }
        if (ticket < 40) {
            return SurpriseType.WIN_30_COINS;
        }
        if (ticket < 55) {
            return SurpriseType.LOSE_30_COINS;
        }
        if (ticket < 70) {
            return SurpriseType.MOVE_BACKWARD_THREE;
        }
        if (ticket < 80) {
            return SurpriseType.LOSE_NEXT_TURN;
        }
        if (ticket < 90) {
            return SurpriseType.RETURN_TO_CASTLE;
        }
        return SurpriseType.ULTRA_BOOST_ROLL;
    }
}