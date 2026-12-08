package Model;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Defines the fixed geometry and movement routes of the Medium board.
 * Random special squares are added later by the board factory.
 */
final class MediumBoardLayout implements BoardLayout {
	private static final int SIZE = Difficulty.MEDIUM.boardSize();
	private static final List<Position> OUTER_TRACK = BoardGeometry.createRing(SIZE, 0);
	private static final List<Position> INNER_TRACK = BoardGeometry.createCrossTrack(1);
    private static final Map<PlayerColor, Position> STARTS = Map.of(
    		PlayerColor.RED, new Position(0, 0), PlayerColor.GREEN, new Position(0, 16),
    		PlayerColor.YELLOW, new Position(16, 16), PlayerColor.BLUE, new Position(16, 0));
    private static final Map<PlayerColor, Position> OUTER_ARROWS = Map.of(
    		PlayerColor.RED, new Position(7, 0), PlayerColor.GREEN, new Position(0, 9), 
    		PlayerColor.YELLOW, new Position(9, 16), PlayerColor.BLUE, new Position(16, 7));
    private static final Map<PlayerColor, Position> INNER_ENTRIES = Map.of(
    		PlayerColor.RED, new Position(7, 1), PlayerColor.GREEN, new Position(1, 9), 
    		PlayerColor.YELLOW, new Position(9, 15), PlayerColor.BLUE, new Position(15, 7));
    private static final Map<PlayerColor, Position> INNER_ARROWS = Map.of(
    		PlayerColor.RED, new Position(8, 1), PlayerColor.GREEN, new Position(1, 8), 
    		PlayerColor.YELLOW, new Position(8, 15), PlayerColor.BLUE, new Position(15, 8));
    private static final Map<PlayerColor, List<Position>> HOME_PATHS = Map.of(
            PlayerColor.RED, BoardGeometry.line(8, 2, 0, 1), PlayerColor.GREEN, BoardGeometry.line(2, 8, 1, 0),
            PlayerColor.YELLOW, BoardGeometry.line(8, 14, 0, -1), PlayerColor.BLUE, BoardGeometry.line(14, 8, -1, 0));
    private static final Map<PlayerColor, Position> CASTLES = Map.of(
    		PlayerColor.RED, new Position(1, 1), PlayerColor.GREEN, new Position(1, 10), 
    		PlayerColor.YELLOW, new Position(10, 10), PlayerColor.BLUE, new Position(10, 1));
    private static final Map<PlayerColor, Position> COLORED_INNER = Map.of(
    		PlayerColor.RED, new Position(7, 2), PlayerColor.GREEN, new Position(2, 9), 
    		PlayerColor.YELLOW, new Position(9, 14), PlayerColor.BLUE, new Position(14, 7));
    private static final Position CENTER = new Position(7, 7);
    private static final Map<Position, Cell> FIXED_CELLS = createFixedCells();
    private static final Map<PlayerColor, List<Position>> ROUTES = createRoutes();

    @Override
    public Map<Position, Cell> fixedCells() {
        return FIXED_CELLS;
    }

    @Override
    public Map<PlayerColor, List<Position>> routes() {
        return ROUTES;
    }

    @Override
    public Map<PlayerColor, Position> castleCorners() {
        return CASTLES;
    }

    @Override
    public Position centerCorner() {
        return CENTER;
    }

    /**
     * Creates the fixed board cells without random special squares.
     */
    private static Map<Position, Cell> createFixedCells() {
        Map<Position, Cell> cells = new LinkedHashMap<>();
        for (Position position : OUTER_TRACK) {
            cells.put(position, Cell.REGULAR);
        }
        for (Position position : INNER_TRACK) {
            cells.put(position, Cell.REGULAR);
        }
        for (PlayerColor color : PlayerColor.values()) {
            for (Position position : HOME_PATHS.get(color)) {
                cells.put(position, new Cell(CellType.HOME, color));
            }
            cells.put(STARTS.get(color), new Cell(CellType.START, color));
            cells.put(OUTER_ARROWS.get(color), new Cell(CellType.ARROW, color));
            cells.put(INNER_ARROWS.get(color), new Cell(CellType.ARROW, color));
            cells.put(COLORED_INNER.get(color), new Cell(CellType.REGULAR, color));
        }
        return Collections.unmodifiableMap(cells);
    }
	
	/**
	 * Builds each player's clockwise route through the outer and inner tracks,
	 * followed by the personal home path.
	 */
	private static Map<PlayerColor, List<Position>> createRoutes() {
	    Map<PlayerColor, List<Position>> routes = new EnumMap<>(PlayerColor.class);
	
	    for (PlayerColor color : PlayerColor.values()) {
	        List<Position> route = new ArrayList<>();
	
	        BoardGeometry.appendSegment(route, OUTER_TRACK, STARTS.get(color), OUTER_ARROWS.get(color));
	
	        int innerRouteStart = route.size();
	
	        BoardGeometry.appendSegment(route, INNER_TRACK, INNER_ENTRIES.get(color), INNER_ARROWS.get(color));
	
	        if (route.size() - innerRouteStart != INNER_TRACK.size()) {
	            throw new IllegalStateException("Invalid inner track segment for " + color);
	        }
	
	        route.addAll(HOME_PATHS.get(color));
	        routes.put(color, List.copyOf(route));
	    }
	
	    return Collections.unmodifiableMap(routes);
	}
}