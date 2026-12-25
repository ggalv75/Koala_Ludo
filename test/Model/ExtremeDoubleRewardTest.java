package Model;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ExtremeDoubleRewardTest {

    private ExtremeEconomy economy;
    private ExtremeDoubleReward card;

    @BeforeEach
    void setUp() {
        economy = new ExtremeEconomy(2);
        card = new ExtremeDoubleReward(economy);
    }

    @Test
    void availabilityCheckDoesNotChargeOrActivate() {
        assertTrue(card.canPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW));
        assertEquals(100, economy.balanceOf(0));
        assertFalse(card.isActive(0, "turn-1-purchase"));
    }

    @Test
    void purchaseChargesFifteenCoinsAndActivatesOnlyTheBuyer() {
        assertTrue(card.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW));
        assertEquals(85, economy.balanceOf(0));
        assertEquals(100, economy.balanceOf(1));
        assertTrue(card.isActive(0, "turn-1-purchase"));
        assertFalse(card.isActive(1, "turn-1-purchase"));
    }

    @Test
    void purchaseOutsideFirstThrowWindowIsRejected() {
        assertFalse(card.tryPurchase(0, "turn-1-purchase", CardWindow.CHOOSING_PIECE));
        assertFalse(card.tryPurchase(0, "turn-1-purchase", CardWindow.CLOSED));
        assertEquals(100, economy.balanceOf(0));
        assertFalse(card.isActive(0, "turn-1-purchase"));
    }

    @Test
    void insufficientBalanceLeavesEffectAndBalanceUnchanged() {
        economy.applyPenalty(0, 86, "setup:1");
        assertFalse(card.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW));
        assertEquals(14, economy.balanceOf(0));
        assertFalse(card.isActive(0, "turn-1-purchase"));
    }

    @Test
    void exactPriceAllowsPurchaseAndLeavesZero() {
        economy.applyPenalty(0, 85, "setup:1");
        assertTrue(card.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW));
        assertEquals(0, economy.balanceOf(0));
        assertTrue(card.isActive(0, "turn-1-purchase"));
    }

    @Test
    void doubleClickCannotPurchaseTwice() {
        assertTrue(card.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW));
        assertFalse(card.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW));
        assertFalse(card.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW));
        assertEquals(85, economy.balanceOf(0));
    }

    @Test
    void firstCorrectAnswerDoublesEachDifficulty() {
        for (QuestionLevel level : QuestionLevel.values()) {
            ExtremeEconomy gameEconomy = new ExtremeEconomy(2);
            ExtremeDoubleReward gameCard = new ExtremeDoubleReward(gameEconomy);
            assertTrue(gameCard.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW));

            int expected = switch (level) {
                case EASY -> 40;
                case MEDIUM -> 70;
                case HARD -> 100;
            };
            ExtremeDoubleReward.AnswerOutcome result =
                    gameCard.resolveAnswer(0, "turn-1-purchase", level, true, "q1");
            assertTrue(result.accepted());
            assertTrue(result.doubleRewardUsed());
            assertEquals(expected, result.coinsAwarded());
            assertEquals(85 + expected, gameEconomy.balanceOf(0));
            assertFalse(gameCard.isActive(0, "turn-1-purchase"));
        }
    }

    @Test
    void secondCorrectAnswerInSameTurnReceivesRegularReward() {
        card.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW);
        card.resolveAnswer(0, "turn-1-purchase", QuestionLevel.HARD, true, "q1");
        ExtremeDoubleReward.AnswerOutcome second =
                card.resolveAnswer(0, "turn-1-purchase", QuestionLevel.MEDIUM, true, "q2");
        assertTrue(second.accepted());
        assertFalse(second.doubleRewardUsed());
        assertEquals(35, second.coinsAwarded());
        assertEquals(220, economy.balanceOf(0));
    }

    @Test
    void incorrectFirstAnswerConsumesEffectWithoutRefundOrReward() {
        card.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW);
        ExtremeDoubleReward.AnswerOutcome wrong =
                card.resolveAnswer(0, "turn-1-purchase", QuestionLevel.HARD, false, "q1");
        assertTrue(wrong.accepted());
        assertTrue(wrong.doubleRewardUsed());
        assertEquals(0, wrong.coinsAwarded());
        assertEquals(85, economy.balanceOf(0));
        assertFalse(card.isActive(0, "turn-1-purchase"));
        assertEquals(50, card.resolveAnswer(0, "turn-1-purchase", QuestionLevel.HARD, true, "q2").coinsAwarded());
        assertEquals(135, economy.balanceOf(0));
    }

    @Test
    void duplicateAnswerDoesNotPayAgain() {
        card.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW);
        card.resolveAnswer(0, "turn-1-purchase", QuestionLevel.HARD, true, "q1");
        ExtremeDoubleReward.AnswerOutcome duplicate =
                card.resolveAnswer(0, "turn-1-purchase", QuestionLevel.HARD, true, "q1");
        assertFalse(duplicate.accepted());
        assertEquals(0, duplicate.coinsAwarded());
        assertEquals(185, economy.balanceOf(0));
    }

    @Test
    void duplicateWrongAnswerCannotBecomeAReward() {
        card.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW);
        card.resolveAnswer(0, "turn-1-purchase", QuestionLevel.EASY, false, "q1");
        assertFalse(card.resolveAnswer(0, "turn-1-purchase", QuestionLevel.EASY, true, "q1").accepted());
        assertEquals(85, economy.balanceOf(0));
    }

    @Test
    void captureAndFinishRewardsDoNotConsumeOrDoubleQuestionEffect() {
        card.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW);
        ExtremeRewardRules rewards = new ExtremeRewardRules(economy);
        rewards.rewardCapture(0, "move-1");
        rewards.rewardFinish(0, "piece-0-finish");
        assertTrue(card.isActive(0, "turn-1-purchase"));
        assertEquals(165, economy.balanceOf(0));
        assertEquals(40, card.resolveAnswer(0, "turn-1-purchase", QuestionLevel.EASY, true, "q1").coinsAwarded());
        assertEquals(205, economy.balanceOf(0));
    }

    @Test
    void additionalRollKeepsEffectDuringSameFullTurn() {
        card.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW);
        // The engine keeps the same turn ID while granting additional rolls.
        assertTrue(card.isActive(0, "turn-1-purchase"));
        assertEquals(70, card.resolveAnswer(0, "turn-1-purchase", QuestionLevel.MEDIUM, true, "q1").coinsAwarded());
        assertFalse(card.isActive(0, "turn-1-purchase"));
    }

    @Test
    void unusedEffectExpiresWithoutRefundAtEndOfTurn() {
        card.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW);
        card.endTurn("turn-1-purchase");
        assertFalse(card.isActive(0, "turn-1-purchase"));
        assertEquals(85, economy.balanceOf(0));
        assertFalse(card.resolveAnswer(0, "turn-1-purchase", QuestionLevel.HARD, true, "q1").accepted());
        assertEquals(50, card.resolveAnswer(0, "turn-2-purchase", QuestionLevel.HARD, true, "q2").coinsAwarded());
        assertEquals(135, economy.balanceOf(0));
    }

    @Test
    void anotherPlayerQuestionDoesNotConsumeTheOwnersEffect() {
        card.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW);
        ExtremeDoubleReward.AnswerOutcome other =
                card.resolveAnswer(1, "turn-1-purchase", QuestionLevel.EASY, true, "q1");
        assertTrue(other.accepted());
        assertFalse(other.doubleRewardUsed());
        assertEquals(20, other.coinsAwarded());
        assertTrue(card.isActive(0, "turn-1-purchase"));
    }

    @Test
    void consumedCardCannotBeRepurchasedInSameTurn() {
        card.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW);
        card.resolveAnswer(0, "turn-1-purchase", QuestionLevel.EASY, false, "q1");
        assertFalse(card.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW));
        assertEquals(85, economy.balanceOf(0));
        card.endTurn("turn-1-purchase");
        assertTrue(card.tryPurchase(0, "turn-2-purchase", CardWindow.BEFORE_FIRST_THROW));
        assertEquals(70, economy.balanceOf(0));
    }

    @Test
    void authoritativePurchaseIdIsUsedWithoutAPrefixAndClosedTurnCannotBeReused() {
        EventIds ids = new EventIds();
        assertTrue(card.tryPurchase(0, ids.purchase(), CardWindow.BEFORE_FIRST_THROW));
        assertFalse(economy.tryPurchase(0, ExtremeCard.DOUBLE_REWARD, ids.purchase()));
        card.endTurn(ids.purchase());
        assertFalse(card.tryPurchase(1, ids.purchase(), CardWindow.BEFORE_FIRST_THROW));
        assertEquals(100, economy.balanceOf(1));
    }

    @Test
    void newGameDoesNotInheritCardEffectsOrPurchaseHistory() {
        card.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW);
        ExtremeEconomy newEconomy = new ExtremeEconomy(2);
        ExtremeDoubleReward newCard = new ExtremeDoubleReward(newEconomy);
        assertFalse(newCard.isActive(0, "turn-1-purchase"));
        assertEquals(100, newEconomy.balanceOf(0));
        assertTrue(newCard.tryPurchase(0, "turn-1-purchase", CardWindow.BEFORE_FIRST_THROW));
    }
}
