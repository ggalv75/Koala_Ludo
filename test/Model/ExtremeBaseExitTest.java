package Model;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ExtremeBaseExitTest {

    private GameState state(Difficulty difficulty) {
        return new GameState(BoardFactory.create(difficulty, new Random(42)),
                List.of(new Player(0, "Diana", PlayerColor.RED),
                        new Player(1, "Omer", PlayerColor.BLUE)));
    }

    private int enemyStepAtStart(GameState state) {
        Position start = state.board().positionOf(PlayerColor.RED, 0);
        int step = state.board().route(PlayerColor.BLUE).indexOf(start);
        assertTrue(step >= 0);
        return step;
    }

    @Test
    void eligibleCastlePiecesCanLeaveBeforeFirstThrowWithoutSix() {
        GameState state = state(Difficulty.EXTREME);
        assertEquals(4, ExtremeBaseExit.eligibleMoves(state).size());
        Move release = ExtremeBaseExit.prepare(state, 0).orElseThrow();
        assertTrue(release.release());
        assertEquals(Piece.IN_CASTLE, release.fromStep());
        assertEquals(0, release.toStep());
        assertTrue(state.piece(0).isInCastle());
        assertNull(state.lastRoll());
    }

    @Test
    void otherLevelsNeverOfferTheCard() {
        for (Difficulty level : List.of(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD)) {
            assertTrue(ExtremeBaseExit.eligibleMoves(state(level)).isEmpty());
        }
    }

    @Test
    void cannotReleaseAnEnemyOrPieceAlreadyOnBoard() {
        GameState state = state(Difficulty.EXTREME);
        state.piece(0).moveTo(2);
        assertTrue(ExtremeBaseExit.prepare(state, 0).isEmpty());
        assertTrue(ExtremeBaseExit.prepare(state, 4).isEmpty());
        assertTrue(ExtremeBaseExit.prepare(state, 999).isEmpty());
    }

    @Test
    void enemyDoubleBlockAtStartRejectsRelease() {
        GameState state = state(Difficulty.EXTREME);
        int step = enemyStepAtStart(state);
        state.piece(4).moveTo(step);
        state.piece(5).moveTo(step);
        assertTrue(ExtremeBaseExit.eligibleMoves(state).isEmpty());
    }

    @Test
    void ownDoubleBlockAtStartDoesNotRejectRelease() {
        GameState state = state(Difficulty.EXTREME);
        state.piece(0).moveTo(0);
        state.piece(1).moveTo(0);
        assertTrue(ExtremeBaseExit.prepare(state, 2).isPresent());
    }

    @Test
    void singleEnemyCanShareStartWithoutCaptureOrEndingTurn() {
        GameState state = state(Difficulty.EXTREME);
        int step = enemyStepAtStart(state);
        state.piece(4).moveTo(step);
        assertTrue(ExtremeBaseExit.activate(state, 0,
                move -> ExtremeBaseExit.commitWithoutLanding(state, move)));
        assertEquals(0, state.piece(0).step());
        assertEquals(step, state.piece(4).step());
        assertEquals(0, state.currentPlayerIndex());
        assertEquals(GameState.Phase.WAITING_FOR_ROLL, state.phase());
        assertNull(state.lastRoll());
    }

    @Test
    void revalidatesAfterAPreviouslyLegalSelectionBecomesBlocked() {
        GameState state = state(Difficulty.EXTREME);
        Move move = ExtremeBaseExit.prepare(state, 0).orElseThrow();
        int step = enemyStepAtStart(state);
        state.piece(4).moveTo(step);
        state.piece(5).moveTo(step);
        assertFalse(ExtremeBaseExit.commitWithoutLanding(state, move));
        assertTrue(state.piece(0).isInCastle());
    }

    @Test
    void cardIsUnavailableAfterRollOrDuringQuestion() {
        GameState state = state(Difficulty.EXTREME);
        state.setPhase(GameState.Phase.WAITING_FOR_MOVE);
        assertTrue(ExtremeBaseExit.eligibleMoves(state).isEmpty());
        state.setPhase(GameState.Phase.WAITING_FOR_QUESTION_ANSWER);
        assertTrue(ExtremeBaseExit.eligibleMoves(state).isEmpty());
    }

    @Test
    void engineRejectionDoesNotMoveThePiece() {
        GameState state = state(Difficulty.EXTREME);
        assertFalse(ExtremeBaseExit.activate(state, 0, move -> false));
        assertTrue(state.piece(0).isInCastle());
    }
}
