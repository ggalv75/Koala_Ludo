package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Unit tests of {@link GameHistoryRepository} (Exercise 6, section 2c; SRS FR-50 to FR-53).
 * Every test works on its own temporary file, so no test depends on another or on the real history.
 * Test IDs UT-G-01 to UT-G-25 match the table in iteration3_tests_Koala; UT-G-26 to UT-G-35 are
 * the QA fixes of 17.12 (broken encoding, damaged rows, saves at the same time, old backups).
 * UT-G-36 is the Extreme level.
 */
class GameHistoryRepositoryTest {

    /** FR-51: the header of the course template file, with the formats inside the timestamp and duration names. */
    private static final String HEADER_LINE = "gameID,difficulty,timestamp(DD/MM/YYYY; HH:MM:SS),"
            + "1st_place_name,2nd_place_name,3rd_place_name,4rd_place_name,game_duration(HH:MM:SS)";

    /** Header written by the builds of 10-15.12, before the course template file was checked. */
    private static final String PREVIOUS_HEADER_LINE = "gameID,difficulty,timestamp(DD/MM/YYYY; HH:MM:SS),"
            + "1st_place_name,2nd_place_name,3rd_place_name,4rd_place_name,game_duration - HH:MM:SS";

    /** Header of files written by the first iteration 3 build. */
    private static final String SHORT_HEADER_LINE =
            "gameID,difficulty,timestamp,1st_place_name,2nd_place_name,3rd_place_name,4rd_place_name,game_duration";

    @TempDir
    Path folder;

    private Path file;
    private GameHistoryRepository repository;

    @BeforeEach
    void setUp() {
        file = folder.resolve("history.csv");
        repository = new GameHistoryRepository(file);
    }

    /** A finished game with the given names in ranking order. */
    private static GameResult result(Difficulty difficulty, long seconds, LocalDateTime endedAt, String... names) {
        PlayerColor[] colors = PlayerColor.values();
        List<GameResult.Standing> standings = new ArrayList<>();
        for (int i = 0; i < names.length; i++) {
            standings.add(new GameResult.Standing(i + 1, names[i], colors[i], i < names.length - 1));
        }
        return new GameResult(difficulty, standings, seconds, endedAt);
    }

    private static GameResult twoPlayers() {
        return result(Difficulty.EASY, 754, LocalDateTime.of(2026, 12, 7, 21, 5, 9), "Gal", "Dor");
    }

    /** Data lines of the file without the header and the byte order mark. */
    private List<String> dataLines() throws IOException {
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        return lines.subList(1, lines.size());
    }

    @Test
    void ut01_saveCreatesFileWithSchemaHeader() throws IOException {
        repository.save(twoPlayers());

        assertTrue(Files.exists(file));
        String firstLine = Files.readAllLines(file, StandardCharsets.UTF_8).get(0).replace("﻿", "");
        assertEquals(HEADER_LINE, firstLine);
    }

    @Test
    void ut02_firstGameGetsIdOne() throws IOException {
        GameHistoryEntry saved = repository.save(twoPlayers());

        assertEquals(1, saved.gameId());
    }

    @Test
    void ut03_idIsHighestIdInFilePlusOne() throws IOException {
        Files.writeString(file, HEADER_LINE + "\n"
                + "7,easy,01/12/2026;10:00:00,A,B,,,00:10:00\n"
                + "3,medium,02/12/2026;10:00:00,C,D,,,00:12:00\n", StandardCharsets.UTF_8);

        assertEquals(8, repository.save(twoPlayers()).gameId());
    }

    @Test
    void ut04_rowFollowsSchemaOrderAndFormats() throws IOException {
        repository.save(twoPlayers());

        assertEquals(List.of("1,easy,07/12/2026;21:05:09,Gal,Dor,,,00:12:34"), dataLines());
    }

