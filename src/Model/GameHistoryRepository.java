package Model;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Saves finished games to the history CSV file and reads them back (SRS 3.2.9, FR-50 to FR-53).
 *
 * <p>The columns are the course schema, unchanged and in the same order (FR-51, SRS 3.4.4).
 * Rows are only appended, so earlier games are never changed. Values that contain a comma,
 * a quote or a line break are quoted by the usual CSV rules (RFC 4180).
 *
 * <p>The file path is given to the constructor, so tests use a temporary file. The game keeps
 * the file in the user's own data folder ({@code ~/.koala-ludo/history}), next to the question
 * database, so every computer has its own history: copying or sharing the JAR (or a ZIP of its
 * folder) never carries the games of another computer, and nothing depends on paths of the
 * development computer (NFR-07).
 */
public final class GameHistoryRepository {
    /** Name of the history file. */
    public static final String FILE_NAME = "game_history.csv";

    /** Sub-folder of the application data folder that holds the history file. */
    public static final String FOLDER_NAME = "history";

    /** Application data folder inside the user's home folder (the same one the database uses). */
    public static final String APP_FOLDER_NAME = ".koala-ludo";

    /**
     * FR-51: the header row of the course template file (History-DataBase Template - Game.csv),
     * with the field names exactly as the template writes them, including "4rd_place_name" and
     * the value formats inside the timestamp and game_duration names.
     */
    public static final List<String> HEADER = List.of("gameID", "difficulty", "timestamp(DD/MM/YYYY; HH:MM:SS)",
            "1st_place_name", "2nd_place_name", "3rd_place_name", "4rd_place_name", "game_duration(HH:MM:SS)");

    /**
     * Headers written by earlier iteration 3 builds (the short names, then "game_duration - HH:MM:SS").
     * They are still read, so a history file made by an older build keeps working.
     */
    static final List<List<String>> OLDER_HEADERS = List.of(
            List.of("gameID", "difficulty", "timestamp",
                    "1st_place_name", "2nd_place_name", "3rd_place_name", "4rd_place_name", "game_duration"),
            List.of("gameID", "difficulty", "timestamp(DD/MM/YYYY; HH:MM:SS)",
                    "1st_place_name", "2nd_place_name", "3rd_place_name", "4rd_place_name", "game_duration - HH:MM:SS"));

    /** Byte order mark, so Excel opens the Hebrew names in UTF-8. Ignored when reading. */
    private static final String BOM = "﻿";

    private final Path file;

    /** Repository that keeps the history in the given CSV file. */
    public GameHistoryRepository(Path file) {
        this.file = Objects.requireNonNull(file, "file");
    }

    /**
     * The history of this computer: {@code ~/.koala-ludo/history/game_history.csv}. The place does
     * not depend on where the JAR is or on the working folder of the IDE.
     */
    public static GameHistoryRepository atDefaultLocation() {
        return inAppFolder(Path.of(System.getProperty("user.home"), APP_FOLDER_NAME));
    }

    /**
     * The history inside the given application data folder ({@code <folder>/history/game_history.csv}).
     * The game passes the folder of its database, so the questions and the history of a computer
     * are kept together.
     */
    public static GameHistoryRepository inAppFolder(Path appFolder) {
        Objects.requireNonNull(appFolder, "appFolder");
        return new GameHistoryRepository(appFolder.resolve(FOLDER_NAME).resolve(FILE_NAME));
    }

    /** Where this repository reads and writes. */
    public Path file() { return file; }

    /** Name the old file gets after its games were moved, so it is never imported a second time. */
    public static final String MIGRATED_SUFFIX = ".migrated";

