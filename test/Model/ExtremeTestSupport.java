package Model;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Boards and engines for the tests of the Extreme level. Owner: Gal (Extreme). */
final class ExtremeTestSupport {
    private ExtremeTestSupport() { }

    /** The Extreme board without random squares, so every landing in a test is known in advance. */
    static Board plainBoard(Jump... jumps) {
        return boardWithSurpriseAt(null, jumps);
    }

    /** The same board with one surprise square; null adds none. */
    static Board boardWithSurpriseAt(Position surprise, Jump... jumps) {
        HardBoardLayout layout = new HardBoardLayout();
        Map<Position, Cell> cells = new LinkedHashMap<>(layout.fixedCells());
        if (surprise != null) cells.put(surprise, new Cell(CellType.SURPRISE, null));
        return new Board(Difficulty.EXTREME, cells, layout.routes(), layout.castleCorners(),
                layout.centerCorner(), List.of(jumps));
    }

    /** A real random Extreme board with the given number of ladders and of snakes, 8 steps each. */
    static Board randomBoardWithJumps(Random random, int laddersAndSnakes) {
        Board board = BoardFactory.create(Difficulty.EXTREME, random);
        List<Jump> jumps = new ArrayList<>();
        // Steps 0-63 of red are on the outer track, before the red arrow.
        for (int step = 1; step < 48 && jumps.size() < 2 * laddersAndSnakes; step++) {
            Position low = board.positionOf(PlayerColor.RED, step);
            Position high = board.positionOf(PlayerColor.RED, step + 8);
            boolean free = jumps.stream().noneMatch(jump -> List.of(low, high).contains(jump.entry())
                    || List.of(low, high).contains(jump.target()));
            if (!free || board.cellAt(low).type() != CellType.REGULAR
                    || board.cellAt(high).type() != CellType.REGULAR) continue;
            jumps.add(jumps.size() % 2 == 0 ? new Jump(low, high, Jump.Kind.LADDER, 8)
                    : new Jump(high, low, Jump.Kind.SNAKE, 8));
        }
        Map<PlayerColor, List<Position>> routes = new EnumMap<>(PlayerColor.class);
        Map<PlayerColor, Position> castles = new EnumMap<>(PlayerColor.class);
        for (PlayerColor color : PlayerColor.values()) {
            routes.put(color, board.route(color));
            castles.put(color, board.castleCorner(color));
        }
        return new Board(Difficulty.EXTREME, board.cells(), routes, castles, board.centerCorner(), jumps);
    }

    /** An engine at the given level whose dice return exactly the given values, in order. */
    static GameEngine engine(Difficulty difficulty, int playerCount, Integer... dieValues) {
        return engine(BoardFactory.create(difficulty, new Random(TestSupport.BOARD_SEED)), playerCount, dieValues);
    }

    static GameEngine engine(Board board, int playerCount, Integer... dieValues) {
        return engine(board, playerCount, new Dice(new TestSupport.ScriptedRandom(dieValues)), new SurpriseSelector());
    }

    static GameEngine engine(Board board, int playerCount, Dice dice, SurpriseSelector surprises) {
        return new GameEngine(board, List.of("Gal", "Dor", "Omer", "Diana").subList(0, playerCount),
                List.of(PlayerColor.values()).subList(0, playerCount), dice, new TestSupport.ManualClock(), surprises);
    }

    /** Step of the physical square on the route of a colour. */
    static int stepOn(Board board, PlayerColor color, Position square) {
        int step = board.route(color).indexOf(square);
        if (step < 0) throw new IllegalArgumentException(square + " is not on the route of " + color);
        return step;
    }

    /** Put a piece of the player on a physical square. */
    static Piece put(GameEngine engine, int playerIndex, int number, Position square) {
        GameState state = engine.state();
        Player player = state.players().get(playerIndex);
        Piece piece = state.piecesOf(player).get(number);
        piece.moveTo(stepOn(state.board(), player.color(), square));
        return piece;
    }
}
