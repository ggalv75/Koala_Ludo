package Model;
import java.util.ArrayList;
import java.util.List;

/**
 * Provides shared geometry and route construction algorithms for board layouts.
 * Keeps common algorithms separate from difficulty-specific configurations.
 */
final class BoardGeometry {
    private BoardGeometry() {}

    /**
     * Creates a clockwise square perimeter at the specified inset.
     */
    static List<Position> createRing(int size, int inset) {
        int last = size - 1 - inset;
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
     * Creates the 52-square clockwise cross-shaped track.
     * The offset shifts the original geometry inward while preserving
     * the order of its positions.
     */
    static List<Position> createCrossTrack(int offset) {
        List<Position> track = new ArrayList<>(52);

        for (int col = 1; col <= 5; col++) {
            track.add(new Position(6 + offset, col + offset));
        }

        for (int row = 5; row >= 0; row--) {
            track.add(new Position(row + offset, 6 + offset));
        }

        track.add(new Position(offset, 7 + offset));

        for (int row = 0; row <= 5; row++) {
            track.add(new Position(row + offset, 8 + offset));
        }

        for (int col = 9; col <= 14; col++) {
            track.add(new Position(6 + offset, col + offset));
        }

        track.add(new Position(7 + offset, 14 + offset));

        for (int col = 14; col >= 9; col--) {
            track.add(new Position(8 + offset, col + offset));
        }

        for (int row = 9; row <= 14; row++) {
            track.add(new Position(row + offset, 8 + offset));
        }

        track.add(new Position(14 + offset, 7 + offset));

        for (int row = 14; row >= 9; row--) {
            track.add(new Position(row + offset, 6 + offset));
        }

        for (int col = 5; col >= 0; col--) {
            track.add(new Position(8 + offset, col + offset));
        }

        track.add(new Position(7 + offset, offset));
        track.add(new Position(6 + offset, offset));

        return List.copyOf(track);
    }

    /**
     * Generates five consecutive home-path positions.
     * The center finish is represented separately by Board.
     */
    static List<Position> line(int row, int col, int rowStep, int colStep) {
        List<Position> positions = new ArrayList<>(5);

        for (int i = 0; i < 5; i++) {
            positions.add(new Position(row + i * rowStep, col + i * colStep));
        }

        return List.copyOf(positions);
    }

    /**
     * Appends a clockwise segment of an ordered circular track.
     * Includes both endpoints and wraps around when necessary.
     */
    static void appendSegment(List<Position> route, List<Position> track, Position start, Position end) {
        int startIndex = track.indexOf(start);
        int endIndex = track.indexOf(end);

        if (startIndex < 0 || endIndex < 0) {
            throw new IllegalStateException("Missing track position: " + start + " or " + end);
        }

        int steps = Math.floorMod(endIndex - startIndex, track.size());

        for (int step = 0; step <= steps; step++) {
            route.add(track.get((startIndex + step) % track.size()));
        }
    }
}
