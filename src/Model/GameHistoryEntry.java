package Model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * One row of the game history file (SRS FR-50, FR-51): the fields of the course CSV schema,
 * in the schema's order. A game of 2-3 players leaves the unused place fields empty.
 */
public record GameHistoryEntry(int gameId, Difficulty difficulty, LocalDateTime endedAt,
                               List<String> placeNames, long durationSeconds) {

    /**
     * FR-51: timestamp format DD/MM/YYYY;HH:MM:SS. STRICT resolving rejects dates that do not
     * exist, such as 31/02 or 29/02 in a non-leap year, instead of moving them to a valid day
     * (FR-53: such a row is damaged and is not shown).
     */
    public static final DateTimeFormatter TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/uuuu;HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);

    /** Validate the values and always keep exactly four place fields. */
    public GameHistoryEntry {
        if (gameId < 1) throw new IllegalArgumentException("gameID must be a positive integer: " + gameId);
        Objects.requireNonNull(difficulty, "difficulty");
        Objects.requireNonNull(endedAt, "endedAt");
        if (durationSeconds < 0) throw new IllegalArgumentException("Duration cannot be negative");
        Objects.requireNonNull(placeNames, "placeNames");
        if (placeNames.size() > GameRules.MAX_PLAYERS) {
            throw new IllegalArgumentException("At most " + GameRules.MAX_PLAYERS + " places");
        }
        List<String> places = new ArrayList<>();
        for (String name : placeNames) places.add(name == null ? "" : name);
        while (places.size() < GameRules.MAX_PLAYERS) places.add("");
        placeNames = List.copyOf(places);
    }

    /** Build the row for a finished game, with the names in ranking order. */
    public static GameHistoryEntry fromResult(int gameId, GameResult result) {
        Objects.requireNonNull(result, "result");
        List<String> names = result.standings().stream().map(GameResult.Standing::name).toList();
        return new GameHistoryEntry(gameId, result.difficulty(), result.endedAt(), names, result.durationSeconds());
    }

    /** The difficulty as written in the file: easy, medium, hard or extreme. */
    public String difficultyCode() { return difficulty.name().toLowerCase(Locale.ROOT); }

    /** End date and time as written in the file. */
    public String formattedTimestamp() { return TIMESTAMP_FORMAT.format(endedAt); }

    /** Duration as written in the file, HH:MM:SS. */
    public String formattedDuration() { return GameClock.format(durationSeconds); }

    /** Name in the given place (1-4), or an empty string when nobody finished in that place. */
    public String nameAt(int place) {
        if (place < 1 || place > GameRules.MAX_PLAYERS) throw new IllegalArgumentException("place: " + place);
        return placeNames.get(place - 1);
    }
}