    @Test
    void ut05_fourPlayersFillAllPlaceFieldsInRankingOrder() throws IOException {
        repository.save(result(Difficulty.MEDIUM, 3_725, LocalDateTime.of(2026, 12, 20, 9, 0, 0),
                "Diana", "Omer", "Gal", "Dor"));

        assertEquals(List.of("1,medium,20/12/2026;09:00:00,Diana,Omer,Gal,Dor,01:02:05"), dataLines());
    }

    @Test
    void ut06_saveAppendsWithoutChangingEarlierRows() throws IOException {
        repository.save(twoPlayers());
        String before = dataLines().get(0);

        repository.save(result(Difficulty.MEDIUM, 60, LocalDateTime.of(2026, 12, 8, 8, 0, 0), "X", "Y", "Z"));

        List<String> lines = dataLines();
        assertEquals(2, lines.size());
        assertEquals(before, lines.get(0));
        assertTrue(lines.get(1).startsWith("2,medium,"));
    }

    @Test
    void ut07_nameWithCommaAndQuoteIsQuotedAndReadBack() throws IOException {
        repository.save(result(Difficulty.EASY, 5, LocalDateTime.of(2026, 12, 7, 12, 0, 0),
                "Gal, \"the king\"", "Dor"));

        assertEquals("1,easy,07/12/2026;12:00:00,\"Gal, \"\"the king\"\"\",Dor,,,00:00:05", dataLines().get(0));
        assertEquals("Gal, \"the king\"", repository.loadAll().entries().get(0).nameAt(1));
    }

    @Test
    void ut08_loadAllReturnsNewestFirst() throws IOException {
        repository.save(twoPlayers());
        repository.save(twoPlayers());
        repository.save(twoPlayers());

        List<Integer> ids = repository.loadAll().entries().stream().map(GameHistoryEntry::gameId).toList();
        assertEquals(List.of(3, 2, 1), ids);
    }

    @Test
    void ut09_missingFileGivesEmptyHistoryWithoutError() throws IOException {
        GameHistoryRepository.LoadResult loaded = repository.loadAll();

        assertTrue(loaded.isEmpty());
        assertEquals(0, loaded.skippedRows());
        assertFalse(Files.exists(file), "reading must not create the file");
    }

    @Test
    void ut10_damagedRowsAreSkippedAndValidRowsStillShown() throws IOException {
        Files.writeString(file, HEADER_LINE + "\n"
                + "1,easy,01/12/2026;10:00:00,A,B,,,00:10:00\n"
                + "2,expert,01/12/2026;10:00:00,A,B,,,00:10:00\n"      // unknown difficulty
                + "3,easy,2026-12-01 10:00,A,B,,,00:10:00\n"           // wrong timestamp format
                + "4,easy,01/12/2026;10:00:00,A,B,,,10 minutes\n"      // wrong duration format
                + "5,easy,01/12/2026;10:00:00,A,B\n"                   // missing fields
                + "6,medium,02/12/2026;11:00:00,C,D,E,,00:20:00\n", StandardCharsets.UTF_8);

        GameHistoryRepository.LoadResult loaded = repository.loadAll();

        assertEquals(List.of(6, 1), loaded.entries().stream().map(GameHistoryEntry::gameId).toList());
        assertEquals(4, loaded.skippedRows());
    }

    @Test
    void ut11_newIdSkipsIdOfDamagedRow() throws IOException {
        Files.writeString(file, HEADER_LINE + "\n"
                + "1,easy,01/12/2026;10:00:00,A,B,,,00:10:00\n"
                + "9,easy,BROKEN,A,B,,,00:10:00\n", StandardCharsets.UTF_8);

        assertEquals(10, repository.save(twoPlayers()).gameId());
    }

    @Test
    void ut12_emptyFileGetsHeaderOnFirstSave() throws IOException {
        Files.createFile(file);

        repository.save(twoPlayers());

        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        assertEquals(HEADER_LINE, lines.get(0).replace("﻿", ""));
        assertEquals(2, lines.size());
    }

