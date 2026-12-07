package Model;
import static org.junit.jupiter.api.Assertions.*;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the Hard board's fixed geometry, cell configuration
 * and movement route structure.
 * Validates selected aspects of FR-07–FR-10.
 */
class HardBoardLayoutTest {

    private final HardBoardLayout layout = new HardBoardLayout();

    @Test
    void testSharedTrackSquareCount() {
        long count = layout.fixedCells().values().stream().filter(cell -> cell.type() != CellType.HOME).count();

        assertEquals(188, count);
    }

    @Test
    void testTotalFixedCellCount() {
        assertEquals(208, layout.fixedCells().size());
    }

    @Test
    void testStartSquareCount() {
        long count = layout.fixedCells().values().stream().filter(cell -> cell.type() == CellType.START).count();

        assertEquals(4, count);
    }

    @Test
    void testStartSquarePositions() {
        Map<PlayerColor, Position> expected = Map.of(PlayerColor.RED, new Position(0, 0), PlayerColor.GREEN, new Position(0, 18),
                PlayerColor.YELLOW, new Position(18, 18), PlayerColor.BLUE, new Position(18, 0));

        for (PlayerColor color : PlayerColor.values()) {
            assertEquals(new Cell(CellType.START, color), layout.fixedCells().get(expected.get(color)));
        }
    }

    @Test
    void testArrowSquareCount() {
        long count = layout.fixedCells().values().stream().filter(cell -> cell.type() == CellType.ARROW).count();

        assertEquals(12, count);
    }

    @Test
    void testThreeArrowsPerColor() {
        for (PlayerColor color : PlayerColor.values()) {
            long count = layout.fixedCells().values().stream().filter(cell -> cell.type() == CellType.ARROW && cell.color() == color).count();

            assertEquals(3, count);
        }
    }

    @Test
    void testCastlePositions() {
        Map<PlayerColor, Position> expected = Map.of(PlayerColor.RED, new Position(2, 2), PlayerColor.GREEN, new Position(2, 11),
                PlayerColor.YELLOW, new Position(11, 11), PlayerColor.BLUE, new Position(11, 2));

        assertEquals(expected, layout.castleCorners());
    }

    @Test
    void testCenterPosition() {
        assertEquals(new Position(8, 8), layout.centerCorner());
    }

    @Test
    void testHomePaths() {
        for (PlayerColor color : PlayerColor.values()) {
            List<Position> route = layout.routes().get(color);

            long count = layout.fixedCells().values().stream().filter(cell -> cell.type() == CellType.HOME && cell.color() == color).count();

            assertEquals(5, count);

            for (int i = route.size() - 5; i < route.size(); i++) {
                assertEquals(new Cell(CellType.HOME, color), layout.fixedCells().get(route.get(i)));
            }
        }
    }

    @Test
    void testColoredInnerSquares() {
        Map<PlayerColor, Position> expected = Map.of(PlayerColor.RED, new Position(8, 3), PlayerColor.GREEN, new Position(3, 10),
                PlayerColor.YELLOW, new Position(10, 15), PlayerColor.BLUE, new Position(15, 8));

        for (PlayerColor color : PlayerColor.values()) {
            assertEquals(new Cell(CellType.REGULAR, color), layout.fixedCells().get(expected.get(color)));
        }
    }

    @Test
    void testRouteLengths() {
        for (PlayerColor color : PlayerColor.values()) {
            assertEquals(187, layout.routes().get(color).size());
        }
    }

    @Test
    void testRoutesStartAtCorrectPosition() {
        for (PlayerColor color : PlayerColor.values()) {
            Position start = layout.routes().get(color).get(0);

            assertEquals(new Cell(CellType.START, color), layout.fixedCells().get(start));
        }
    }

    @Test
    void testRoutesHaveNoDuplicatePositions() {
        for (PlayerColor color : PlayerColor.values()) {
            List<Position> route = layout.routes().get(color);

            assertEquals(route.size(), new HashSet<>(route).size());
        }
    }

    @Test
    void testRouteContinuity() {
        for (PlayerColor color : PlayerColor.values()) {
            List<Position> route = layout.routes().get(color);

            for (int i = 1; i < route.size(); i++) {
                Position previous = route.get(i - 1);
                Position current = route.get(i);

                int rowDiff = Math.abs(current.row() - previous.row());
                int colDiff = Math.abs(current.col() - previous.col());

                assertEquals(1, Math.max(rowDiff, colDiff), "Invalid transition: " + previous + " -> " + current);
            }
        }
    }

    @Test
    void testRoutesContainOnlyExistingCells() {
        for (PlayerColor color : PlayerColor.values()) {
            for (Position position : layout.routes().get(color)) {
                assertTrue(layout.fixedCells().containsKey(position));
            }
        }
    }

    @Test
    void testAllPositionsWithinBoardBounds() {
        for (Position position : layout.fixedCells().keySet()) {
            assertTrue(position.row() >= 0 && position.row() < 19);
            assertTrue(position.col() >= 0 && position.col() < 19);
        }
    }
}
