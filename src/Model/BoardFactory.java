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
 * Supports board construction requirements
 */
public abstract class BoardFactory {
    protected BoardFactory() {}
    /**
     * Factory Method implemented by concrete creators to provide the appropriate board layout.
     */
    protected abstract BoardLayout createLayout();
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

        placeRandomSquares(cells, CellType.SAFE,difficulty.safeSquares(), random);
        placeRandomSquares(cells, CellType.SURPRISE,difficulty.surpriseSquares(), random);
        QuestionSquarePlacer.place(cells, difficulty.questionSquaresPerLevel(), random);

        return new Board(difficulty, cells, layout.routes(), layout.castleCorners(), layout.centerCorner());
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
