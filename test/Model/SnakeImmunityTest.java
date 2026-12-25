package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Extreme snake immunity, including chained landings and full turns (Koala-Extreme-Final, pp. 3 and 5). */
class SnakeImmunityTest {
    private static final Position ENTRY = red(28);
    private static final Position TARGET = red(24);
    private static final Jump SNAKE = new Jump(ENTRY, TARGET, Jump.Kind.SNAKE, 4);

    @Test
    void activationLeavesChargingAndPurchaseQuotaToTheShop() {
        GameState state = game().state();
        ExtremeEconomy economy = new ExtremeEconomy(2);
        ExtremeCard card = ExtremeCard.SNAKE_IMMUNITY;
        String id = "turn-1-player-0-purchase";
        assertFalse(state.snakeImmunityActive());
        assertTrue(economy.canPurchase(0, card, id));
        assertTrue(CardTurnRules.activateSnakeImmunity(state));
        assertFalse(CardTurnRules.activateSnakeImmunity(state));
        assertEquals(CardWindow.BEFORE_FIRST_THROW, state.cardWindow());
        assertTrue(economy.tryPurchase(0, card, id));
        CardTurnRules.recordCardBought(state);
        assertEquals(80, economy.balanceOf(0));
        assertEquals(CardWindow.CLOSED, state.cardWindow());
        assertFalse(CardTurnRules.armConditionalReroll(state));
    }

    @Test
    void rejectedIfAnotherCardWasBought() {
        GameState state = game().state();
        CardTurnRules.recordCardBought(state);
        assertFalse(CardTurnRules.activateSnakeImmunity(state));
        assertFalse(state.snakeImmunityActive());
    }

    @Test
    void rejectedAfterRollingAndBeforeAnExtraThrow() {
        GameEngine engine = game(6, 2);
        GameState state = engine.state();
        state.piece(0).moveTo(22);
        engine.rollDice();
        assertFalse(CardTurnRules.activateSnakeImmunity(state));
        assertTrue(engine.movePiece(0));
        assertEquals(24, state.piece(0).step());
        assertEquals(0, state.currentPlayerIndex());
        assertEquals(GameState.Phase.WAITING_FOR_ROLL, state.phase());
        assertFalse(CardTurnRules.activateSnakeImmunity(state));
    }

    @Test
    void capturesAtEntryButNeverVisitsTarget() {
        GameEngine engine = game(1, 2);
        GameState state = engine.state();
        state.piece(0).moveTo(27);
        Piece onEntry = ExtremeTestSupport.put(engine, 1, 0, ENTRY);
        Piece onTarget = ExtremeTestSupport.put(engine, 1, 1, TARGET);
        List<Move> moves = new ArrayList<>();
        engine.addListener(new GameListener() {
            @Override public void onPieceMoved(Move move) { moves.add(move); }
        });
        activate(state);
        land(engine, 0);
        assertTrue(onEntry.isInCastle());
        assertEquals(TARGET, state.positionOf(onTarget));
        assertEquals(28, state.piece(0).step());
        assertEquals(1, moves.size());
        assertEquals(1, state.currentPlayerIndex());
        assertFalse(state.snakeImmunityActive());
    }

    @Test
    void protectsTwoPiecesOnSeparateThrowsAndExpiresOnTurnChange() {
        GameEngine engine = game(6, 2, 1, 2);
        GameState state = engine.state();
        state.piece(0).moveTo(22);
        state.piece(1).moveTo(27);
        activate(state);
        land(engine, 0);
        assertEquals(28, state.piece(0).step());
        assertTrue(state.snakeImmunityActive());
        assertEquals(CardWindow.CLOSED, state.cardWindow());
        land(engine, 1);
        assertEquals(28, state.piece(1).step());
        assertEquals(1, state.currentPlayerIndex());
        assertFalse(state.snakeImmunityActive());
        assertEquals(CardWindow.BEFORE_FIRST_THROW, state.cardWindow());
    }

    @Test
    void expiresEvenWhenNobodyMovesAndTheNextPlayerIsSkipped() {
        GameEngine engine = game(1, 2);
        GameState state = engine.state();
        activate(state);
        TurnManager.loseNextTurn(state, state.players().get(1));
        engine.rollDice();
        assertEquals(0, state.currentPlayerIndex());
        assertFalse(state.snakeImmunityActive());
        assertEquals(CardWindow.BEFORE_FIRST_THROW, state.cardWindow());
    }

