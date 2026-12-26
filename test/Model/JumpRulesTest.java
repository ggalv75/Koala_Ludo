package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Snakes and ladders in the engine (Koala-Extreme-Final, p. 2 and 5). Red steps 20 and 28 are two
 * regular squares of the outer track that all four routes pass in the same order.
 * Owner: Gal (Extreme).
 */
class JumpRulesTest {

    private static final int GAL = 0;
    private static final int DOR = 1;
    private static final int OMER = 2;

    private static final Position LOW = red(20);
    private static final Position HIGH = red(28);
    private static final Jump LADDER = new Jump(LOW, HIGH, Jump.Kind.LADDER, 8);
    private static final Jump SNAKE = new Jump(HIGH, LOW, Jump.Kind.SNAKE, 8);

    // ---------- the jump itself ----------

    @ParameterizedTest
    @DisplayName("A ladder takes the pieces of every colour to the same square")
    @EnumSource(PlayerColor.class)
    void ladderMovesEveryColour(PlayerColor color) {
        assertEquals(HIGH, landWithColour(color, LADDER));
    }

    @ParameterizedTest
    @DisplayName("A snake takes the pieces of every colour back to the same square")
    @EnumSource(PlayerColor.class)
    void snakeMovesEveryColour(PlayerColor color) {
        assertEquals(LOW, landWithColour(color, SNAKE));
    }

    @Test
    @DisplayName("Passing over the entry does not activate it")
    void passingOverTheEntryDoesNothing() {
        GameEngine engine = engineBefore(LADDER, 2, 3);
        land(engine);
        assertEquals(21, engine.state().piece(0).step());
    }

    @Test
    @DisplayName("Both movements are published in order and the turn passes once")
    void publishesLandingAndJump() {
        GameEngine engine = engineBefore(LADDER, 2, 2);
        List<Move> moves = new ArrayList<>();
        engine.addListener(new GameListener() {
            @Override public void onPieceMoved(Move move) { moves.add(move); }
        });
        land(engine);
        assertEquals(List.of(new Move(0, 18, 20, false, false), Move.jump(0, 20, 28)), moves);
        assertEquals(DOR, engine.state().currentPlayerIndex());
        assertEquals(GameState.Phase.WAITING_FOR_ROLL, engine.state().phase());
    }

    // ---------- captures ----------

    @Test
    @DisplayName("Example, p. 4: a rival on the entry and a rival on the target both return to the castle")
    void capturesOnTheEntryAndOnTheTarget() {
        GameEngine engine = engineBefore(LADDER, 3, 2);
        Piece onEntry = ExtremeTestSupport.put(engine, DOR, 0, LOW);
        Piece onTarget = ExtremeTestSupport.put(engine, OMER, 0, HIGH);
        land(engine);
        assertTrue(onEntry.isInCastle());
        assertTrue(onTarget.isInCastle());
        assertEquals(28, engine.state().piece(0).step());
    }

    // ---------- blocked jumps ----------

    @ParameterizedTest(name = "block on red step {0}")
    @DisplayName("A rival Double Block on the way or on the target leaves the piece on the ladder's entry")
    @ValueSource(ints = {21, 24, 28})
    void rivalBlockStopsTheLadder(int blockedStep) {
        GameEngine engine = engineBefore(LADDER, 2, 2);
        putBlock(engine, DOR, red(blockedStep));
        land(engine);
        assertEquals(20, engine.state().piece(0).step());
        assertEquals(DOR, engine.state().currentPlayerIndex(), "The turn goes on as usual");
    }

