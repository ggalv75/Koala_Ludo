package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The game log shows the steps a piece really moved backward when a shield, a Double Block or the
 * start square shortened the movement. Owner: Gal.
 */
class ShortenedMoveLogTest {

    private static final int DOR = 1;
    private static final int OMER = 2;
    /** Ticket of ScriptedRandom that draws "three steps back" on Extreme. */
    private static final int THREE_BACK = 57;
    private static final String STAYED = "הכלי נשאר במקומו: אין יעד חוקי לאחור";

    @ParameterizedTest(name = "{0} shields on the way: {1} steps back")
    @CsvSource({"1, 2", "2, 1"})
    @DisplayName("Extreme: three steps back shortened by shields logs the real distance")
    void surpriseShortenedByShields(int shields, int actualSteps) {
        GameEngine engine = landOnThreeBack(22, shields);
        assertEquals(22 - actualSteps, engine.state().piece(0).step());
        assertTrue(log(engine).contains("תנועה לאחור: " + actualSteps + " (במקום 3)"), log(engine)::toString);
    }

    @Test
    @DisplayName("Extreme: a surprise without a legal landing logs that the piece stayed")
    void surpriseWithoutLegalLanding() {
        GameEngine engine = landOnThreeBack(22, 3);
        assertEquals(22, engine.state().piece(0).step());
        assertTrue(log(engine).contains(STAYED), log(engine)::toString);
    }

    @Test
    @DisplayName("Extreme: a full three-step surprise adds no line, its name already says three")
    void fullSurpriseAddsNothing() {
        GameEngine engine = landOnThreeBack(22, 0);
        assertEquals(19, engine.state().piece(0).step());
        assertTrue(log(engine).contains("הפתעה: שלושה צעדים לאחור"));
        assertTrue(log(engine).stream().noneMatch(line -> line.contains("תנועה לאחור") || line.equals(STAYED)));
    }

    @Test
    @DisplayName("Extreme: the start of the route shortens the surprise too")
    void surpriseShortenedByTheStart() {
        GameEngine engine = landOnThreeBack(2, 0);
        assertEquals(0, engine.state().piece(0).step());
        assertTrue(log(engine).contains("תנועה לאחור: 2 (במקום 3)"), log(engine)::toString);
    }

    @Test
    @DisplayName("Extreme: a wrong answer shortened by a shield logs the real distance")
    void wrongAnswerShortenedByShield() throws IOException {
        QuestionRepository questions = QuestionRepository.fromResources();
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 2, 2);
        engine.configureQuestions(new QuestionService(questions),
                square -> red(22).equals(square) ? Optional.of(QuestionLevel.HARD) : Optional.empty());
        engine.state().piece(0).moveTo(20);
        shieldAt(engine, 0, 19);
        engine.rollDice();
        engine.movePiece(0);
        ExtremeTestSupport.answer(engine, questions, false);
        assertEquals(20, engine.state().piece(0).step());
        assertTrue(log(engine).contains("חזרה 2 צעדים בעקבות השאלה."), log(engine)::toString);
    }

    @ParameterizedTest(name = "Double Block {0} steps behind: {1}")
    @CsvSource({"2, תנועה לאחור: 1 (במקום 3)", "3, תנועה לאחור: 2 (במקום 3)", "4, תנועה לאחור: 3"})
    @DisplayName("Hard: moving an opponent's piece back logs the die and the real distance")
    void opponentMoveShortenedByDoubleBlock(int distance, String expected) {
        GameEngine engine = new GameEngine(plainHardBoard(), List.of("Gal", "Dor", "Omer"),
                List.of(PlayerColor.RED, PlayerColor.GREEN, PlayerColor.YELLOW),
                new Dice(new TestSupport.ScriptedRandom(5)), new TestSupport.ManualClock(), new SurpriseSelector());
        GameState state = engine.state();
        Piece moved = state.piecesOf(state.players().get(DOR)).get(0);
        moved.moveTo(28);
        Position block = state.board().positionOf(moved.color(), 28 - distance);
        ExtremeTestSupport.put(engine, OMER, 0, block);
        ExtremeTestSupport.put(engine, OMER, 1, block);
        state.setLastRoll(new DiceRoll(1));
        state.setLegalMoves(List.of(new Move(moved.id(), 28, 27, false, false)));
        state.setPhase(GameState.Phase.WAITING_FOR_SURPRISE_CHOICE);

        assertTrue(engine.selectSurpriseOpponentPiece(moved.id()));   // die 5: three steps back

        assertEquals(Math.max(25, 29 - distance), moved.step());
        assertTrue(log(engine).contains("קוביית ההפתעה: 5 - " + expected), log(engine)::toString);
    }

    /** Gal lands on a "three steps back" surprise; the given number of shields stand on its farthest targets. */
    private static GameEngine landOnThreeBack(int surpriseStep, int shields) {
        GameEngine engine = ExtremeTestSupport.engine(
                ExtremeTestSupport.boardWithSurpriseAt(red(surpriseStep)), 2,
                new Dice(new TestSupport.ScriptedRandom(2, 2)),
                new SurpriseSelector(new TestSupport.ScriptedRandom(THREE_BACK)));
        engine.state().piece(0).moveTo(surpriseStep - 2);
        for (int i = 0; i < shields; i++) shieldAt(engine, i, surpriseStep - 3 + i);
        engine.rollDice();
        engine.movePiece(0);
        return engine;
    }

    /** A piece of Dor with a shield, on the given step of Gal's route. */
    private static void shieldAt(GameEngine engine, int number, int redStep) {
        Piece piece = ExtremeTestSupport.put(engine, DOR, number, red(redStep));
        engine.state().cardTurn().addShield(piece.id());
    }

    /** The Hard board without random squares. */
    private static Board plainHardBoard() {
        HardBoardLayout layout = new HardBoardLayout();
        return new Board(Difficulty.HARD, layout.fixedCells(), layout.routes(), layout.castleCorners(),
                layout.centerCorner());
    }

    private static List<String> log(GameEngine engine) {
        return engine.state().recentLog();
    }

    private static Position red(int step) {
        return new HardBoardLayout().routes().get(PlayerColor.RED).get(step);
    }
}