    /** Also WB-06-TC06: checks the whole expected output of the test case, not only the row count. */
    @Test
    void ut13_fileWithoutFinalLineBreakDoesNotJoinRows() throws IOException {
        String gameOne = "1,easy,01/12/2026;10:00:00,A,B,,,00:10:00";
        Files.writeString(file, HEADER_LINE + "\n" + gameOne, StandardCharsets.UTF_8);

        GameHistoryEntry saved = repository.save(twoPlayers());

        assertEquals(2, saved.gameId());
        assertEquals(List.of(HEADER_LINE, gameOne, "2,easy,07/12/2026;21:05:09,Gal,Dor,,,00:12:34"),
                Files.readAllLines(file, StandardCharsets.UTF_8));
        GameHistoryRepository.LoadResult loaded = repository.loadAll();
        assertEquals(List.of(2, 1), loaded.entries().stream().map(GameHistoryEntry::gameId).toList());
        assertEquals(0, loaded.skippedRows());
    }

    @Test
    void ut14_unwritableLocationThrowsIOException() throws IOException {
        Path blocker = folder.resolve("not-a-folder");
        Files.writeString(blocker, "x");
        GameHistoryRepository broken = new GameHistoryRepository(blocker.resolve("history.csv"));

        assertThrows(IOException.class, () -> broken.save(twoPlayers()));
    }

    @Test
    void ut15_rowsWithDatesThatDoNotExistAreSkipped() throws IOException {
        Files.writeString(file, HEADER_LINE + "\n"
                + "1,easy,29/02/2028;10:00:00,A,B,,,00:10:00\n"       // valid: 2028 is a leap year
                + "2,easy,31/02/2026;10:00:00,A,B,,,00:10:00\n"       // February has no 31st
                + "3,easy,29/02/2026;10:00:00,A,B,,,00:10:00\n"       // 2026 is not a leap year
                + "4,easy,31/04/2026;10:00:00,A,B,,,00:10:00\n"       // April has 30 days
                + "5,easy,01/13/2026;10:00:00,A,B,,,00:10:00\n"       // no 13th month
                + "6,easy,00/12/2026;10:00:00,A,B,,,00:10:00\n"       // no day 0
                + "7,easy,01/12/2026;24:00:00,A,B,,,00:10:00\n"       // hour must be 00-23
                + "8,easy,01/12/2026;10:60:00,A,B,,,00:10:00\n", StandardCharsets.UTF_8); // minute 00-59

        GameHistoryRepository.LoadResult loaded = repository.loadAll();

        assertEquals(List.of(1), loaded.entries().stream().map(GameHistoryEntry::gameId).toList());
        assertEquals(LocalDateTime.of(2028, 2, 29, 10, 0), loaded.entries().get(0).endedAt());
        assertEquals(7, loaded.skippedRows());
    }

    @Test
    void ut16_fileWithOlderShortHeaderIsStillRead() throws IOException {
        Files.writeString(file, SHORT_HEADER_LINE + "\n1,easy,01/12/2026;10:00:00,A,B,,,00:10:00\n",
                StandardCharsets.UTF_8);

        GameHistoryRepository.LoadResult loaded = repository.loadAll();
        assertEquals(1, loaded.entries().size());
        assertEquals(0, loaded.skippedRows());
        assertEquals(2, repository.save(twoPlayers()).gameId());
    }

    @Test
    void ut17_defaultLocationIsInTheUsersOwnDataFolder() {
        Path expected = Path.of(System.getProperty("user.home"), ".koala-ludo", "history", "game_history.csv");

        assertEquals(expected, GameHistoryRepository.atDefaultLocation().file());
    }

    @Test
    void ut18_firstSaveCreatesTheHistoryFolderInsideTheAppFolder() throws IOException {
        Path appFolder = folder.resolve("home").resolve(".koala-ludo");
        GameHistoryRepository local = GameHistoryRepository.inAppFolder(appFolder);

        local.save(twoPlayers());

        assertEquals(appFolder.resolve("history").resolve("game_history.csv"), local.file());
        assertTrue(Files.isRegularFile(local.file()));
        assertEquals(1, local.loadAll().entries().size());
    }

