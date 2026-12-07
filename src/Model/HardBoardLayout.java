package Model;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Defines the fixed geometry and color-specific movement routes of the Hard board.
 * Extends the Medium board geometry with an additional 72-square outer track.
 * Random special squares are assigned separately by BoardFactory.
 */
final class HardBoardLayout implements BoardLayout {
    private static final int SIZE = 19;
    /** The three shared tracks containing 72, 64 and 52 squares, respectively. */
    private static final List<Position> OUTER_TRACK = createRing(0);
    private static final List<Position> MIDDLE_TRACK = createRing(1);
    private static final List<Position> INNER_TRACK = createInnerTrack();

    /** Fixed starting positions on the four corners of the outer track. */
    private static final Map<PlayerColor, Position> STARTS = Map.of(PlayerColor.RED, new Position(0, 0), PlayerColor.GREEN, new Position(0, 18),
            PlayerColor.YELLOW, new Position(18, 18), PlayerColor.BLUE, new Position(18, 0));

    /** Transition arrows from the outer track to the middle track. */
    private static final Map<PlayerColor, Position> OUTER_ARROWS = Map.of(PlayerColor.RED, new Position(7, 0), PlayerColor.GREEN, new Position(0, 11),
            PlayerColor.YELLOW, new Position(11, 18), PlayerColor.BLUE, new Position(18, 7));

    /** First positions on the middle track after leaving the outer track. */
    private static final Map<PlayerColor, Position> MIDDLE_ENTRIES = Map.of(PlayerColor.RED, new Position(7, 1), PlayerColor.GREEN, new Position(1, 11),
            PlayerColor.YELLOW, new Position(11, 17), PlayerColor.BLUE, new Position(17, 7));

    /** Transition arrows from the middle track to the inner track */
    private static final Map<PlayerColor, Position> MIDDLE_ARROWS = Map.of(PlayerColor.RED, new Position(8, 1), PlayerColor.GREEN, new Position(1, 10),
            PlayerColor.YELLOW, new Position(10, 17), PlayerColor.BLUE, new Position(17, 8));

    /** First positions on the inner track after leaving the middle track. */
    private static final Map<PlayerColor, Position> INNER_ENTRIES = Map.of(PlayerColor.RED, new Position(8, 2), PlayerColor.GREEN, new Position(2, 10),
            PlayerColor.YELLOW, new Position(10, 16), PlayerColor.BLUE, new Position(16, 8));

    /** Transition arrows from the inner track to the personal home paths. */
    private static final Map<PlayerColor, Position> INNER_ARROWS = Map.of(PlayerColor.RED, new Position(9, 2), PlayerColor.GREEN, new Position(2, 9),
            PlayerColor.YELLOW, new Position(9, 16), PlayerColor.BLUE, new Position(16, 9));

    /**
     * Colored regular cells corresponding to the original Easy starting positions.
     * Preserves the Medium board's visual convention without granting capture protection.
     */
    private static final Map<PlayerColor, Position> COLORED_INNER = Map.of(PlayerColor.RED, new Position(8, 3), PlayerColor.GREEN, new Position(3, 10),
            PlayerColor.YELLOW, new Position(10, 15), PlayerColor.BLUE, new Position(15, 8));

    /** Five physical home cells per color; the center finish is represented separately. */
    private static final Map<PlayerColor, List<Position>> HOME_PATHS = Map.of(PlayerColor.RED, line(9, 3, 0, 1), PlayerColor.GREEN, line(3, 9, 1, 0),
            PlayerColor.YELLOW, line(9, 15, 0, -1), PlayerColor.BLUE, line(15, 9, -1, 0));

    private static final Map<PlayerColor, Position> CASTLES = Map.of(PlayerColor.RED, new Position(2, 2), PlayerColor.GREEN, new Position(2, 11),
            PlayerColor.YELLOW, new Position(11, 11), PlayerColor.BLUE, new Position(11, 2));
    
    private static final Position CENTER = new Position(8, 8);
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
     * Creates the fixed shared-track and home cells,
     * including starting positions, transition arrows and colored regular cells.
     * Random special squares are assigned later by BoardFactory.
     */
    private static Map<Position, Cell> createFixedCells() {
        Map<Position, Cell> cells = new LinkedHashMap<>();

        for (Position position : OUTER_TRACK) {
            cells.put(position, Cell.REGULAR);
        }

        for (Position position : MIDDLE_TRACK) {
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
            cells.put(MIDDLE_ARROWS.get(color), new Cell(CellType.ARROW, color));
            cells.put(INNER_ARROWS.get(color), new Cell(CellType.ARROW, color));
            cells.put(COLORED_INNER.get(color), new Cell(CellType.REGULAR, color));
        }

        return Collections.unmodifiableMap(cells);
    }