    /**
     * Where builds before the per-computer history kept the file: next to the running JAR, and the
     * working folder (the project folder when the game runs from Eclipse). Missing files are skipped
     * by {@link #importLegacyHistory(List)}.
     */
    public static List<Path> legacyLocations() {
        List<Path> locations = new ArrayList<>();
        try {
            Path code = Paths.get(GameHistoryRepository.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (Files.isRegularFile(code) && code.getParent() != null) locations.add(code.getParent().resolve(FILE_NAME));
        } catch (URISyntaxException | RuntimeException error) {
            // No JAR folder is known; the working folder is still checked.
        }
        Path working = Paths.get(System.getProperty("user.dir")).resolve(FILE_NAME);
        if (!locations.contains(working)) locations.add(working);
        return List.copyOf(locations);
    }

    /**
     * One-time move of the games saved by an older build, so updating the game does not lose them.
     *
     * <p>It runs only while this computer has no history of its own yet. The first candidate that is
     * a Koala history file (its first row is the schema header, or a header of an older build) and
     * holds at least one game is copied here: the rows are kept exactly as they are, including their
     * ids, and the header becomes the current template header. The old file is then renamed to
     * {@code game_history.csv.migrated}, so a copy of that folder (for example in a ZIP for another
     * computer) does not bring these games along. If renaming is not allowed, the copy is still kept.
     * Once this computer has its own file, nothing is imported again, so the histories of different
     * computers stay separate.
     *
     * @param candidates old file locations, in order of preference ({@link #legacyLocations()})
     * @return the file the games came from, or empty when nothing was imported
     * @throws IOException when an old file cannot be read or the new file cannot be written
     */
    public synchronized Optional<Path> importLegacyHistory(List<Path> candidates) throws IOException {
        Objects.requireNonNull(candidates, "candidates");
        if (Files.exists(file) && Files.size(file) > 0) return Optional.empty();
        Path target = file.toAbsolutePath().normalize();
        for (Path candidate : candidates) {
            if (candidate == null || !Files.isRegularFile(candidate)) continue;
            Path legacy = candidate.toAbsolutePath().normalize();
            if (legacy.equals(target)) continue;
            List<String> lines = Files.readAllLines(legacy, StandardCharsets.UTF_8);
            if (lines.isEmpty()) continue;
            String first = lines.get(0).startsWith(BOM) ? lines.get(0).substring(1) : lines.get(0);
            if (!isHeader(first)) continue; // not a Koala history file
            List<String> rows = lines.subList(1, lines.size()).stream().filter(row -> !row.isBlank()).toList();
            if (rows.isEmpty()) continue;
            writeNewFile(rows);
            markMigrated(legacy);
            return Optional.of(legacy);
        }
        return Optional.empty();
    }

    /** Write the template header and the rows to a temporary file, then move it into place. */
    private void writeNewFile(List<String> rows) throws IOException {
        Path folder = file.toAbsolutePath().getParent();
        if (folder != null) Files.createDirectories(folder);
        StringBuilder text = new StringBuilder(BOM).append(String.join(",", HEADER)).append(System.lineSeparator());
        for (String row : rows) text.append(row).append(System.lineSeparator());
        Path temporary = Files.createTempFile(folder, "game_history", ".tmp");
        try {
            Files.writeString(temporary, text, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException error) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /** Rename the old file after its games were moved; a read-only folder only skips the rename. */
    private static void markMigrated(Path legacy) {
        try {
            Files.move(legacy, legacy.resolveSibling(legacy.getFileName() + MIGRATED_SUFFIX),
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException error) {
            // The games are already copied; leaving the old file in place is harmless here.
        }
    }

    /** Result of reading the file: the valid games, newest first, and how many rows were damaged. */
    public record LoadResult(List<GameHistoryEntry> entries, int skippedRows) {
        /** Defensively copy the loaded games. */
        public LoadResult {
            entries = List.copyOf(entries);
        }

        /** True when there are no games to show. */
        public boolean isEmpty() { return entries.isEmpty(); }
    }

    /**
     * FR-50: append the finished game as a new row and return it. The file and its header row are
     * created when the file does not exist or is empty. The id is the highest id in the file plus 1.
     *
     * @throws IOException when the file cannot be read or written (FR-53, the caller shows a message)
     */
    public synchronized GameHistoryEntry save(GameResult result) throws IOException {
        Objects.requireNonNull(result, "result");
        boolean newFile = !Files.exists(file) || Files.size(file) == 0;
        int nextId = newFile ? 1 : nextGameId(readRows());
        GameHistoryEntry entry = GameHistoryEntry.fromResult(nextId, result);
        StringBuilder text = new StringBuilder();
        if (newFile) {
            Path folder = file.toAbsolutePath().getParent();
            if (folder != null) Files.createDirectories(folder);
            text.append(BOM).append(String.join(",", HEADER)).append(System.lineSeparator());
        } else if (!endsWithLineBreak()) {
            text.append(System.lineSeparator()); // never glue the new row to a broken last line
        }
        text.append(toCsvLine(entry)).append(System.lineSeparator());
        Files.writeString(file, text, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND, StandardOpenOption.WRITE);
        return entry;
    }

    /**
     * FR-52, FR-53: read every saved game, newest first. A missing file means no games yet.
     * Damaged rows are skipped and counted, and the other rows are still returned.
     *
     * @throws IOException when the file exists but cannot be read
     */
    public synchronized LoadResult loadAll() throws IOException {
        if (!Files.exists(file)) return new LoadResult(List.of(), 0);
        List<GameHistoryEntry> entries = new ArrayList<>();
        int skipped = 0;
        for (String row : readRows()) {
            Optional<GameHistoryEntry> entry = parseLine(row);
            if (entry.isPresent()) entries.add(entry.get());
            else skipped++;
        }
        entries.sort(Comparator.comparingInt(GameHistoryEntry::gameId).reversed());
        return new LoadResult(entries, skipped);
    }

    /** One CSV row in the schema order. */
    static String toCsvLine(GameHistoryEntry entry) {
        List<String> fields = new ArrayList<>();
        fields.add(Integer.toString(entry.gameId()));
        fields.add(entry.difficultyCode());
        fields.add(entry.formattedTimestamp());
        fields.addAll(entry.placeNames());
        fields.add(entry.formattedDuration());
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < fields.size(); i++) {
            if (i > 0) line.append(',');
            line.append(quote(fields.get(i)));
        }
        return line.toString();
    }

    /** Parse one data row; empty when the row does not match the schema. */
    static Optional<GameHistoryEntry> parseLine(String line) {
        Optional<List<String>> split = splitCsvLine(line);
        if (split.isEmpty() || split.get().size() != HEADER.size()) return Optional.empty();
        List<String> fields = split.get();
        try {
            int id = Integer.parseInt(fields.get(0).trim());
            Difficulty difficulty = Difficulty.valueOf(fields.get(1).trim().toUpperCase(Locale.ROOT));
            LocalDateTime endedAt = LocalDateTime.parse(fields.get(2).trim(), GameHistoryEntry.TIMESTAMP_FORMAT);
            long duration = parseDuration(fields.get(7).trim());
            List<String> places = fields.subList(3, 7);
            if (places.get(0).isBlank() || places.get(1).isBlank()) return Optional.empty(); // at least 2 players
            return Optional.of(new GameHistoryEntry(id, difficulty, endedAt, places, duration));
        } catch (IllegalArgumentException | DateTimeParseException error) {
            return Optional.empty();
        }
    }

    /**
     * Split a CSV row into fields (RFC 4180): commas inside quotes are part of the value and
     * a doubled quote is one quote. Empty when a quote is not closed.
     */
    static Optional<List<String>> splitCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else if (c == '"') {
                    inQuotes = false;
                } else {
                    current.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (inQuotes) return Optional.empty();
        fields.add(current.toString());
        return Optional.of(fields);
    }

    /** HH:MM:SS to seconds; minutes and seconds must be 0-59. */
    static long parseDuration(String text) {
        String[] parts = text.split(":");
        if (parts.length != 3) throw new IllegalArgumentException("Duration must be HH:MM:SS: " + text);
        long hours = Long.parseLong(parts[0]);
        long minutes = Long.parseLong(parts[1]);
        long seconds = Long.parseLong(parts[2]);
        if (hours < 0 || minutes < 0 || minutes > 59 || seconds < 0 || seconds > 59) {
            throw new IllegalArgumentException("Duration out of range: " + text);
        }
        return hours * 3600 + minutes * 60 + seconds;
    }

    /** Quote a value only when CSV needs it; line breaks in a name become spaces to keep one row per game. */
    private static String quote(String value) {
        String clean = value.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ');
        if (clean.indexOf(',') < 0 && clean.indexOf('"') < 0) return clean;
        return '"' + clean.replace("\"", "\"\"") + '"';
    }

    /** All non-empty rows after the header row. */
    private List<String> readRows() throws IOException {
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        List<String> rows = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = i == 0 && lines.get(0).startsWith(BOM) ? lines.get(0).substring(1) : lines.get(i);
            if (line.isBlank()) continue;
            if (i == 0 && isHeader(line)) continue;
            rows.add(line);
        }
        return rows;
    }

    /** True when the row is the schema header (or the header of a file made by an older build). */
    private static boolean isHeader(String line) {
        return splitCsvLine(line).map(fields -> fields.stream().map(String::trim).toList())
                .map(fields -> fields.equals(HEADER) || OLDER_HEADERS.contains(fields))
                .orElse(false);
    }

    /**
     * FR-51: the highest id in the file plus 1, or 1 when there are none. The id of a damaged row
     * still counts when it can be read, so a new game never repeats it.
     */
    private static int nextGameId(List<String> rows) {
        int max = 0;
        for (String row : rows) {
            Optional<List<String>> fields = splitCsvLine(row);
            if (fields.isEmpty() || fields.get().isEmpty()) continue;
            try {
                max = Math.max(max, Integer.parseInt(fields.get().get(0).trim()));
            } catch (NumberFormatException error) {
                // A row without a numeric id has no id to avoid.
            }
        }
        return max + 1;
    }

    /** True when the existing file ends with a line break. */
    private boolean endsWithLineBreak() throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        return bytes.length == 0 || bytes[bytes.length - 1] == '\n';
    }
}
