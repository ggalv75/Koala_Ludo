package Model;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

/**
 * A second running copy of the game, started as its own JVM by
 * {@link GameHistoryRepositoryTest#ut32_twoRunningCopiesOfTheGameNeverWriteTheSameId()}: it waits
 * for the start signal and then saves finished games to the same history file as the other copy.
 *
 * <p>Arguments: history file, number of games, start signal file.
 */
public final class HistoryWriterProcess {
    private HistoryWriterProcess() { }

    public static void main(String[] args) throws Exception {
        Path file = Path.of(args[0]);
        int games = Integer.parseInt(args[1]);
        Path startSignal = Path.of(args[2]);
        GameHistoryRepository history = new GameHistoryRepository(file);
        GameResult result = new GameResult(Difficulty.EASY, List.of(
                new GameResult.Standing(1, "Gal", PlayerColor.RED, true),
                new GameResult.Standing(2, "Dor", PlayerColor.GREEN, false)),
                60, LocalDateTime.of(2026, 12, 17, 12, 0, 0));
        long giveUp = System.currentTimeMillis() + 60_000;
        while (!Files.exists(startSignal)) {
            if (System.currentTimeMillis() > giveUp) throw new IllegalStateException("No start signal");
            Thread.sleep(2);
        }
        for (int i = 0; i < games; i++) history.save(result);
    }
}
