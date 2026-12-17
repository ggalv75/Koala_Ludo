package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * FR-48: the game is timed "from showing the board until the end of the game". Time spent before
 * the board appears (loading the question bank, building the board) is not part of the game.
 * Owner: Gal.
 */
class BoardShownClockTest {

    @Test
    @DisplayName("FR-48: time before the board is shown is not counted")
    void timeBeforeTheBoardIsShownIsNotCounted() {
        TestSupport.ManualClock time = new TestSupport.ManualClock();
        GameEngine engine = TestSupport.newEngine(2, time, 3);
        time.advance(Duration.ofSeconds(40));   // loading the questions and building the board

        engine.boardShown();
        time.advance(Duration.ofSeconds(10));

        assertEquals(10, engine.elapsedSeconds());
    }

    @Test
    @DisplayName("FR-48: showing the board a second time does not restart the clock")
    void secondCallDoesNotRestart() {
        TestSupport.ManualClock time = new TestSupport.ManualClock();
        GameEngine engine = TestSupport.newEngine(2, time, 3);
        engine.boardShown();
        time.advance(Duration.ofSeconds(10));

        engine.boardShown();
        time.advance(Duration.ofSeconds(5));

        assertEquals(15, engine.elapsedSeconds());
    }

    @Test
    @DisplayName("FR-48: after the first throw the game time is never restarted")
    void callAfterTheFirstThrowIsIgnored() {
        TestSupport.ManualClock time = new TestSupport.ManualClock();
        GameEngine engine = TestSupport.newEngine(2, time, 3);
        time.advance(Duration.ofSeconds(30));
        engine.rollDice();

        engine.boardShown();

        assertEquals(30, engine.elapsedSeconds());
    }

    @Test
    @DisplayName("FR-48, FR-51: the saved duration starts when the board was shown")
    void resultDurationStartsAtTheBoard() {
        TestSupport.ManualClock time = new TestSupport.ManualClock();
        GameEngine engine = TestSupport.newEngine(2, time, 1);
        GameState state = engine.state();
        int finish = state.board().finishStep();
        for (Piece piece : state.piecesOf(state.players().get(0))) piece.moveTo(finish);
        state.piecesOf(state.players().get(0)).get(3).moveTo(finish - 1);
        time.advance(Duration.ofSeconds(25));   // before the board is shown

        engine.boardShown();
        time.advance(Duration.ofSeconds(100));
        engine.rollDice();
        engine.movePiece(3);

        assertEquals(GameState.Phase.GAME_OVER, state.phase());
        assertEquals(100, state.result().durationSeconds());
    }

    @Test
    @DisplayName("FR-48: a stopped clock is not restarted")
    void stoppedClockIsNotRestarted() {
        TestSupport.ManualClock time = new TestSupport.ManualClock();
        GameClock clock = new GameClock(time);
        time.advance(Duration.ofSeconds(20));
        clock.stop();

        clock.restart();
        time.advance(Duration.ofSeconds(20));

        assertEquals(20, clock.elapsedSeconds());
    }
}
