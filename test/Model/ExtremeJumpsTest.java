package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.geom.Line2D;
import java.util.*;
import org.junit.jupiter.api.Test;

class ExtremeJumpsTest {
    private static Board board(int seed) {
        return BoardFactory.create(Difficulty.EXTREME, new Random(seed));
    }

    @Test
    void layoutsHaveEightLegalLinksAndKeepAllSpecialSquares() {
        for (int seed = 0; seed < 200; seed++) {
            Board b = board(seed);
            assertEquals(8, b.jumps().size());
            assertEquals(12, b.count(CellType.SAFE));
            assertEquals(3, b.count(CellType.SURPRISE));
            assertEquals(3, b.count(CellType.QUESTION_EASY));
            assertEquals(3, b.count(CellType.QUESTION_MEDIUM));
            assertEquals(3, b.count(CellType.QUESTION_HARD));
            Set<Position> used = new HashSet<>();
            List<Line2D> lines = new ArrayList<>();
            int straight = 0;
            for (Jump j : b.jumps()) {
                Position a = j.entry(), z = j.target();
                assertEquals(j, b.jumpFrom(a));
                assertNull(b.jumpFrom(z));
                assertTrue(used.add(a));
                assertTrue(used.add(z));
                assertEquals(Cell.REGULAR, b.cellAt(a));
                assertEquals(Cell.REGULAR, b.cellAt(z));
                if (a.row() == z.row() || a.col() == z.col()) straight++;
                Line2D segment = new Line2D.Double(a.col(), a.row(), z.col(), z.row());
                for (Line2D line : lines) assertFalse(line.intersectsLine(segment));
                lines.add(segment);
                for (PlayerColor color : PlayerColor.values()) {
                    int from = b.route(color).indexOf(a);
                    int to = b.route(color).indexOf(z);
                    assertTrue(from >= 0 && to >= 0 && from < b.homePathStart() && to < b.homePathStart());
                    assertEquals(j.signedSteps(), to - from);
                }
            }
            assertEquals(4, straight);
            for (Jump.Kind type : Jump.Kind.values()) {
                for (int length : List.of(4, 6)) {
                    assertEquals(2, b.jumps().stream()
                            .filter(j -> j.kind() == type && j.length() == length).count());
                }
            }
        }
    }

    @Test
    void layoutsAreRepeatableAndImmutable() {
        Board a = board(42);
        assertEquals(List.copyOf(a.jumps()), List.copyOf(board(42).jumps()));
        assertEquals(a.cells(), board(42).cells());
        Set<List<Jump>> layouts = new HashSet<>();
        for (int seed = 0; seed < 30; seed++) layouts.add(List.copyOf(board(seed).jumps()));
        assertTrue(layouts.size() > 1);
        assertThrows(UnsupportedOperationException.class, () -> a.jumps().clear());
    }

    @Test
    void originalLevelsHaveNoJumps() {
        for (Difficulty d : List.of(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD)) {
            assertTrue(BoardFactory.create(d, new Random(42)).jumps().isEmpty());
        }
    }

    private static GameEngine game(Board b) {
        return ExtremeTestSupport.engine(b, 2, 1, 2);
    }

    @Test
    void allJumpsResolveAfterOneStepAndPassTurnOnce() {
        Board b = board(17);
        for (Jump j : b.jumps()) {
            GameEngine engine = game(b);
            GameState s = engine.state();
            Piece mover = s.piece(0);
            int entry = b.route(mover.color()).indexOf(j.entry());
            mover.moveTo(entry - 1);
            List<Move> events = new ArrayList<>();
            engine.addListener(new GameListener() {
                @Override public void onPieceMoved(Move m) { events.add(m); }
            });
            engine.rollDice();
            assertTrue(engine.movePiece(mover.id()));
            assertEquals(j.target(), s.positionOf(mover));
            assertEquals(1, s.currentPlayerIndex());
            assertEquals(2, events.size());
            assertFalse(events.get(0).jump());
            assertTrue(events.get(1).jump());
            assertEquals(j.signedSteps(), events.get(1).steps());
        }
    }

    @Test
    void opponentsBlockTheWholeJumpButOwnPiecesDoNot() {
        Board b = board(35);
        for (Jump j : b.jumps()) {
            GameState s = game(b).state();
            Piece mover = s.piece(0);
            int entry = b.route(mover.color()).indexOf(j.entry());
            mover.moveTo(entry);
            for (int offset : List.of(1, j.length())) {
                int step = entry + offset * Integer.signum(j.signedSteps());
                Position pos = b.positionOf(mover.color(), step);
                int enemyStep = b.route(s.piece(4).color()).indexOf(pos);
                assertTrue(enemyStep >= 0);
                s.piece(4).moveTo(enemyStep);
                s.piece(5).moveTo(enemyStep);
                assertTrue(JumpRules.follow(s, mover, j).isEmpty());
                assertEquals(entry, mover.step());
                s.piece(4).returnToCastle();
                s.piece(5).returnToCastle();
                s.piece(1).moveTo(step);
                s.piece(2).moveTo(step);
                assertTrue(JumpRules.follow(s, mover, j).isPresent());
            }
        }
    }

    @Test
    void capturesAtBothEndsReturnBothOpponentsToCastle() {
        Board b = board(23);
        GameEngine engine = game(b);
        GameState s = engine.state();
        Jump j = b.jumps().iterator().next();
        s.piece(0).moveTo(b.route(s.piece(0).color()).indexOf(j.entry()) - 1);
        s.piece(4).moveTo(b.route(s.piece(4).color()).indexOf(j.entry()));
        s.piece(5).moveTo(b.route(s.piece(4).color()).indexOf(j.target()));
        engine.rollDice();
        assertTrue(engine.movePiece(0));
        assertTrue(s.piece(4).isInCastle());
        assertTrue(s.piece(5).isInCastle());
        assertEquals(j.target(), s.positionOf(s.piece(0)));
    }
}