    @ParameterizedTest(name = "block on red step {0}")
    @DisplayName("The same for a snake")
    @ValueSource(ints = {27, 24, 20})
    void rivalBlockStopsTheSnake(int blockedStep) {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(SNAKE), 2);
        Piece piece = ExtremeTestSupport.put(engine, GAL, 0, HIGH);
        putBlock(engine, DOR, red(blockedStep));
        assertTrue(JumpRules.follow(engine.state(), piece, SNAKE).isEmpty());
    }

    @Test
    @DisplayName("A rival block next to the jump, and the player's own block on it, do not stop it")
    void otherBlocksDoNotStopTheJump() {
        GameEngine engine = engineBefore(LADDER, 2, 2);
        putBlock(engine, DOR, red(29));
        engine.state().piece(1).moveTo(24);
        engine.state().piece(2).moveTo(24);
        land(engine);
        assertEquals(28, engine.state().piece(0).step());
    }

    @Test
    @DisplayName("A snake that would go back past the start square leaves the piece on its entry")
    void snakeDoesNotGoBackPastTheStart() {
        PlayerColor green = PlayerColor.GREEN;
        Board board = ExtremeTestSupport.plainBoard();
        Position entry = red(3);
        Position target = board.positionOf(green, ExtremeTestSupport.stepOn(board, green, entry) - 8);
        Jump snake = new Jump(entry, target, Jump.Kind.SNAKE, 8);
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(snake), 2, 2, 2);
        engine.state().piece(0).moveTo(1);
        land(engine);
        assertEquals(3, engine.state().piece(0).step());
    }

    // ---------- landings that do not come from the dice ----------

    @Test
    @DisplayName("P. 2: a landing caused by a surprise activates the snake")
    void surpriseLandingActivatesTheSnake() {
        Board board = ExtremeTestSupport.boardWithSurpriseAt(red(31), SNAKE);
        SurpriseSelector threeBack =
                new SurpriseSelector(new TestSupport.ScriptedRandom(57)); // ScriptedRandom input 57 produces ticket 56
        GameEngine engine = ExtremeTestSupport.engine(board, 2,
                new Dice(new TestSupport.ScriptedRandom(1, 2)), threeBack);
        engine.state().piece(0).moveTo(30);
        land(engine);                               // 31, surprise: back to 28, snake: back to 20
        assertEquals(20, engine.state().piece(0).step());
        assertEquals(DOR, engine.state().currentPlayerIndex());
    }

    @Test
    @DisplayName("P. 2: a landing caused by an answer activates the ladder, and the turn continues after it")
    void answerLandingActivatesTheLadder() throws IOException {
        QuestionRepository questions = QuestionRepository.fromResources();
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(LADDER), 2, 1, 2);
        engine.configureQuestions(new QuestionService(questions),
                square -> red(19).equals(square) ? Optional.of(QuestionLevel.EASY) : Optional.empty());
        engine.state().piece(0).moveTo(18);
        land(engine);
        int id = engine.state().activeQuestion().orElseThrow().id();
        int correct = 0;
        while (!questions.isCorrect(id, correct)) correct++;

        engine.submitQuestionAnswer(correct);       // easy: one step forward, to the ladder

        assertEquals(28, engine.state().piece(0).step());
        assertEquals(DOR, engine.state().currentPlayerIndex());
    }

    // ---------- board configuration ----------

    @Test
    @DisplayName("A square cannot belong to two jumps and special squares cannot be jump ends")
    void boardRejectsInvalidJumps() {
        Jump sharesTarget = new Jump(red(30), HIGH, Jump.Kind.SNAKE, 2);
        assertThrows(IllegalArgumentException.class, () -> ExtremeTestSupport.plainBoard(LADDER, SNAKE));
        assertThrows(IllegalArgumentException.class, () -> ExtremeTestSupport.plainBoard(LADDER, sharesTarget));
        Jump fromStart = new Jump(red(0), red(8), Jump.Kind.LADDER, 8);
        assertThrows(IllegalArgumentException.class, () -> ExtremeTestSupport.plainBoard(fromStart));
        assertThrows(IllegalArgumentException.class, () -> new Jump(LOW, LOW, Jump.Kind.LADDER, 8));
        assertThrows(IllegalArgumentException.class, () -> new Jump(LOW, HIGH, Jump.Kind.LADDER, 0));
    }

    @ParameterizedTest
    @DisplayName("Regression: the three original levels have no jumps")
    @EnumSource(value = Difficulty.class, names = "EXTREME", mode = EnumSource.Mode.EXCLUDE)
    void originalLevelsHaveNoJumps(Difficulty difficulty) {
        assertTrue(ExtremeTestSupport.engine(difficulty, 2).state().board().jumps().isEmpty());
    }

    // ---------- helpers ----------

    private static Position red(int step) {
        return new HardBoardLayout().routes().get(PlayerColor.RED).get(step);
    }

    /** Gal's first piece two steps before the entry; the scripted throw is step x (2 - 1). */
    private static GameEngine engineBefore(Jump jump, int players, int step) {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(jump), players, step, 2);
        engine.state().piece(0).moveTo(18);
        return engine;
    }

    /** Roll and move Gal's first piece. */
    private static void land(GameEngine engine) {
        assertEquals(GAL, engine.state().currentPlayerIndex());
        engine.rollDice();
        assertTrue(engine.movePiece(0));
    }

    /** The square a piece of the colour reaches after landing on the entry of the jump. */
    private static Position landWithColour(PlayerColor color, Jump jump) {
        Board board = ExtremeTestSupport.plainBoard(jump);
        PlayerColor other = color == PlayerColor.RED ? PlayerColor.BLUE : PlayerColor.RED;
        GameEngine engine = new GameEngine(board, List.of("Gal", "Dor"), List.of(color, other),
                new Dice(new TestSupport.ScriptedRandom(1, 2)), new TestSupport.ManualClock(), new SurpriseSelector());
        engine.state().piece(0).moveTo(ExtremeTestSupport.stepOn(board, color, jump.entry()) - 1);
        land(engine);
        return engine.state().positionOf(engine.state().piece(0));
    }

    private static void putBlock(GameEngine engine, int playerIndex, Position square) {
        ExtremeTestSupport.put(engine, playerIndex, 0, square);
        ExtremeTestSupport.put(engine, playerIndex, 1, square);
    }
}