package Model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Generates one straight link and one diagonal link per corner of the 19x19 Extreme board. */
final class JumpPlacer {
    private JumpPlacer() { }

    static List<Jump> place(BoardLayout layout, Random random) {
        // A positive value means the outside link is a ladder. The diagonal has the opposite direction.
        List<Integer> lengths = new ArrayList<>(List.of(4, -4, 6, -6));
        Collections.shuffle(lengths, random);
        List<Jump> jumps = new ArrayList<>(8);
        Set<Position> used = new HashSet<>();

        for (int quarter = 0; quarter < 4; quarter++) {
            int signed = lengths.get(quarter);
            int length = Math.abs(signed);
            // Top row, between the start in column 0 and the first arrow in column 11.
            int start = 1 + random.nextInt(10 - length);
            add(layout, jumps, used, quarter, signed,
                    new Position(0, start), new Position(0, start + length));

            // Three prevalidated bends per length: one on the middle ring and two on the cross.
            int bend = random.nextInt(3);
            if (bend == 0) {
                int edge = 1 + length / 2;
                add(layout, jumps, used, quarter, -signed,
                        new Position(edge, 1), new Position(1, edge));
            } else {
                int near = 8 - length / 2;
                int far = near - 1;
                add(layout, jumps, used, quarter, -signed,
                        new Position(8, bend == 1 ? near : far),
                        new Position(bend == 1 ? far : near, 8));
            }
        }
        return List.copyOf(jumps);
    }

    private static Position rotate(Position point, int quarter) {
        int last = Difficulty.EXTREME.boardSize() - 1;
        for (int i = 0; i < quarter; i++) {
            point = new Position(point.col(), last - point.row());
        }
        return point;
    }

    private static void add(BoardLayout layout, List<Jump> jumps, Set<Position> used,
                            int quarter, int signed, Position first, Position last) {
        Position a = rotate(first, quarter);
        Position b = rotate(last, quarter);
        Jump jump = signed > 0 ? new Jump(a, b, Jump.Kind.LADDER, signed)
                               : new Jump(b, a, Jump.Kind.SNAKE, -signed);

        if (!used.add(a) || !used.add(b)
                || !Cell.REGULAR.equals(layout.fixedCells().get(a))
                || !Cell.REGULAR.equals(layout.fixedCells().get(b))) {
            throw new IllegalStateException("Invalid jump endpoints: " + jump);
        }
        for (PlayerColor color : PlayerColor.values()) {
            List<Position> route = layout.routes().get(color);
            int from = route.indexOf(jump.entry());
            int to = route.indexOf(jump.target());
            if (from < 0 || to < 0 || to - from != signed) {
                throw new IllegalStateException("Invalid jump for " + color + ": " + jump);
            }
        }
        jumps.add(jump);
    }
}