    @Test
    void ut19_eachComputerKeepsItsOwnHistory() throws IOException {
        GameHistoryRepository first = GameHistoryRepository.inAppFolder(folder.resolve("computer-1"));
        GameHistoryRepository second = GameHistoryRepository.inAppFolder(folder.resolve("computer-2"));

        first.save(twoPlayers());
        first.save(result(Difficulty.HARD, 61, LocalDateTime.of(2026, 12, 14, 9, 0, 0), "Omer", "Diana"));
        GameHistoryEntry onSecond = second.save(
                result(Difficulty.MEDIUM, 300, LocalDateTime.of(2026, 12, 14, 10, 0, 0), "Dor", "Gal"));

        assertEquals(2, first.loadAll().entries().size());
        assertEquals(List.of("Dor"), second.loadAll().entries().stream().map(e -> e.nameAt(1)).toList());
        assertEquals(1, onSecond.gameId(), "ids are counted per computer");
    }

    @Test
    void ut20_officialTemplateFileIsReadAndExtended() throws IOException {
        // The course file "History-DataBase Template - Game.csv" as published: Windows line breaks,
        // no byte order mark, and a space after the timestamp of the sample row.
        Files.writeString(file, HEADER_LINE + "\r\n1,hard,19/10/2026;12:01:00 ,Mor,Noy,Safa,Muhammed,01:05:04",
                StandardCharsets.UTF_8);

        GameHistoryRepository.LoadResult before = repository.loadAll();
        GameHistoryEntry saved = repository.save(twoPlayers());

        assertEquals(1, before.entries().size());
        assertEquals(0, before.skippedRows());
        assertEquals(List.of("Mor", "Noy", "Safa", "Muhammed"), before.entries().get(0).placeNames());
        assertEquals(3_904, before.entries().get(0).durationSeconds());
        assertEquals(2, saved.gameId());
        assertEquals(List.of(2, 1), repository.loadAll().entries().stream().map(GameHistoryEntry::gameId).toList());
    }

    @Test
    void ut21_fileWithThePreviousDurationHeaderIsStillRead() throws IOException {
        Files.writeString(file, PREVIOUS_HEADER_LINE + "\n1,easy,01/12/2026;10:00:00,A,B,,,00:10:00\n",
                StandardCharsets.UTF_8);

        GameHistoryRepository.LoadResult loaded = repository.loadAll();

        assertEquals(1, loaded.entries().size());
        assertEquals(0, loaded.skippedRows());
        assertEquals(2, repository.save(twoPlayers()).gameId());
    }

    /** An old build's history file next to the JAR: previous header and two games. */
    private Path legacyFile(String name) throws IOException {
        Path jarFolder = Files.createDirectories(folder.resolve(name));
        Path legacy = jarFolder.resolve("game_history.csv");
        Files.writeString(legacy, "\uFEFF" + PREVIOUS_HEADER_LINE + "\n"
                + "1,easy,01/12/2026;10:00:00,Gal,Dor,,,00:10:00\n"
                + "7,hard,02/12/2026;11:30:00,Omer,Diana,Dor,,00:42:05\n", StandardCharsets.UTF_8);
        return legacy;
    }

    @Test
    void ut22_gamesOfAnOlderBuildAreMovedOnceToTheComputersHistory() throws IOException {
        Path legacy = legacyFile("jar-folder");
        GameHistoryRepository local = GameHistoryRepository.inAppFolder(folder.resolve("home"));

        assertEquals(java.util.Optional.of(legacy.toAbsolutePath().normalize()),
                local.importLegacyHistory(List.of(legacy)));

        List<String> lines = Files.readAllLines(local.file(), StandardCharsets.UTF_8);
        assertEquals("\uFEFF" + HEADER_LINE, lines.get(0), "the new file gets the template header");
        assertEquals(List.of("1,easy,01/12/2026;10:00:00,Gal,Dor,,,00:10:00",
                "7,hard,02/12/2026;11:30:00,Omer,Diana,Dor,,00:42:05"), lines.subList(1, lines.size()));
        assertEquals(List.of(7, 1), local.loadAll().entries().stream().map(GameHistoryEntry::gameId).toList());
        assertEquals(8, local.save(twoPlayers()).gameId(), "new ids continue after the old ones");
    }