    /**
     * Builds a clockwise movement route for each player color,
     * passing through the outer, middle and inner tracks in sequence
     * before entering the player's personal home path.
     */
    private static Map<PlayerColor, List<Position>> createRoutes() {
        Map<PlayerColor, List<Position>> routes = new EnumMap<>(PlayerColor.class);

        for (PlayerColor color : PlayerColor.values()) {
            List<Position> route = new ArrayList<>();

            appendSegment(route, OUTER_TRACK, STARTS.get(color), OUTER_ARROWS.get(color));
            appendSegment(route, MIDDLE_TRACK, MIDDLE_ENTRIES.get(color), MIDDLE_ARROWS.get(color));
            appendSegment(route, INNER_TRACK, INNER_ENTRIES.get(color), INNER_ARROWS.get(color));

            route.addAll(HOME_PATHS.get(color));
            routes.put(color, List.copyOf(route));
        }

        return Collections.unmodifiableMap(routes);
    }

    /**
     * Appends a clockwise segment of a circular track to the player's route.
     * Includes both endpoints and wraps around the track when necessary.
     */
    private static void appendSegment(List<Position> route, List<Position> track, Position start, Position end) {
        int startIndex = track.indexOf(start);
        int endIndex = track.indexOf(end);

        if (startIndex < 0 || endIndex < 0) {
            throw new IllegalStateException("Missing Hard track position");
        }

        int steps = Math.floorMod(endIndex - startIndex, track.size());

        for (int step = 0; step <= steps; step++) {
            route.add(track.get((startIndex + step) % track.size()));
        }
    }

    /**
     * Creates a clockwise square perimeter at the specified inset.
     * Inset 0 produces the 72-square outer track;
     * inset 1 produces the 64-square middle track.
     */
    private static List<Position> createRing(int inset) {
        int last = SIZE - 1 - inset;
        List<Position> track = new ArrayList<>();

        // Top edge
        for (int col = inset; col <= last; col++) {
            track.add(new Position(inset, col));
        }

        // Right edge
        for (int row = inset + 1; row <= last; row++) {
            track.add(new Position(row, last));
        }

        // Bottom edge
        for (int col = last - 1; col >= inset; col--) {
            track.add(new Position(last, col));
        }

        // Left edge
        for (int row = last - 1; row > inset; row--) {
            track.add(new Position(row, inset));
        }

        return List.copyOf(track);
    }

    /**
     * Creates the 52-square clockwise cross-shaped track
     * using the Medium board geometry shifted by one row and one column.
     */
    private static List<Position> createInnerTrack() {
        List<Position> track = new ArrayList<>(52);

        for (int col = 3; col <= 7; col++) {
            track.add(new Position(8, col));
        }

        for (int row = 7; row >= 2; row--) {
            track.add(new Position(row, 8));
        }

        track.add(new Position(2, 9));

        for (int row = 2; row <= 7; row++) {
            track.add(new Position(row, 10));
        }

        for (int col = 11; col <= 16; col++) {
            track.add(new Position(8, col));
        }

        track.add(new Position(9, 16));

        for (int col = 16; col >= 11; col--) {
            track.add(new Position(10, col));
        }

        for (int row = 11; row <= 16; row++) {
            track.add(new Position(row, 10));
        }

        track.add(new Position(16, 9));

        for (int row = 16; row >= 11; row--) {
            track.add(new Position(row, 8));
        }

        for (int col = 7; col >= 2; col--) {
            track.add(new Position(10, col));
        }

        track.add(new Position(9, 2));
        track.add(new Position(8, 2));

        return List.copyOf(track);
    }

    /**
     * Generates five consecutive home-path positions
     * from a starting coordinate and movement direction.
     * The final center position is handled separately by Board.
     */
    private static List<Position> line(int row, int col, int rowStep, int colStep) {
        List<Position> positions = new ArrayList<>(5);

        for (int i = 0; i < 5; i++) {
            positions.add(new Position(row + i * rowStep, col + i * colStep));
        }

        return List.copyOf(positions);
    }
}
