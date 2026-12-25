package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * The engine side of the Extreme card "base exit" (Koala-Extreme-Final, p. 1, 3 and 6): a piece leaves
 * the castle without a six, a capture or an event, and then the player rolls as usual. Owner: Gal (Extreme).
 */
class BaseExitTest {

    private static final int GAL = 0;
    private static final int DOR = 1;

    @Test
    @DisplayName("The piece goes to the start square, and the same piece may move with the usual throw")
    void pieceLeavesAndThePlayerRolls() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 3, 2);
        GameState state = engine.state();
        List<Move> published = new ArrayList<>();
        engine.addListener(new GameListener() {
            @Override
            public void onPieceMoved(Move move) { published.add(move); }
        });

        assertTrue(engine.releaseFromCastle(2));
        CardTurnRules.recordCardBought(state);

        assertEquals(0, state.piece(2).step());
        assertEquals(List.of(new Move(2, Piece.IN_CASTLE, 0, true, false)), published, "The View animates it");
        assertEquals(GameState.Phase.WAITING_FOR_ROLL, state.phase());
        assertEquals(GAL, state.currentPlayerIndex());
        assertEquals(0, state.consecutiveSixes());

        engine.rollDice();                          // 3 x (2 - 1)
        assertTrue(engine.movePiece(2));
        assertEquals(3, state.piece(2).step());
        assertEquals(DOR, state.currentPlayerIndex(), "The card earns no extra throw");
    }

    @Test
    @DisplayName("Acceptance, p. 6: the player's own Double Block on the start square is allowed")
    void ownBlockIsAllowed() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2);
        engine.state().piece(0).moveTo(0);
        engine.state().piece(1).moveTo(0);
        assertTrue(engine.releaseFromCastle(2));
    }

    @Test
    @DisplayName("Acceptance, p. 6: a rival's Double Block rejects the card; one rival piece stays, no capture")
    void rivalOnTheStartSquare() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2);
        GameState state = engine.state();
        Position start = state.board().positionOf(PlayerColor.RED, 0);
        Piece rival = ExtremeTestSupport.put(engine, DOR, 0, start);
        Piece second = ExtremeTestSupport.put(engine, DOR, 1, start);
        assertFalse(engine.releaseFromCastle(0));
        assertTrue(state.piece(0).isInCastle());

        second.returnToCastle();
        assertTrue(engine.releaseFromCastle(0));
        assertEquals(start, state.positionOf(rival));
    }

    @Test
    @DisplayName("Rejected: a piece on the board, a rival's piece, after a purchase, after the first throw")
    void rejectedPieces() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 6, 2);
        GameState state = engine.state();
        state.piece(0).moveTo(10);
        assertFalse(engine.releaseFromCastle(0));
        assertFalse(engine.releaseFromCastle(4));
        assertFalse(engine.releaseFromCastle(99));
        engine.rollDice();
        assertFalse(engine.releaseFromCastle(1));

        GameEngine bought = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2);
        CardTurnRules.recordCardBought(bought.state());
        assertFalse(bought.releaseFromCastle(0));
        assertTrue(bought.state().pieces().stream().allMatch(Piece::isInCastle));
    }

    @ParameterizedTest
    @DisplayName("Regression: a six is still needed at the three original levels")
    @EnumSource(value = Difficulty.class, names = "EXTREME", mode = EnumSource.Mode.EXCLUDE)
    void rejectedAtTheOriginalLevels(Difficulty difficulty) {
        GameEngine engine = ExtremeTestSupport.engine(difficulty, 2);
        assertFalse(engine.releaseFromCastle(0));
        assertTrue(engine.state().piece(0).isInCastle());
    }
}