    @Test
    void ut23_oldFileIsRenamedSoItIsNotImportedAgainElsewhere() throws IOException {
        Path legacy = legacyFile("jar-folder");
        GameHistoryRepository local = GameHistoryRepository.inAppFolder(folder.resolve("home"));
        local.importLegacyHistory(List.of(legacy));

        assertFalse(Files.exists(legacy));
        assertTrue(Files.isRegularFile(legacy.resolveSibling("game_history.csv.migrated")));
        GameHistoryRepository otherComputer = GameHistoryRepository.inAppFolder(folder.resolve("other-home"));
        assertTrue(otherComputer.importLegacyHistory(List.of(legacy)).isEmpty());
        assertFalse(Files.exists(otherComputer.file()));
    }

    @Test
    void ut24_existingHistoryOfThisComputerIsNeverReplaced() throws IOException {
        GameHistoryRepository local = GameHistoryRepository.inAppFolder(folder.resolve("home"));
        local.save(twoPlayers());
        String before = Files.readString(local.file(), StandardCharsets.UTF_8);
        Path legacy = legacyFile("jar-folder");

        assertTrue(local.importLegacyHistory(List.of(legacy)).isEmpty());
        assertEquals(before, Files.readString(local.file(), StandardCharsets.UTF_8));
        assertTrue(Files.exists(legacy), "the old file is left alone");
    }

    @Test
    void ut25_filesThatAreNotAHistoryOrHaveNoGamesAreSkipped() throws IOException {
        Path other = Files.createDirectories(folder.resolve("a")).resolve("game_history.csv");
        Files.writeString(other, "name,score\nGal,10\n", StandardCharsets.UTF_8);
        Path headerOnly = Files.createDirectories(folder.resolve("b")).resolve("game_history.csv");
        Files.writeString(headerOnly, HEADER_LINE + "\n", StandardCharsets.UTF_8);
        Path legacy = legacyFile("c");
        GameHistoryRepository local = GameHistoryRepository.inAppFolder(folder.resolve("home"));

        assertEquals(java.util.Optional.of(legacy.toAbsolutePath().normalize()), local.importLegacyHistory(
                List.of(folder.resolve("missing.csv"), other, headerOnly, legacy)), "the first real history is used");
        assertTrue(Files.exists(other) && Files.exists(headerOnly), "skipped files are not renamed");
        assertEquals(2, local.loadAll().entries().size());
    }

    // ---------- QA fixes 17.12: broken encoding, damaged rows, concurrent saves, backups ----------

    /** Hebrew text in the Windows Hebrew code page, as Excel writes a "CSV (comma delimited)" file. */
    private static byte[] windowsHebrew(String text) {
        return text.getBytes(Charset.forName("windows-1255"));
    }