    @Test
    void immunitySurvivesASpecialThrowFromASurprise() {
        Board board = ExtremeTestSupport.boardWithSurpriseAt(red(27), SNAKE);
        SurpriseSelector extraThrow = new SurpriseSelector(new TestSupport.ScriptedRandom(95));
        GameEngine engine = ExtremeTestSupport.engine(board, 2,
                new Dice(new TestSupport.ScriptedRandom(1, 2, 1, 2)), extraThrow);
        GameState state = engine.state();
        state.piece(0).moveTo(26);
        activate(state);
        land(engine, 0);
        assertTrue(state.specialRollPending());
        assertTrue(state.snakeImmunityActive());
        assertEquals(CardWindow.CLOSED, state.cardWindow());
        land(engine, 0);
        assertEquals(28, state.piece(0).step());
        assertEquals(1, state.currentPlayerIndex());
        assertFalse(state.snakeImmunityActive());
    }

    @Test
    void ladderStillWorks() {
        Jump ladder = new Jump(TARGET, ENTRY, Jump.Kind.LADDER, 4);
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(ladder), 2, 1, 2);
        engine.state().piece(0).moveTo(23);
        activate(engine.state());
        land(engine, 0);
        assertEquals(28, engine.state().piece(0).step());
    }

    @Test
    void immunityDoesNotProtectAnOpponentMovedDuringThisTurn() {
        GameEngine engine = game();
        activate(engine.state());
        Piece opponent = ExtremeTestSupport.put(engine, 1, 0, ENTRY);
        Move move = JumpRules.follow(engine.state(), opponent, SNAKE).orElseThrow();
        assertEquals(opponent.step() - 4, move.toStep());
    }

    @Test
    void questionMovementAlsoRespectsImmunity() throws IOException {
        GameEngine engine = game(1, 2);
        QuestionRepository questions = QuestionRepository.fromResources();
        engine.configureQuestions(new QuestionService(questions),
                square -> red(27).equals(square) ? Optional.of(QuestionLevel.EASY) : Optional.empty());
        GameState state = engine.state();
        state.piece(0).moveTo(26);
        activate(state);
        land(engine, 0);
        int id = state.activeQuestion().orElseThrow().id();
        int correct = 0;
        while (!questions.isCorrect(id, correct)) correct++;
        engine.submitQuestionAnswer(correct).orElseThrow();
        assertEquals(28, state.piece(0).step());
        assertFalse(state.snakeImmunityActive());
    }

    @Test
    void surpriseMovementAlsoRespectsImmunity() {
        Board board = ExtremeTestSupport.boardWithSurpriseAt(red(31), SNAKE);
        SurpriseSelector threeBack = new SurpriseSelector(new TestSupport.ScriptedRandom(56));
        GameEngine engine = ExtremeTestSupport.engine(board, 2,
                new Dice(new TestSupport.ScriptedRandom(1, 2)), threeBack);
        engine.state().piece(0).moveTo(30);
        activate(engine.state());
        land(engine, 0);
        assertEquals(28, engine.state().piece(0).step());
        assertEquals(1, engine.state().currentPlayerIndex());
    }

    @ParameterizedTest
    @EnumSource(PlayerColor.class)
    void protectsEveryColour(PlayerColor color) {
        Board board = ExtremeTestSupport.plainBoard(SNAKE);
        PlayerColor other = color == PlayerColor.RED ? PlayerColor.BLUE : PlayerColor.RED;
        GameEngine engine = new GameEngine(board, List.of("Omer", "Gal"), List.of(color, other),
                new Dice(new TestSupport.ScriptedRandom(1, 2)), new TestSupport.ManualClock(), new SurpriseSelector());
        Piece piece = engine.state().piece(0);
        piece.moveTo(ExtremeTestSupport.stepOn(board, color, ENTRY) - 1);
        activate(engine.state());
        land(engine, 0);
        assertEquals(ENTRY, engine.state().positionOf(piece));
    }

    @ParameterizedTest
    @EnumSource(value = Difficulty.class, names = "EXTREME", mode = EnumSource.Mode.EXCLUDE)
    void unavailableOnOriginalLevels(Difficulty difficulty) {
        GameState state = ExtremeTestSupport.engine(difficulty, 2).state();
        List<String> before = state.recentLog();
        assertFalse(CardTurnRules.activateSnakeImmunity(state));
        assertFalse(state.snakeImmunityActive());
        assertEquals(before, state.recentLog());
    }

    private static Position red(int step) {
        return new HardBoardLayout().routes().get(PlayerColor.RED).get(step);
    }

    private static GameEngine game(Integer... dice) {
        return ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(SNAKE), 2, dice);
    }

    private static void activate(GameState state) {
        assertTrue(CardTurnRules.activateSnakeImmunity(state));
        CardTurnRules.recordCardBought(state);
    }

    private static void land(GameEngine engine, int pieceId) {
        engine.rollDice();
        assertTrue(engine.movePiece(pieceId));
    }
}
