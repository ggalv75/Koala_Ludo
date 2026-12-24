package Model;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;

/**
 * Abstract creator in the Factory Method design pattern.
 * Coordinates board creation using difficulty-specific layouts
 * and randomly places safe, question and surprise squares.
 */
public abstract class BoardFactory {
    protected BoardFactory() {}
    /**
     * Factory Method implemented by concrete creators to provide the appropriate board layout.
     */
    protected abstract BoardLayout createLayout();

    /** Default boards have no jumps and consume no additional random values. */
    protected List<Jump> createJumps(BoardLayout layout, Random random) {
        return List.of();
    }

    /**
     * Selects the concrete board factory according to the chosen difficulty
     * and returns a fully initialized board.
     */
    public static Board create(Difficulty difficulty, Random random) {
        Objects.requireNonNull(difficulty, "difficulty");
        Objects.requireNonNull(random, "random");

        BoardFactory factory = switch (difficulty) {
        case EASY -> new EasyBoardFactory();
        case MEDIUM -> new MediumBoardFactory();
        case HARD -> new HardBoardFactory();
        case EXTREME -> new ExtremeBoardFactory();
        };

        return factory.build(difficulty, random);
    }

    /**
      * Builds a board from its fixed layout, validates the shared track size
      * and places the required random special squares.
     */
    private Board build(Difficulty difficulty, Random random) {
        BoardLayout layout = createLayout();

        Map<Position, Cell> cells = new LinkedHashMap<>(layout.fixedCells());

        long trackCount = cells.values().stream().filter(cell -> cell.type() != CellType.HOME).count();

        if (trackCount != difficulty.trackSquares()) {
            throw new IllegalStateException("Invalid track size: " + trackCount);
        }

        List<Jump> jumps = createJumps(layout, random);

        // Only expose unreserved cells to the existing special-square placers.
        Map<Position, Cell> available = jumps.isEmpty() ? cells : new LinkedHashMap<>(cells);
        for (Jump jump : jumps) {
            available.remove(jump.entry());
            available.remove(jump.target());
        }
        placeRandomSquares(available, CellType.SAFE, difficulty.safeSquares(), random);
        placeRandomSquares(available, CellType.SURPRISE, difficulty.surpriseSquares(), random);
        QuestionSquarePlacer.place(available, difficulty.questionSquaresPerLevel(), random);
        if (available != cells) cells.putAll(available);

        return new Board(difficulty, cells, layout.routes(), layout.castleCorners(),
                layout.centerCorner(), jumps);
    }

    /**
     * Randomly places squares of the specified type on uncolored regular cells
     * without overwriting fixed or previously assigned special squares.
     */
    private static void placeRandomSquares(Map<Position, Cell> cells,CellType type,int count,Random random) {
        if (count == 0) return;

        List<Position> free = new ArrayList<>();

        for (Map.Entry<Position, Cell> entry : cells.entrySet()) {
            if (entry.getValue().type() == CellType.REGULAR && entry.getValue().color() == null) {
                free.add(entry.getKey());
            }
        }

        if (count < 0 || count > free.size()) {
            throw new IllegalArgumentException("Invalid " + type + " square count: " + count);
        }

        Collections.shuffle(free, random);

        for (int i = 0; i < count; i++) {
            cells.put(free.get(i), new Cell(type, null));
        }
    }
}
