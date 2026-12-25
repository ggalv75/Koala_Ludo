
package Model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Verifies Extreme clock initialization and preserves
 * the original difficulty levels' clock behavior (FR-48).
 */
class ExtremeGameClockTest {

    private GameEngine createEngine(Difficulty difficulty,
            TestSupport.ManualClock clock) {
        return new GameEngine(
                difficulty,
                List.of("Omer", "Gal"),
                List.of(PlayerColor.values()).subList(0, 2),
                new Random(TestSupport.BOARD_SEED),
                new Dice(new TestSupport.ScriptedRandom(6)),
                clock);
    }

    @Test
    @DisplayName("Extreme: the clock remains at zero during onboarding")
    void clockRemainsZeroBeforeBoardShown() {
        TestSupport.ManualClock clock = new TestSupport.ManualClock();
        GameEngine engine = createEngine(Difficulty.EXTREME, clock);
        assertEquals(0, engine.elapsedSeconds());
        clock.advance(Duration.ofSeconds(30));
        assertEquals(0, engine.elapsedSeconds());
    }

    @Test
    @DisplayName("Extreme: onboarding time is excluded from game duration")
    void clockStartsAfterBoardShown() {
        TestSupport.ManualClock clock = new TestSupport.ManualClock();
        GameEngine engine = createEngine(Difficulty.EXTREME, clock);
        clock.advance(Duration.ofSeconds(30));
        engine.boardShown();
        assertEquals(0, engine.elapsedSeconds());
        clock.advance(Duration.ofSeconds(15));
        assertEquals(15, engine.elapsedSeconds());
    }

    @Test
    @DisplayName("Extreme: repeated board initialization does not reset the clock")
    void repeatedBoardShownDoesNotResetClock() {
        TestSupport.ManualClock clock = new TestSupport.ManualClock();
        GameEngine engine = createEngine(Difficulty.EXTREME, clock);
        engine.boardShown();
        clock.advance(Duration.ofSeconds(20));
        engine.boardShown();
        assertEquals(20, engine.elapsedSeconds());
        clock.advance(Duration.ofSeconds(10));
        assertEquals(30, engine.elapsedSeconds());
    }

    @ParameterizedTest
    @EnumSource(value = Difficulty.class,
            names = {"EASY", "MEDIUM", "HARD"})
    @DisplayName("Regression: original difficulties preserve existing clock behavior")
    void originalDifficultiesKeepExistingClockBehavior(
            Difficulty difficulty) {
        TestSupport.ManualClock clock = new TestSupport.ManualClock();
        GameEngine engine = createEngine(difficulty, clock);
        clock.advance(Duration.ofSeconds(10));
        assertEquals(10, engine.elapsedSeconds());
        engine.boardShown();
        assertEquals(0, engine.elapsedSeconds());
        clock.advance(Duration.ofSeconds(20));
        assertEquals(20, engine.elapsedSeconds());
        engine.boardShown();
        assertEquals(20, engine.elapsedSeconds());
    }
}
