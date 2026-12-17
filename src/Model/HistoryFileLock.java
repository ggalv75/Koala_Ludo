package Model;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Lets only one save change a history file at a time, so every gameID stays unique (FR-51).
 *
 * <p>A save reads the highest id in the file and then appends a row with that id plus 1. Two
 * copies of the game can run on the same computer (the JAR opened twice) and finish a game at the
 * same moment; without a lock both could read the same highest id and write the same new id.
 * Inside one JVM a lock per file keeps repositories apart, and between running copies a
 * {@link FileLock} on {@code game_history.csv.lock}, next to the history file, does the same.
 *
 * <p>The CSV file itself is not locked: on Windows a file lock also blocks readers, and the history
 * screen or Excel must still be able to open the file. A save that cannot get the lock in time
 * fails with an {@link IOException}, so the game shows the FR-53 message instead of freezing.
 */
final class HistoryFileLock {
    /** Added to the history file name to get the lock file name. */
    static final String SUFFIX = ".lock";

    /** How long a save waits for another save of the same file. A save takes milliseconds. */
    static final Duration DEFAULT_WAIT = Duration.ofSeconds(5);

    /** Pause between two tries to get the lock of another running copy of the game. */
    private static final long RETRY_MILLIS = 20;

    /** One lock per history file for all repositories in this JVM. */
    private static final ConcurrentHashMap<Path, ReentrantLock> LOCAL_LOCKS = new ConcurrentHashMap<>();

    /** Work done while the lock is held. */
    @FunctionalInterface
    interface Work<T> {
        T run() throws IOException;
    }

    private final Path lockFile;
    private final ReentrantLock localLock;
    private final Duration wait;

    /** Lock of the given history file, waiting at most {@code wait} for another save. */
    HistoryFileLock(Path historyFile, Duration wait) {
        Path absolute = Objects.requireNonNull(historyFile, "historyFile").toAbsolutePath().normalize();
        this.lockFile = absolute.resolveSibling(absolute.getFileName() + SUFFIX);
        this.localLock = LOCAL_LOCKS.computeIfAbsent(absolute, key -> new ReentrantLock());
        this.wait = Objects.requireNonNull(wait, "wait");
    }

    /** Lock of the given history file with the default waiting time. */
    static HistoryFileLock forFile(Path historyFile) {
        return new HistoryFileLock(historyFile, DEFAULT_WAIT);
    }

    /** The file that is locked between running copies of the game. */
    Path lockFile() { return lockFile; }

    /**
     * Run the work while no other save of the same history file runs, in this JVM or in another
     * running copy of the game. The folder of the file is created when it is missing.
     *
     * @throws IOException when the lock is not free in time, or the work itself fails
     */
    <T> T whileLocked(Work<T> work) throws IOException {
        Objects.requireNonNull(work, "work");
        long deadline = System.nanoTime() + wait.toNanos();
        lockInThisJvm(deadline);
        try {
            Path folder = lockFile.getParent();
            if (folder != null) Files.createDirectories(folder);
            try (FileChannel channel = FileChannel.open(lockFile,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 FileLock ignored = lockBetweenProcesses(channel, deadline)) {
                return work.run();
            }
        } finally {
            localLock.unlock();
        }
    }

    /** Wait for the other repositories of this JVM that save the same file. */
    private void lockInThisJvm(long deadline) throws IOException {
        try {
            if (!localLock.tryLock(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS)) {
                throw busy();
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Interrupted while waiting for the history file");
        }
    }

    /** Wait for another running copy of the game that saves the same file. */
    private FileLock lockBetweenProcesses(FileChannel channel, long deadline) throws IOException {
        while (true) {
            FileLock lock;
            try {
                lock = channel.tryLock();
            } catch (OverlappingFileLockException heldInThisJvm) {
                lock = null; // the same file reached through another path; wait like for another process
            }
            if (lock != null) return lock;
            if (System.nanoTime() >= deadline) throw busy();
            try {
                Thread.sleep(RETRY_MILLIS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException("Interrupted while waiting for the history file");
            }
        }
    }

    /** The message the player sees after "the game could not be saved" (FR-53). */
    private static IOException busy() {
        return new IOException("קובץ ההיסטוריה בשימוש של עותק אחר של המשחק. נסו שוב.");
    }
}
