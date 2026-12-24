package Model;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
 *
 * <p>Every change of the file runs under a {@link HistoryFileLock}, so two copies of the game that
 * finish at the same time never write the same gameID. The file is read byte by byte: a row whose
 * bytes are not valid UTF-8 (for example after the file was saved again by Excel in the Windows
 * Hebrew code page) is a damaged row and is skipped (FR-53), and the other rows are still shown.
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

    /** The byte order mark as it is stored at the start of a UTF-8 file. */
    private static final byte[] BOM_BYTES = BOM.getBytes(StandardCharsets.UTF_8);

    /** FR-51: gameID is a positive whole number, digits only (no sign, no spaces inside). */
    private static final Pattern GAME_ID = Pattern.compile("[0-9]{1,9}");

    /** Highest gameID the file can hold (9 digits), so "highest id + 1" always fits. */
    static final int MAX_GAME_ID = 999_999_999;

    /** FR-51: game_duration is HH:MM:SS; minutes and seconds 00-59, hours two digits or more. */
    private static final Pattern DURATION = Pattern.compile("([0-9]{2,6}):([0-5][0-9]):([0-5][0-9])");

    /**
     * The course header writes the timestamp format as "DD/MM/YYYY; HH:MM:SS" and the sample row
     * without the space, so one space after the semicolon is accepted when reading.
     */
    private static final Pattern SPACE_AFTER_SEMICOLON = Pattern.compile(";\\s");

    /** Character that a decoder puts instead of bytes it could not read. */
    private static final char REPLACEMENT_CHARACTER = '\uFFFD';

    /** Most backups of old history files kept in one folder (.migrated, .2.migrated, ...). */
    static final int MAX_BACKUPS = 1000;

    private final Path file;

    /** One save at a time for this file, in this game and in other running copies of it (FR-51). */
    private final HistoryFileLock lock;

    /** Repository that keeps the history in the given CSV file. */
    public GameHistoryRepository(Path file) {
        this.file = Objects.requireNonNull(file, "file");
        this.lock = HistoryFileLock.forFile(file);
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
     * holds at least one game is copied here: the rows are kept exactly as they are, byte for byte,
     * including their ids and any damaged row, and the header becomes the current template header.
     * The old file is then renamed to {@code game_history.csv.migrated}, so a copy of that folder (for
     * example in a ZIP for another computer) does not bring these games along. A backup made by an
     * earlier import is never replaced: the next free name ({@code game_history.csv.2.migrated}, ...)
     * is used. If renaming is not allowed, the copy is still kept. Once this computer has its own file,
     * nothing is imported again, so the histories of different computers stay separate.
     *
     * @param candidates old file locations, in order of preference ({@link #legacyLocations()})
     * @return the file the games came from, or empty when nothing was imported
     * @throws IOException when an old file cannot be read or the new file cannot be written
     */
    public Optional<Path> importLegacyHistory(List<Path> candidates) throws IOException {
        Objects.requireNonNull(candidates, "candidates");
        if (hasContent(file) || candidates.stream().noneMatch(c -> c != null && Files.isRegularFile(c))) {
            return Optional.empty(); // nothing to do, so no folder or lock file is created
        }
        return lock.whileLocked(() -> importFirstLegacyFile(candidates));
    }

    /** {@link #importLegacyHistory(List)} while the file is locked, so no save runs in between. */
    private Optional<Path> importFirstLegacyFile(List<Path> candidates) throws IOException {
        if (hasContent(file)) return Optional.empty();
        Path target = file.toAbsolutePath().normalize();
        for (Path candidate : candidates) {
            if (candidate == null || !Files.isRegularFile(candidate)) continue;
            Path legacy = candidate.toAbsolutePath().normalize();
            if (legacy.equals(target)) continue;
            Content old = Content.read(legacy);
            if (!old.startsWithHeader()) continue; // not a Koala history file
            List<Line> rows = old.rows();
            if (rows.isEmpty()) continue;
            writeNewFile(rows);
            markMigrated(legacy);
            return Optional.of(legacy);
        }
        return Optional.empty();
    }

    /** True when the file exists and is not empty. */
    private static boolean hasContent(Path path) throws IOException {
        return Files.exists(path) && Files.size(path) > 0;
    }

    /** Write the template header and the rows (their original bytes) to a temporary file, then move it into place. */
    private void writeNewFile(List<Line> rows) throws IOException {
        Path folder = file.toAbsolutePath().getParent();
        if (folder != null) Files.createDirectories(folder);
        byte[] lineBreak = System.lineSeparator().getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.writeBytes((BOM + String.join(",", HEADER)).getBytes(StandardCharsets.UTF_8));
        bytes.writeBytes(lineBreak);
        for (Line row : rows) {
            bytes.writeBytes(row.bytes());
            bytes.writeBytes(lineBreak);
        }
        Path temporary = Files.createTempFile(folder, "game_history", ".tmp");
        try {
            Files.write(temporary, bytes.toByteArray());
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException error) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /**
     * Rename the old file after its games were moved, without replacing an earlier backup: the
     * first free name of {@code game_history.csv.migrated}, {@code game_history.csv.2.migrated},
     * {@code game_history.csv.3.migrated}, ... is used. A read-only folder only skips the rename.
     *
     * @return the backup file, or empty when the old file stayed where it was
     */
    static Optional<Path> markMigrated(Path legacy) {
        String name = legacy.getFileName().toString();
        for (int copy = 1; copy <= MAX_BACKUPS; copy++) {
            Path backup = legacy.resolveSibling(copy == 1 ? name + MIGRATED_SUFFIX : name + "." + copy + MIGRATED_SUFFIX);
            if (Files.exists(backup, LinkOption.NOFOLLOW_LINKS)) continue;
            try {
                Files.move(legacy, backup); // no REPLACE_EXISTING: an older backup is never overwritten
                return Optional.of(backup);
            } catch (FileAlreadyExistsException taken) {
                // Another backup got this name in the meantime; try the next one.
            } catch (IOException | RuntimeException error) {
                return Optional.empty(); // the games are already copied; the old file just stays
            }
        }
        return Optional.empty();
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
     * FR-51: the file is locked from reading the highest id until the row is written, so another
     * copy of the game that saves at the same moment gets the next id, never the same one.
     *
     * @throws IOException when the file cannot be read or written, or another copy of the game keeps
     *                     it locked for too long (FR-53, the caller shows a message)
     */
    public GameHistoryEntry save(GameResult result) throws IOException {
        Objects.requireNonNull(result, "result");
        return lock.whileLocked(() -> appendGame(result));
    }

    /** The work of {@link #save(GameResult)}, done while the file is locked (WB-06). */
    private GameHistoryEntry appendGame(GameResult result) throws IOException {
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
    public LoadResult loadAll() throws IOException {
        if (!Files.exists(file)) return new LoadResult(List.of(), 0);
        List<GameHistoryEntry> entries = new ArrayList<>();
        Set<Integer> shownIds = new HashSet<>();
        int skipped = 0;
        for (Line row : readRows()) {
            // A row that is not valid UTF-8 is damaged; FR-51: a second row with a shown id is too.
            Optional<GameHistoryEntry> entry = row.validUtf8() ? parseLine(row.text()) : Optional.empty();
            if (entry.isPresent() && shownIds.add(entry.get().gameId())) entries.add(entry.get());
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

    /**
     * Parse one data row; empty when the row is damaged (FR-53). A row is damaged when it breaks the
     * schema (FR-51) or describes a game that could not have been played:
     * <ul>
     *   <li>not exactly the 8 schema fields, or quotes that break the CSV rules (RFC 4180);</li>
     *   <li>a gameID that is not a positive whole number written with digits only;</li>
     *   <li>a difficulty other than easy, medium, hard or extreme;</li>
     *   <li>a timestamp that is not DD/MM/YYYY;HH:MM:SS, or a date that does not exist;</li>
     *   <li>a game_duration that is not HH:MM:SS with minutes and seconds 00-59;</li>
     *   <li>fewer than 2 players, a name after an empty place, or the same name in two places
     *       (the setup screen never allows two players with the same name);</li>
     *   <li>a control character, or the character U+FFFD that programs write instead of bytes
     *       they could not read: the text of the row was damaged by a wrong encoding.</li>
     * </ul>
     * Spaces around a value are ignored, as in the sample row of the course template file.
     */
    static Optional<GameHistoryEntry> parseLine(String line) {
        Optional<List<String>> split = splitCsvLine(line);
        if (split.isEmpty() || split.get().size() != HEADER.size()) return Optional.empty();
        List<String> fields = split.get().stream().map(String::trim).toList();
        if (fields.stream().anyMatch(GameHistoryRepository::hasUnreadableCharacter)) return Optional.empty();
        List<String> places = fields.subList(3, 7);
        if (!GAME_ID.matcher(fields.get(0)).matches() || !validPlaces(places)) return Optional.empty();
        try {
            int id = Integer.parseInt(fields.get(0));
            Difficulty difficulty = Difficulty.valueOf(fields.get(1).toUpperCase(Locale.ROOT));
            String timestamp = SPACE_AFTER_SEMICOLON.matcher(fields.get(2)).replaceFirst(";");
            LocalDateTime endedAt = LocalDateTime.parse(timestamp, GameHistoryEntry.TIMESTAMP_FORMAT);
            long duration = parseDuration(fields.get(7));
            return Optional.of(new GameHistoryEntry(id, difficulty, endedAt, places, duration));
        } catch (IllegalArgumentException | DateTimeParseException error) {
            return Optional.empty();
        }
    }

    /** FR-51: 2-4 names in ranking order, unused places empty and only at the end, no name twice. */
    private static boolean validPlaces(List<String> places) {
        Set<String> names = new HashSet<>();
        boolean emptyPlaceSeen = false;
        for (String name : places) {
            if (name.isEmpty()) {
                emptyPlaceSeen = true;
            } else if (emptyPlaceSeen || !names.add(name.toLowerCase(Locale.ROOT))) {
                return false;
            }
        }
        return names.size() >= GameRules.MIN_PLAYERS;
    }

    /** True when the value holds a control character or U+FFFD (bytes that could not be read). */
    private static boolean hasUnreadableCharacter(String value) {
        return value.chars().anyMatch(c -> c == REPLACEMENT_CHARACTER || Character.isISOControl(c));
    }

    /**
     * Split a CSV row into fields (RFC 4180): commas inside quotes are part of the value and
     * a doubled quote is one quote. Empty when the quotes break the rules: a quote that is not
     * closed, a quote inside a value that does not start with one, or text after a closing quote.
     */
    static Optional<List<String>> splitCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        boolean quoteClosed = false; // the current value was quoted and its closing quote was read
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else if (c == '"') {
                    inQuotes = false;
                    quoteClosed = true;
                } else {
                    current.append(c);
                }
            } else if (c == ',') {
                fields.add(current.toString());
                current.setLength(0);
                quoteClosed = false;
            } else if (quoteClosed || (c == '"' && current.length() > 0)) {
                return Optional.empty();
            } else if (c == '"') {
                inQuotes = true;
            } else {
                current.append(c);
            }
        }
        if (inQuotes) return Optional.empty();
        fields.add(current.toString());
        return Optional.of(fields);
    }

    /** HH:MM:SS to seconds; minutes and seconds must be 00-59 and every part digits only. */
    static long parseDuration(String text) {
        Matcher parts = DURATION.matcher(text);
        if (!parts.matches()) throw new IllegalArgumentException("Duration must be HH:MM:SS: " + text);
        return Long.parseLong(parts.group(1)) * 3600 + Long.parseLong(parts.group(2)) * 60
                + Long.parseLong(parts.group(3));
    }

    /** Quote a value only when CSV needs it; line breaks in a name become spaces to keep one row per game. */
    private static String quote(String value) {
        String clean = value.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ');
        if (clean.indexOf(',') < 0 && clean.indexOf('"') < 0) return clean;
        return '"' + clean.replace("\"", "\"\"") + '"';
    }

    /** All rows with text after the header row, read byte by byte (see {@link Content}). */
    private List<Line> readRows() throws IOException {
        return Content.read(file).rows();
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
     *
     * @throws IOException when the file already holds the highest possible id
     */
    private static int nextGameId(List<Line> rows) throws IOException {
        int max = 0;
        for (Line row : rows) {
            String id = row.text().split(",", 2)[0].replace("\"", "").trim();
            if (id.startsWith("+")) id = id.substring(1);
            if (GAME_ID.matcher(id).matches()) max = Math.max(max, Integer.parseInt(id));
        }
        if (max >= MAX_GAME_ID) throw new IOException("אין מזהה משחק פנוי בקובץ ההיסטוריה.");
        return max + 1;
    }

    /** True when the existing file ends with a line break. */
    private boolean endsWithLineBreak() throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        return bytes.length == 0 || bytes[bytes.length - 1] == '\n' || bytes[bytes.length - 1] == '\r';
    }

    /**
     * One line of a history file: its bytes and its text. {@code validUtf8} is false when the bytes
     * are not valid UTF-8, for example a row saved again by Excel in the Windows Hebrew code page.
     * The text then shows those bytes as U+FFFD; the id at the start of the row can still be read.
     */
    private record Line(byte[] bytes, String text, boolean validUtf8) {
        /** Decode one line. Bytes that are not UTF-8 are reported, never guessed in another encoding. */
        static Line decode(byte[] bytes) {
            try {
                String text = StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes)).toString();
                return new Line(bytes, text, true);
            } catch (CharacterCodingException error) {
                return new Line(bytes, new String(bytes, StandardCharsets.UTF_8), false);
            }
        }

        /** True when the line has no text. */
        boolean isBlank() { return text.isBlank(); }
    }

    /**
     * The lines of a history file. The file is read as bytes and every line is decoded on its own,
     * so bytes in a wrong encoding damage only their own row (FR-53) instead of making the whole
     * history unreadable and every later save fail.
     */
    private record Content(List<Line> lines) {
        /** Read the file and split it at \n, \r\n or \r; the byte order mark at its start is dropped. */
        static Content read(Path path) throws IOException {
            byte[] bytes = Files.readAllBytes(path);
            boolean bom = bytes.length >= BOM_BYTES.length
                    && Arrays.equals(bytes, 0, BOM_BYTES.length, BOM_BYTES, 0, BOM_BYTES.length);
            int lineStart = bom ? BOM_BYTES.length : 0;
            List<Line> lines = new ArrayList<>();
            for (int i = lineStart; i < bytes.length; i++) {
                if (bytes[i] != '\n' && bytes[i] != '\r') continue;
                lines.add(Line.decode(Arrays.copyOfRange(bytes, lineStart, i)));
                if (bytes[i] == '\r' && i + 1 < bytes.length && bytes[i + 1] == '\n') i++;
                lineStart = i + 1;
            }
            if (lineStart < bytes.length) lines.add(Line.decode(Arrays.copyOfRange(bytes, lineStart, bytes.length)));
            return new Content(List.copyOf(lines));
        }

        /** True when the first line with text is the schema header (or the header of an older build). */
        boolean startsWithHeader() {
            return lines.stream().filter(line -> !line.isBlank()).findFirst()
                    .map(line -> line.validUtf8() && isHeader(line.text())).orElse(false);
        }

        /** The lines with text, without the header (the first line with text, when it is a header). */
        List<Line> rows() {
            List<Line> rows = new ArrayList<>();
            boolean firstText = true;
            for (Line line : lines) {
                if (line.isBlank()) continue;
                boolean header = firstText && line.validUtf8() && isHeader(line.text());
                firstText = false;
                if (!header) rows.add(line);
            }
            return rows;
        }
    }
}
