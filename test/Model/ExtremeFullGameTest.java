package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Whole Extreme games from the first throw to the history file (Koala-Extreme-Final, p. 6): random
 * boards with two ladders and two snakes, random moves, answers and cards. The seeds are fixed, so a
 * failure can be repeated. Owner: Gal (Extreme).
 */
class ExtremeFullGameTest {

    private static final int GAMES_EACH = 15;
    private static final int MAX_ACTIONS = 100_000;

    @TempDir
    Path folder;

    @ParameterizedTest(name = "{0} players")
    @DisplayName("Every game ends with a full ranking and one history row at the Extreme level")
    @ValueSource(ints = {2, 3, 4})
    void gamesEndAndAreSaved(int playerCount) throws IOException {
        QuestionRepository questions = QuestionRepository.fromResources();
        GameHistoryRepository history = new GameHistoryRepository(folder.resolve("history.csv"));
        int jumps = 0;
        int lockedThrows = 0;
        for (int seed = 1; seed <= GAMES_EACH; seed++) {
            Random random = new Random(1000L * playerCount + seed);
            GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.randomBoardWithJumps(random, 2),
                    playerCount, new Dice(random), new SurpriseSelector(random));
            engine.configureQuestions(new QuestionService(questions));
            JumpCounter counter = new JumpCounter(engine.state());
            engine.addListener(counter);

            lockedThrows += play(engine, random);

            jumps += counter.jumps;
            GameState state = engine.state();
            assertEquals(GameState.Phase.GAME_OVER, state.phase(), "seed " + seed);
            assertEquals(IntStream.rangeClosed(1, playerCount).boxed().toList(),
                    state.result().standings().stream().map(GameResult.Standing::rank).toList());
            history.save(state.result());
        }
        List<GameHistoryEntry> saved = history.loadAll().entries();
        assertEquals(GAMES_EACH, saved.size());
        assertTrue(saved.stream().allMatch(entry -> entry.difficulty() == Difficulty.EXTREME));
        assertTrue(jumps > 0, "The games really used snakes and ladders");
        assertTrue(lockedThrows > 0, "The games really used the dice lock");
    }

    /** Plays random legal actions until the game ends and returns how many throws had locked dice. */
    private static int play(GameEngine engine, Random random) {
        GameState state = engine.state();
        int lockedThrows = 0;
        for (int action = 0; action < MAX_ACTIONS && state.phase() != GameState.Phase.GAME_OVER; action++) {
            switch (state.phase()) {
                case WAITING_FOR_ROLL -> {
                    if (state.cardWindow() == CardWindow.BEFORE_FIRST_THROW) buyRandomCard(state, random);
                    boolean locked = state.diceLocked();
                    engine.rollDice();
                    if (locked) {
                        lockedThrows++;
                        assertFalse(state.latestRoll().hasMultiplier(), "Locked dice roll no multiplier");
                    }
                }
                case WAITING_FOR_MOVE, WAITING_FOR_SURPRISE_CHOICE -> {
                    List<Move> moves = state.legalMoves();
                    assertTrue(engine.movePiece(moves.get(random.nextInt(moves.size())).pieceId()));
                }
                case WAITING_FOR_QUESTION_ANSWER -> engine.submitQuestionAnswer(random.nextInt(4));
                default -> fail("The engine stopped in " + state.phase());
            }
            for (Piece piece : state.pieces()) {
                assertTrue(piece.step() >= Piece.IN_CASTLE && piece.step() <= state.board().finishStep());
            }
        }
        return lockedThrows;
    }

    private static void buyRandomCard(GameState state, Random random) {
        boolean bought = switch (random.nextInt(4)) {
            case 0 -> CardTurnRules.armConditionalReroll(state);
            case 1 -> CardTurnRules.lockDice(state, state.players().get(random.nextInt(state.players().size())));
            default -> false;
        };
        if (bought) CardTurnRules.recordCardBought(state);
    }

    /** Counts the movements that started on a jump's entry and ended on its target. */
    private static final class JumpCounter implements GameListener {
        private final GameState state;
        private int jumps;

        JumpCounter(GameState state) { this.state = state; }

        @Override
        public void onPieceMoved(Move move) {
            PlayerColor color = state.piece(move.pieceId()).color();
            Jump jump = state.board().jumpFrom(state.board().positionOf(color, move.fromStep()));
            if (jump != null && jump.signedSteps() == move.steps()
                    && jump.target().equals(state.board().positionOf(color, move.toStep()))) jumps++;
        }
    }
}