    /** UTF-8 bytes of the text. */
    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    /** Join byte arrays into one file content. */
    private static byte[] join(byte[]... parts) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        for (byte[] part : parts) bytes.writeBytes(part);
        return bytes.toByteArray();
    }

    private List<Integer> loadedIds() throws IOException {
        return repository.loadAll().entries().stream().map(GameHistoryEntry::gameId).toList();
    }

    @Test
    void ut26_rowWithBrokenEncodingIsSkippedAndTheOtherRowsAreShown() throws IOException {
        Files.write(file, join(
                utf8("\uFEFF" + HEADER_LINE + "\r\n1,easy,01/12/2026;10:00:00,גל,דור,,,00:10:00\r\n"),
                utf8("5,medium,02/12/2026;10:00:00,"), windowsHebrew("עומר,דיאנה"), utf8(",,,00:20:00\r\n"),
                utf8("6,hard,03/12/2026;10:00:00,Omer,Diana,,,00:30:00\r\n")));

        GameHistoryRepository.LoadResult loaded = repository.loadAll();

        assertEquals(List.of(6, 1), loaded.entries().stream().map(GameHistoryEntry::gameId).toList());
        assertEquals(List.of("גל", "דור", "", ""), loaded.entries().get(1).placeNames());
        assertEquals(1, loaded.skippedRows(), "only the row with the broken bytes is damaged");
    }

    @Test
    void ut27_fileSavedAgainByExcelInWindowsHebrewStillWorks() throws IOException {
        byte[] excelFile = join(utf8(HEADER_LINE + "\r\n1,easy,01/12/2026;10:00:00,"), windowsHebrew("גל,דור"),
                utf8(",,,00:10:00\r\n2,medium,02/12/2026;10:00:00,"), windowsHebrew("עומר,דיאנה,גל"),
                utf8(",,00:20:00\r\n"));
        Files.write(file, excelFile);

        GameHistoryRepository.LoadResult before = repository.loadAll();
        GameHistoryEntry saved = repository.save(twoPlayers());

        assertTrue(before.isEmpty());
        assertEquals(2, before.skippedRows(), "both rows are damaged, but reading does not fail");
        assertEquals(3, saved.gameId(), "the ids of the damaged rows are not used again");
        byte[] after = Files.readAllBytes(file);
        assertArrayEquals(excelFile, java.util.Arrays.copyOf(after, excelFile.length), "old rows are not changed");
        assertEquals(List.of(3), loadedIds());
    }

    @Test
    void ut28_malformedRowsAreDetected() throws IOException {
        Files.writeString(file, HEADER_LINE + "\n"
                + "1,easy,01/12/2026;10:00:00,A,B,,,00:10:00\n"            // valid
                + "+2,easy,01/12/2026;10:00:00,A,B,,,00:10:00\n"           // id with a sign
                + "3,easy,01/12/2026;10:00:00,A,B,,,1:2:3\n"               // duration is not HH:MM:SS
                + "4,easy,01/12/2026;10:00:00,A,B,,,-01:00:00\n"           // negative duration
                + "5,easy,01/12/2026;10:00:00,A,,C,,00:10:00\n"            // name after an empty place
                + "6,easy,01/12/2026;10:00:00,A,,,,00:10:00\n"             // only one player
                + "7,easy,01/12/2026;10:00:00,Gal,gal,,,00:10:00\n"        // the same player twice
                + "8,easy,01/12/2026;10:00:00,\"Gal\"x,B,,,00:10:00\n"     // text after a closing quote
                + "9,easy,01/12/2026;10:00:00,Ga\"l,B,,,00:10:00\n"        // quote inside a plain value
                + "10,easy,01/12/2026;10:00:00,G\tal,B,,,00:10:00\n"       // control character
                + "11,easy,01/12/2026;10:00:00,G\uFFFDl,B,,,00:10:00\n"    // replacement character
                + "12,medium,02/12/2026;11:00:00,\"C, D\",E,F,G,00:20:00\n", // valid, quoted comma
                StandardCharsets.UTF_8);

        GameHistoryRepository.LoadResult loaded = repository.loadAll();

        assertEquals(List.of(12, 1), loaded.entries().stream().map(GameHistoryEntry::gameId).toList());
        assertEquals(10, loaded.skippedRows());
    }

    @Test
    void ut29_secondRowWithTheSameIdIsDamaged() throws IOException {
        Files.writeString(file, HEADER_LINE + "\n"
                + "1,easy,01/12/2026;10:00:00,A,B,,,00:10:00\n"
                + "2,easy,02/12/2026;10:00:00,Gal,Dor,,,00:10:00\n"
                + "2,hard,03/12/2026;10:00:00,Omer,Diana,,,00:10:00\n", StandardCharsets.UTF_8);

        GameHistoryRepository.LoadResult loaded = repository.loadAll();

        assertEquals(List.of(2, 1), loaded.entries().stream().map(GameHistoryEntry::gameId).toList());
        assertEquals("Gal", loaded.entries().get(0).nameAt(1), "the first row with the id is the one shown");
        assertEquals(1, loaded.skippedRows());
        assertEquals(3, repository.save(twoPlayers()).gameId());
    }

    @Test
    void ut30_timestampWrittenLikeTheHeaderAndHeaderAfterBlankLineAreRead() throws IOException {
        Files.writeString(file, "\n" + HEADER_LINE + "\n1,hard,19/10/2026; 12:01:00,Mor,Noy,,,01:05:04\n",
                StandardCharsets.UTF_8);

        GameHistoryRepository.LoadResult loaded = repository.loadAll();

        assertEquals(1, loaded.entries().size());
        assertEquals(0, loaded.skippedRows(), "the header is not counted as a damaged row");
        assertEquals(LocalDateTime.of(2026, 10, 19, 12, 1, 0), loaded.entries().get(0).endedAt());
    }

    @Test
    void ut31_repositoriesSavingAtTheSameTimeNeverRepeatAnId() throws Exception {
        int writers = 8;
        int gamesEach = 25;
        ExecutorService pool = Executors.newFixedThreadPool(writers);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<List<Integer>>> results = new ArrayList<>();
            for (int w = 0; w < writers; w++) {
                GameHistoryRepository own = new GameHistoryRepository(file); // like another game window
                results.add(pool.submit(() -> {
                    start.await();
                    List<Integer> ids = new ArrayList<>();
                    for (int g = 0; g < gamesEach; g++) ids.add(own.save(twoPlayers()).gameId());
                    return ids;
                }));
            }
            start.countDown();
            List<Integer> returned = new ArrayList<>();
            for (Future<List<Integer>> result : results) returned.addAll(result.get(60, TimeUnit.SECONDS));

            List<Integer> expected = IntStream.rangeClosed(1, writers * gamesEach).boxed().toList();
            assertEquals(expected, returned.stream().sorted().toList(), "every save got its own id");
            GameHistoryRepository.LoadResult loaded = repository.loadAll();
            assertEquals(0, loaded.skippedRows());
            assertEquals(expected, loaded.entries().stream().map(GameHistoryEntry::gameId).sorted().toList());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void ut32_twoRunningCopiesOfTheGameNeverWriteTheSameId() throws Exception {
        int gamesEach = 25;
        Path startSignal = folder.resolve("start");
        List<Process> copies = new ArrayList<>();
        List<Path> logs = new ArrayList<>();
        for (int copy = 0; copy < 2; copy++) {
            Path log = folder.resolve("copy-" + copy + ".log");
            logs.add(log);
            copies.add(new ProcessBuilder(javaCommand(), "-cp", testClassPath(), HistoryWriterProcess.class.getName(),
                    file.toString(), Integer.toString(gamesEach), startSignal.toString())
                    .redirectErrorStream(true).redirectOutput(log.toFile()).start());
        }
        Files.createFile(startSignal); // both copies start saving together
        for (int copy = 0; copy < copies.size(); copy++) {
            assertTrue(copies.get(copy).waitFor(120, TimeUnit.SECONDS), "copy " + copy + " did not finish");
            assertEquals(0, copies.get(copy).exitValue(), Files.readString(logs.get(copy)));
        }

        GameHistoryRepository.LoadResult loaded = repository.loadAll();
        assertEquals(0, loaded.skippedRows());
        assertEquals(IntStream.rangeClosed(1, 2 * gamesEach).boxed().toList(),
                loaded.entries().stream().map(GameHistoryEntry::gameId).sorted().toList());
    }

    /** The java program of the JVM that runs the tests. */
    private static String javaCommand() {
        return Path.of(System.getProperty("java.home"), "bin", "java").toString();
    }

    /** Folders (or JARs) of the game classes and of the test classes, for the second copy. */
    private static String testClassPath() throws Exception {
        return String.join(File.pathSeparator,
                Path.of(GameHistoryRepository.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString(),
                Path.of(HistoryWriterProcess.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
    }

    @Test
    void ut33_anOlderBackupIsNeverOverwritten() throws IOException {
        Path legacy = legacyFile("jar-folder");
        Path firstBackup = legacy.resolveSibling("game_history.csv.migrated");
        Files.writeString(firstBackup, "games of an earlier update", StandardCharsets.UTF_8);

        GameHistoryRepository.inAppFolder(folder.resolve("home")).importLegacyHistory(List.of(legacy));
        legacyFile("jar-folder"); // an old build ran again and wrote a new file next to the JAR
        GameHistoryRepository.inAppFolder(folder.resolve("other-user")).importLegacyHistory(List.of(legacy));

        assertEquals("games of an earlier update", Files.readString(firstBackup, StandardCharsets.UTF_8));
        assertTrue(Files.isRegularFile(legacy.resolveSibling("game_history.csv.2.migrated")));
        assertTrue(Files.isRegularFile(legacy.resolveSibling("game_history.csv.3.migrated")));
        assertFalse(Files.exists(legacy));
    }

    @Test
    void ut34_oldFileWithBrokenEncodingIsStillMovedByteForByte() throws IOException {
        Path jarFolder = Files.createDirectories(folder.resolve("jar-folder"));
        Path legacy = jarFolder.resolve("game_history.csv");
        byte[] brokenRow = join(utf8("7,hard,02/12/2026;11:30:00,"), windowsHebrew("עומר,דיאנה"), utf8(",,,00:42:05"));
        Files.write(legacy, join(utf8(PREVIOUS_HEADER_LINE + "\n1,easy,01/12/2026;10:00:00,Gal,Dor,,,00:10:00\n"),
                brokenRow, utf8("\n")));
        GameHistoryRepository local = GameHistoryRepository.inAppFolder(folder.resolve("home"));

        assertTrue(local.importLegacyHistory(List.of(legacy)).isPresent(), "a broken row does not stop the move");

        String lineBreak = System.lineSeparator();
        assertArrayEquals(join(utf8("\uFEFF" + HEADER_LINE + lineBreak + "1,easy,01/12/2026;10:00:00,Gal,Dor,,,00:10:00"
                + lineBreak), brokenRow, utf8(lineBreak)), Files.readAllBytes(local.file()));
        GameHistoryRepository.LoadResult loaded = local.loadAll();
        assertEquals(1, loaded.entries().size());
        assertEquals(1, loaded.skippedRows());
        assertEquals(8, local.save(twoPlayers()).gameId());
    }

    @Test
    void ut35_saveCreatesItsLockFileNextToTheHistoryFile() throws IOException {
        repository.save(twoPlayers());

        assertTrue(Files.isRegularFile(folder.resolve("history.csv.lock")));
        assertEquals(1, loadedIds().size());
    }

    @Test
    void ut36_extremeGameIsAddedWithoutChangingOlderRows() throws IOException {
        repository.save(twoPlayers());
        repository.save(result(Difficulty.HARD, 3600, LocalDateTime.of(2026, 12, 20, 18, 0, 0), "Omer", "Diana"));
        List<String> before = dataLines();

        repository.save(result(Difficulty.EXTREME, 5025, LocalDateTime.of(2026, 12, 24, 19, 30, 0),
                "Gal", "Omer", "Diana", "Dor"));

        assertEquals(before, dataLines().subList(0, 2));
        assertEquals("3,extreme,24/12/2026;19:30:00,Gal,Omer,Diana,Dor,01:23:45", dataLines().get(2));
        GameHistoryRepository.LoadResult loaded = repository.loadAll();
        assertEquals(0, loaded.skippedRows());
        assertEquals(List.of(Difficulty.EXTREME, Difficulty.HARD, Difficulty.EASY),
                loaded.entries().stream().map(GameHistoryEntry::difficulty).toList());
    }
}
