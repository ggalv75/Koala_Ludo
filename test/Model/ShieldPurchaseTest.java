package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Purchases through the real engine, complementing the movement cases in ShieldTest. */
class ShieldPurchaseTest {
    private static ExtremeCardShop.Offer offer(GameEngine engine) {
        return engine.cardShop().offers().stream()
                .filter(item -> item.card() == ExtremeCard.SHIELD).findFirst().orElseThrow();
    }

    private static ExtremeCardShop.PurchaseRequest request(GameEngine engine, String id) {
        var snapshot = engine.cardShop();
        return new ExtremeCardShop.PurchaseRequest(snapshot.turnId(), snapshot.playerIndex(),
                ExtremeCard.SHIELD, id);
    }

    private static boolean buy(GameEngine engine, int pieceId) {
        return engine.buyCard(request(engine, "piece:" + pieceId)).successful();
    }

    @Test
    void onlyOwnSharedTrackPiecesAreOfferedAndNumberedPerOwner() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2);
        GameState state = engine.state();
        assertFalse(offer(engine).available());
        state.setCurrentPlayerIndex(1);
        state.piece(0).moveTo(20);
        state.piece(4).moveTo(state.board().homePathStart());
        state.piece(5).moveTo(0);
        state.piece(6).moveTo(state.board().finishStep());
        assertEquals(List.of(new ExtremeCardShop.Target("piece:5", "כלי 2")), offer(engine).targets());
        for (String id : List.of("piece:0", "piece:4", "piece:6", "piece:7", "piece:-1",
                "piece:999999999999999", "piece:05", "player:1", "none")) {
            assertFalse(engine.buyCard(request(engine, id)).successful());
        }
        assertEquals(100, engine.cardShop().balance());
        assertEquals(CardWindow.BEFORE_FIRST_THROW, state.cardWindow());
        assertTrue(buy(engine, 5));
        assertTrue(state.isShielded(state.piece(5)));
        assertEquals(Set.of(ExtremeCard.SHIELD), engine.cardsOn(state.currentPlayer()));
        assertEquals(40, engine.cardShop().balance());
    }

    @Test
    void paymentAndNotificationHappenOnceAndOnlyForTheChosenPiece() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2);
        GameState state = engine.state();
        state.piece(0).moveTo(20);
        state.piece(1).moveTo(21);
        var order = request(engine, "piece:1");
        var balances = new java.util.ArrayList<Integer>();
        engine.addListener(new GameListener() {
            @Override public void onStateChanged(GameState current) {
                assertTrue(current.isShielded(current.piece(1)));
                balances.add(engine.cardShop().balance());
            }
        });
        assertTrue(engine.buyCard(order).successful());
        assertFalse(engine.buyCard(order).successful());
        assertFalse(buy(engine, 0));
        assertFalse(state.isShielded(state.piece(0)));
        assertEquals(CardWindow.CLOSED, state.cardWindow());
        assertEquals(List.of(40), balances);
        assertEquals(40, engine.cardShop().balance());
        assertFalse(ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2)
                .state().isShielded(state.piece(1)));
    }

    @Test
    void changedTargetOrTurnDoesNotConsumeMoneyOrQuota() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2);
        GameState state = engine.state();
        state.piece(0).moveTo(20);
        state.piece(1).moveTo(21);
        var stale = request(engine, "piece:0");
        state.piece(0).returnToCastle();
        assertFalse(engine.buyCard(stale).successful());
        state.piece(0).moveTo(20);
        TurnManager.passTurn(state);
        TurnManager.passTurn(state);
        assertFalse(engine.buyCard(stale).successful());
        assertEquals(100, engine.cardShop().balance());
        assertTrue(buy(engine, 0));
    }

    @ParameterizedTest
    @ValueSource(ints = {59, 60})
    void boundaryBalance(int coins) {
        GameState state = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2).state();
        state.piece(1).moveTo(21);
        ExtremeEconomy economy = new ExtremeEconomy(2);
        economy.applyPenalty(0, 100 - coins, "setup");
        ExtremeCardShop shop = new ExtremeCardShop(economy, null);
        ExtremeCardEffects.registerAll(shop);
        var order = new ExtremeCardShop.PurchaseRequest(shop.snapshot(state).turnId(), 0,
                ExtremeCard.SHIELD, "piece:1");
        assertEquals(coins == 60, shop.purchase(state, order).successful());
        assertEquals(coins == 60 ? 0 : 59, shop.balanceOf(0));
        assertEquals(coins == 60, state.isShielded(state.piece(1)));
        assertEquals(coins == 60, state.cardTurn().cardBought());
    }

    @Test
    void cannotBuyAfterRollOrBeforeBonusRoll() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 6, 2);
        GameState state = engine.state();
        state.piece(0).moveTo(20);
        engine.rollDice();
        assertEquals(CardWindow.CHOOSING_PIECE, state.cardWindow());
        assertFalse(buy(engine, 0));
        assertTrue(engine.movePiece(0));
        assertEquals(0, state.currentPlayerIndex());
        assertFalse(buy(engine, 0));
        assertEquals(100, engine.cardShop().balance());
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 3, 4})
    void followsMovingPieceThroughExtraThrowAndAllOpponents(int players) {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), players, 6, 2, 2, 2);
        GameState state = engine.state();
        state.piece(0).moveTo(20);
        assertTrue(buy(engine, 0));
        for (int i = 0; i < 2; i++) {
            engine.rollDice();
            assertTrue(engine.movePiece(0));
            assertTrue(state.isShielded(state.piece(0)));
        }
        assertEquals(28, state.piece(0).step());
        for (int i = 1; i < players; i++) {
            assertEquals(i, state.currentPlayerIndex());
            assertTrue(state.isShielded(state.piece(0)));
            TurnManager.passTurn(state);
        }
        assertEquals(0, state.currentPlayerIndex());
        assertFalse(state.isShielded(state.piece(0)));
        assertTrue(engine.cardsOn(state.currentPlayer()).isEmpty());
    }

    @Test
    void noLegalMoveDoesNotCaptureOrRewardAndSkippedTurnExpiresShield() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 3, 3, 2);
        GameState state = engine.state();
        Piece victim = state.piece(0);
        victim.moveTo(23);
        Piece rival = ExtremeTestSupport.put(engine, 1, 0, state.positionOf(victim));
        rival.moveTo(rival.step() - 3);
        assertTrue(buy(engine, victim.id()));
        TurnManager.loseNextTurn(state, state.currentPlayer());
        TurnManager.passTurn(state);
        engine.rollDice();
        assertEquals(2, state.currentPlayerIndex());
        assertEquals(100, engine.coinsOf(state.players().get(1)));
        assertEquals(23, victim.step());
        assertTrue(state.isShielded(victim));
        TurnManager.passTurn(state);
        assertEquals(1, state.currentPlayerIndex());
        assertFalse(state.isShielded(victim));
    }

    @Test
    void safeSquareStillAllowsSharingAndRealDoubleBlocksStillStopPassage() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2);
        GameState state = engine.state();
        Piece target = state.piece(0);
        target.moveTo(0);
        assertTrue(buy(engine, 0));
        Piece rival = ExtremeTestSupport.put(engine, 1, 0, state.positionOf(target));
        assertFalse(InteractionRules.shieldForbidsLanding(state, rival, rival.step()));
        assertTrue(InteractionRules.sharesProtectedSquareWithOpponent(state, rival));
        target.moveTo(23);
        int step = ExtremeTestSupport.stepOn(state.board(), rival.color(), state.positionOf(target));
        rival.moveTo(step - 2);
        assertTrue(MoveValidator.canLandOn(state, rival, step + 1));
        state.piece(1).moveTo(23);
        assertEquals(step - 1, MoveValidator.furthestReachable(state, rival, step + 1));
    }

    @Test
    void aShieldDoesNotProvideSnakeImmunity() {
        var route = new HardBoardLayout().routes().get(PlayerColor.RED);
        Board board = ExtremeTestSupport.plainBoard(new Jump(route.get(28), route.get(22), Jump.Kind.SNAKE, 6));
        GameEngine engine = ExtremeTestSupport.engine(board, 2, 1, 2);
        engine.state().piece(0).moveTo(27);
        assertTrue(buy(engine, 0));
        engine.rollDice();
        assertTrue(engine.movePiece(0));
        assertEquals(22, engine.state().piece(0).step());
        assertTrue(engine.state().isShielded(engine.state().piece(0)));
    }

    @ParameterizedTest
    @EnumSource(value = Difficulty.class, names = {"EASY", "MEDIUM", "HARD"})
    void originalLevelsIgnoreEvenAnInjectedShield(Difficulty difficulty) {
        GameEngine engine = ExtremeTestSupport.engine(difficulty, 2);
        GameState state = engine.state();
        Piece victim = state.piece(0);
        int step = 1;
        while (state.board().cellAt(victim.color(), step).type() != CellType.REGULAR) step++;
        victim.moveTo(step);
        assertFalse(offer(engine).available());
        assertFalse(buy(engine, 0));
        assertFalse(CardTurnRules.activateShield(state, 0));
        state.cardTurn().addShield(0);
        assertFalse(state.isShielded(victim));
        assertTrue(engine.cardsOn(state.currentPlayer()).isEmpty());
        Piece rival = ExtremeTestSupport.put(engine, 1, 0, state.positionOf(victim));
        assertFalse(InteractionRules.shieldForbidsLanding(state, rival, rival.step()));
        assertEquals(victim, InteractionRules.capturableOpponent(state, rival).orElseThrow());
    }

    @Test
    void sixWithOnlyForbiddenLandingsKeepsTheExtraRoll() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 6, 2, 1, 2);
        GameState state = engine.state();
        state.piece(0).moveTo(28);
        assertTrue(buy(engine, 0));
        Piece rival = ExtremeTestSupport.put(engine, 1, 0, state.positionOf(state.piece(0)));
        assertTrue(rival.step() >= 6, "Six steps back must still be on the track");
        rival.moveTo(rival.step() - 6);
        for (int id = 5; id < 8; id++) state.piece(id).moveTo(state.board().finishStep());
        TurnManager.passTurn(state);
        engine.rollDice();
        assertEquals(GameState.Phase.WAITING_FOR_ROLL, state.phase());
        assertEquals(1, state.currentPlayerIndex());
        assertTrue(state.isShielded(state.piece(0)));
        engine.rollDice();
        assertTrue(engine.movePiece(rival.id()));
        assertFalse(state.isShielded(state.piece(0)));
    }

    @Test
    void aPartialMoveMayNotStopOnTheShieldJustBeforeADoubleBlock() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2);
        GameState state = engine.state();
        state.piece(0).moveTo(20);
        var red = state.board().route(PlayerColor.RED);
        Piece shield = ExtremeTestSupport.put(engine, 1, 0, red.get(22));
        ExtremeTestSupport.put(engine, 1, 1, red.get(23));
        ExtremeTestSupport.put(engine, 1, 2, red.get(23));
        assertEquals(22, MoveValidator.legalMoves(state, new DiceRoll(4)).get(0).toStep());
        state.cardTurn().addShield(shield.id());
        assertTrue(MoveValidator.legalMoves(state, new DiceRoll(4)).isEmpty());
    }

    @Test
    void eachOwnersShieldExpiresSeparatelyAndGameOverHidesAllShields() {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 3);
        GameState state = engine.state();
        for (int owner = 0; owner < 3; owner++) {
            int id = 4 * owner;
            state.piece(id).moveTo(20);
            assertTrue(buy(engine, id));
            TurnManager.passTurn(state);
        }
        assertFalse(state.isShielded(state.piece(0)));
        assertTrue(state.isShielded(state.piece(4)));
        assertTrue(state.isShielded(state.piece(8)));
        state.setPhase(GameState.Phase.GAME_OVER);
        for (Player player : state.players()) assertFalse(engine.cardsOn(player).contains(ExtremeCard.SHIELD));
        assertFalse(buy(engine, 0));
    }

    @Test
    void shieldDoesNotCancelQuestionsOrADiceLock() throws java.io.IOException {
        GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 2, 2);
        GameState state = engine.state();
        state.piece(0).moveTo(20);
        var questions = QuestionRepository.fromResources();
        Position destination = state.board().route(PlayerColor.RED).get(22);
        engine.configureQuestions(new QuestionService(questions), square -> destination.equals(square)
                ? java.util.Optional.of(QuestionLevel.EASY) : java.util.Optional.empty());
        state.cardTurn().addWaitingLock(0);
        CardTurnRules.startNewTurn(state);
        assertTrue(buy(engine, 0));
        engine.rollDice();
        assertFalse(state.latestRoll().hasMultiplier());
        assertTrue(engine.movePiece(0));
        assertEquals(GameState.Phase.WAITING_FOR_QUESTION_ANSWER, state.phase());
        ExtremeTestSupport.answer(engine, questions, true);
        assertEquals(23, state.piece(0).step());
        assertTrue(state.isShielded(state.piece(0)));
    }
}
