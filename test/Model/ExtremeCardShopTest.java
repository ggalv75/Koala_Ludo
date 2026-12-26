package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ExtremeCardShopTest {

    private GameState state;
    private ExtremeEconomy economy;
    private ExtremeCardShop shop;

    @BeforeEach
    void setUp() {
        state = model(Difficulty.EXTREME);
        economy = new ExtremeEconomy(2);
        shop = new ExtremeCardShop(economy, ExtremeBaseExit::commitWithoutLanding);
    }

    private GameState model(Difficulty difficulty) {
        return new GameState(BoardFactory.create(difficulty, new Random(21)),
                List.of(new Player(0, "Diana", PlayerColor.RED),
                        new Player(1, "Omer", PlayerColor.BLUE)));
    }

    private ExtremeCardShop.Offer offer(ExtremeCard card) {
        return shop.snapshot(state).offers().stream()
                .filter(item -> item.card() == card).findFirst().orElseThrow();
    }

    private ExtremeCardShop.PurchaseResult buy(ExtremeCard card, String target) {
        return shop.purchase(state,
                new ExtremeCardShop.PurchaseRequest(state.eventIds().purchase(), state.currentPlayerIndex(), card, target));
    }

    @Test
    void snapshotContainsEveryCardAndReflectsActualBalance() {
        assertEquals(8, shop.snapshot(state).offers().size());
        assertEquals(100, shop.snapshot(state).balance());
        assertTrue(offer(ExtremeCard.BASE_EXIT).available());
        assertTrue(offer(ExtremeCard.DOUBLE_REWARD).available());
        assertFalse(offer(ExtremeCard.EXACT_MOVE).available());
        assertFalse(offer(ExtremeCard.SHIELD).available());
    }

    @Test
    void legacyLevelsHaveNoAvailableCards() {
        for (Difficulty level : List.of(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD)) {
            GameState legacy = model(level);
            assertTrue(shop.snapshot(legacy).offers().stream().noneMatch(ExtremeCardShop.Offer::available));
            assertFalse(shop.purchase(legacy,
                    new ExtremeCardShop.PurchaseRequest(legacy.eventIds().purchase(), 0, ExtremeCard.DOUBLE_REWARD, "none"))
                    .successful());
        }
        assertEquals(100, economy.balanceOf(0));
    }

    @Test
    void baseExitChargesOnlyOnApprovedReleaseAndKeepsTheFullTurn() {
        assertTrue(buy(ExtremeCard.BASE_EXIT, "piece:0").successful());
        assertEquals(0, economy.balanceOf(0));
        assertEquals(0, state.piece(0).step());
        assertEquals(0, state.currentPlayerIndex());
        assertEquals(GameState.Phase.WAITING_FOR_ROLL, state.phase());
        assertTrue(state.cardTurn().cardBought());
        assertFalse(buy(ExtremeCard.BASE_EXIT, "piece:1").successful());
        assertTrue(state.piece(1).isInCastle());
    }

    @Test
    void engineRejectionOfBaseExitDoesNotChargeOrConsumeQuota() {
        shop = new ExtremeCardShop(economy, (s, move) -> false);
        assertFalse(buy(ExtremeCard.BASE_EXIT, "piece:0").successful());
        assertEquals(100, economy.balanceOf(0));
        assertTrue(state.piece(0).isInCastle());
        assertFalse(state.cardTurn().cardBought());
    }

    @Test
    void unconnectedBaseExitIsUnavailable() {
        shop = new ExtremeCardShop(economy, null);
        assertFalse(offer(ExtremeCard.BASE_EXIT).available());
        assertFalse(buy(ExtremeCard.BASE_EXIT, "piece:0").successful());
        assertEquals(100, economy.balanceOf(0));
    }

    @Test
    void invalidTargetDoesNotConsumePurchase() {
        assertFalse(buy(ExtremeCard.BASE_EXIT, "piece:4").successful());
        assertFalse(state.cardTurn().cardBought());
        assertEquals(100, economy.balanceOf(0));
    }

    @Test
    void purchasingDoubleRewardChargesExactlyOnce() {
        assertTrue(buy(ExtremeCard.DOUBLE_REWARD, "none").successful());
        assertEquals(85, economy.balanceOf(0));
        assertTrue(shop.doubleRewardActive(state, 0));
        assertTrue(state.cardTurn().cardBought());
        assertEquals(100, shop.resolveAnswer(state, 0, QuestionLevel.HARD, true).coinsAwarded());
        assertEquals(185, economy.balanceOf(0));
        assertFalse(shop.doubleRewardActive(state, 0));
    }

    @Test
    void rerollUsesGalCardTurnRules() {
        assertTrue(buy(ExtremeCard.CONDITIONAL_REROLL, "none").successful());
        assertTrue(state.cardTurn().rerollArmed());
        assertEquals(70, economy.balanceOf(0));
    }

    @Test
    void diceLockTargetsOnlyAnActiveRival() {
        assertEquals(List.of(new ExtremeCardShop.Target("player:1", "Omer")),
                offer(ExtremeCard.DICE_LOCK).targets());
        assertFalse(buy(ExtremeCard.DICE_LOCK, "player:0").successful());
        assertTrue(buy(ExtremeCard.DICE_LOCK, "player:1").successful());
        assertTrue(state.cardTurn().lockWaitsFor(1));
        assertEquals(50, economy.balanceOf(0));
    }

    @Test
    void repeatClickAndDifferentCardInSameTurnAreRejected() {
        assertTrue(buy(ExtremeCard.CONDITIONAL_REROLL, "none").successful());
        assertFalse(buy(ExtremeCard.CONDITIONAL_REROLL, "none").successful());
        assertFalse(buy(ExtremeCard.DOUBLE_REWARD, "none").successful());
        assertEquals(70, economy.balanceOf(0));
    }

    @Test
    void insufficientBalanceRejectsWithoutEffectOrQuota() {
        economy.applyPenalty(0, 1, "setup:1");
        assertFalse(offer(ExtremeCard.BASE_EXIT).available());
        assertFalse(buy(ExtremeCard.BASE_EXIT, "piece:0").successful());
        assertEquals(99, economy.balanceOf(0));
        assertTrue(state.piece(0).isInCastle());
        assertFalse(state.cardTurn().cardBought());
    }

    @Test
    void staleTurnOrPlayerSelectionIsRejected() {
        assertFalse(shop.purchase(state,
                new ExtremeCardShop.PurchaseRequest("old-turn", 0, ExtremeCard.DOUBLE_REWARD, "none")).successful());
        assertFalse(shop.purchase(state,
                new ExtremeCardShop.PurchaseRequest(state.eventIds().purchase(), 1, ExtremeCard.DOUBLE_REWARD, "none")).successful());
        assertEquals(100, economy.balanceOf(0));
    }

    @Test
    void unconnectedCardsCannotBeCharged() {
        assertFalse(buy(ExtremeCard.SHIELD, "piece:0").successful());
        assertFalse(buy(ExtremeCard.MANDATORY_QUESTION, "player:1").successful());
        assertFalse(buy(ExtremeCard.SNAKE_IMMUNITY, "none").successful());
        assertEquals(100, economy.balanceOf(0));
    }

    @Test
    void exactMoveIsOnlyAvailableWhileChoosingPieceAndUsesRegisteredEffect() {
        AtomicInteger activations = new AtomicInteger();
        shop.registerEffect(ExtremeCard.EXACT_MOVE, new ExtremeCardShop.CardEffect() {
            public List<ExtremeCardShop.Target> targets(GameState s) {
                return List.of(new ExtremeCardShop.Target("piece:0:+2", "כלי 1, תוספת 2"));
            }
            public boolean activate(GameState s, ExtremeCardShop.Target target) {
                activations.incrementAndGet();
                return true;
            }
        });
        assertFalse(offer(ExtremeCard.EXACT_MOVE).available());
        state.setPhase(GameState.Phase.WAITING_FOR_MOVE);
        assertTrue(offer(ExtremeCard.EXACT_MOVE).available());
        assertFalse(offer(ExtremeCard.BASE_EXIT).available());
        assertTrue(buy(ExtremeCard.EXACT_MOVE, "piece:0:+2").successful());
        assertEquals(1, activations.get());
        assertEquals(55, economy.balanceOf(0));
    }

    @Test
    void rejectingRegisteredEffectDoesNotChargeOrConsumeQuota() {
        shop.registerEffect(ExtremeCard.SNAKE_IMMUNITY, new ExtremeCardShop.CardEffect() {
            public List<ExtremeCardShop.Target> targets(GameState s) { return List.of(ExtremeCardShop.NO_TARGET); }
            public boolean activate(GameState s, ExtremeCardShop.Target target) { return false; }
        });
        assertFalse(buy(ExtremeCard.SNAKE_IMMUNITY, "none").successful());
        assertEquals(100, economy.balanceOf(0));
        assertFalse(state.cardTurn().cardBought());
    }

    @Test
    void nextTurnAllowsASeparatePurchaseAndExpiresDoubleReward() {
        assertTrue(buy(ExtremeCard.DOUBLE_REWARD, "none").successful());
        shop.endTurn(state);
        state.setCurrentPlayerIndex(1);
        CardTurnRules.startNewTurn(state);
        state.eventIds().startTurn();
        assertFalse(shop.doubleRewardActive(state, 0));
        assertTrue(shop.purchase(state,
                new ExtremeCardShop.PurchaseRequest(state.eventIds().purchase(), 1, ExtremeCard.CONDITIONAL_REROLL, "none")).successful());
        assertEquals(85, economy.balanceOf(0));
        assertEquals(70, economy.balanceOf(1));
    }

    @Test
    void oldPurchaseRequestCannotBeResubmittedAndNewTurnUsesNewEventId() {
        String oldId = state.eventIds().purchase();
        assertTrue(buy(ExtremeCard.DOUBLE_REWARD, "none").successful());
        assertFalse(economy.tryPurchase(0, ExtremeCard.DOUBLE_REWARD, oldId));
        shop.endTurn(state);
        CardTurnRules.startNewTurn(state);
        state.eventIds().startTurn();
        assertFalse(shop.purchase(state,
                new ExtremeCardShop.PurchaseRequest(oldId, 0, ExtremeCard.CONDITIONAL_REROLL, "none")).successful());
        assertTrue(buy(ExtremeCard.CONDITIONAL_REROLL, "none").successful());
        assertEquals(55, economy.balanceOf(0));
    }

    @Test
    void capturedEventsUseAuthoritativeMoveIdForEachPlayer() {
        state.eventIds().startMove();
        assertTrue(shop.rewardCapture(state, 0));
        assertFalse(shop.rewardCapture(state, 0));
        assertTrue(shop.rewardCapture(state, 1));
        assertFalse(economy.credit(0, 30, state.eventIds().capture(0)));
        state.eventIds().startMove();
        assertTrue(shop.rewardCapture(state, 0));
        assertEquals(160, economy.balanceOf(0));
        assertEquals(130, economy.balanceOf(1));
    }

    @Test
    void finishedPieceRewardUsesActualPieceIdAndRequiresFinish() {
        assertFalse(shop.rewardFinish(state, 0));
        state.piece(0).moveTo(state.board().finishStep());
        assertTrue(shop.rewardFinish(state, 0));
        assertFalse(shop.rewardFinish(state, 0));
        assertFalse(economy.credit(0, 50, state.eventIds().finish(0)));
        assertEquals(150, economy.balanceOf(0));
    }

    @Test
    void answerAndSurpriseUseDistinctAuthoritativeLandingIds() {
        state.eventIds().startLanding();
        assertEquals(50, shop.resolveAnswer(state, 0, QuestionLevel.HARD, true).coinsAwarded());
        assertFalse(economy.credit(0, 50, state.eventIds().answer()));
        assertTrue(shop.applySurpriseCoins(state, 0, -30));
        assertFalse(economy.applyPenalty(0, 30, state.eventIds().surprise()));
        assertEquals(120, economy.balanceOf(0));
    }

    @Test
    void changingEngineTurnAutomaticallyExpiresEffectWithoutAnExtraHook() {
        assertTrue(buy(ExtremeCard.DOUBLE_REWARD, "none").successful());
        assertTrue(shop.doubleRewardActive(state, 0));
        state.setCurrentPlayerIndex(1);
        CardTurnRules.startNewTurn(state);
        state.eventIds().startTurn();
        assertFalse(shop.doubleRewardActive(state, 0));
        assertTrue(buy(ExtremeCard.DOUBLE_REWARD, "none").successful());
        assertEquals(85, economy.balanceOf(0));
        assertEquals(85, economy.balanceOf(1));
    }
}
