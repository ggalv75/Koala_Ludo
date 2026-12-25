package Model;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ExtremeRewardRulesTest {

    private ExtremeEconomy economy;
    private ExtremeRewardRules rules;

    @BeforeEach
    void setUp() {
        economy = new ExtremeEconomy(4);
        rules = new ExtremeRewardRules(economy);
    }

    @Test
    void correctQuestionRewardsMatchSpecification() {
        assertEquals(20, ExtremeRewardRules.questionReward(QuestionLevel.EASY, false));
        assertEquals(35, ExtremeRewardRules.questionReward(QuestionLevel.MEDIUM, false));
        assertEquals(50, ExtremeRewardRules.questionReward(QuestionLevel.HARD, false));
    }

    @Test
    void doubleRewardReplacesRegularReward() {
        assertEquals(40, ExtremeRewardRules.questionReward(QuestionLevel.EASY, true));
        assertEquals(70, ExtremeRewardRules.questionReward(QuestionLevel.MEDIUM, true));
        assertEquals(100, ExtremeRewardRules.questionReward(QuestionLevel.HARD, true));
    }

    @Test
    void correctAnswersCreditTheCorrectPlayer() {
        assertTrue(rules.rewardQuestion(0, QuestionLevel.EASY, true, false, "q1"));
        assertTrue(rules.rewardQuestion(1, QuestionLevel.MEDIUM, true, false, "q2"));
        assertTrue(rules.rewardQuestion(2, QuestionLevel.HARD, true, false, "q3"));
        assertEquals(120, economy.balanceOf(0));
        assertEquals(135, economy.balanceOf(1));
        assertEquals(150, economy.balanceOf(2));
        assertEquals(100, economy.balanceOf(3));
    }

    @Test
    void incorrectAnswerDoesNotGrantCoinsEvenWithDoubleReward() {
        assertFalse(rules.rewardQuestion(0, QuestionLevel.HARD, false, true, "q1"));
        assertEquals(100, economy.balanceOf(0));
    }

    @Test
    void repeatedQuestionEventDoesNotGrantDoublePayment() {
        assertTrue(rules.rewardQuestion(0, QuestionLevel.MEDIUM, true, false, "q1"));
        assertFalse(rules.rewardQuestion(0, QuestionLevel.MEDIUM, true, true, "q1"));
        assertEquals(135, economy.balanceOf(0));
    }

    @Test
    void purchasedDoubleRewardAndCorrectHardAnswerLeaveOneHundredEightyFiveCoins() {
        assertTrue(economy.tryPurchase(0, ExtremeCard.DOUBLE_REWARD, "purchase:1"));
        assertTrue(rules.rewardQuestion(0, QuestionLevel.HARD, true, true, "q1"));
        assertEquals(185, economy.balanceOf(0));
    }

    @Test
    void twoCapturesWithinSameMoveGrantOnlyOneReward() {
        assertTrue(rules.rewardCapture(0, "move-1"));
        assertFalse(rules.rewardCapture(0, "move-1"));
        assertEquals(130, economy.balanceOf(0));
    }

    @Test
    void extraRollWithNewMoveGrantsASeparateCaptureReward() {
        assertTrue(economy.tryPurchase(0, ExtremeCard.EXACT_MOVE, "purchase:1"));
        assertTrue(rules.rewardCapture(0, "move-1"));
        assertFalse(rules.rewardCapture(0, "move-1"));
        assertEquals(85, economy.balanceOf(0));
        assertTrue(rules.rewardCapture(0, "move-2"));
        assertEquals(115, economy.balanceOf(0));
    }

    @Test
    void eachFinishedPieceGrantsRewardOnlyOnce() {
        assertTrue(rules.rewardFinish(0, "piece-0-finish"));
        assertFalse(rules.rewardFinish(0, "piece-0-finish"));
        assertTrue(rules.rewardFinish(0, "piece-1-finish"));
        assertEquals(200, economy.balanceOf(0));
    }

    @Test
    void surpriseRewardsAreThirtyOrFiftyCoins() {
        assertTrue(rules.applySurpriseCoins(0, 30, "landing-1"));
        assertTrue(rules.applySurpriseCoins(0, 50, "landing-2"));
        assertEquals(180, economy.balanceOf(0));
    }

    @Test
    void duplicateSurpriseLandingDoesNotChargeOrCreditAgain() {
        assertTrue(rules.applySurpriseCoins(0, -30, "landing-1"));
        assertFalse(rules.applySurpriseCoins(0, -30, "landing-1"));
        assertFalse(rules.applySurpriseCoins(0, 50, "landing-1"));
        assertEquals(70, economy.balanceOf(0));
    }

    @Test
    void surprisePenaltyCannotCreateNegativeBalance() {
        economy.applyPenalty(0, 88, "setup:1");
        assertTrue(rules.applySurpriseCoins(0, -30, "landing-1"));
        assertEquals(0, economy.balanceOf(0));
    }

    @Test
    void engineEventIdsAreDifferentAcrossTypesAndPassedThroughUnchanged() {
        EventIds ids = new EventIds();
        ids.startMove();
        ids.startLanding();
        assertTrue(rules.rewardCapture(0, ids.capture(0)));
        assertTrue(rules.rewardQuestion(0, QuestionLevel.HARD, true, false, ids.answer()));
        assertTrue(rules.rewardFinish(0, ids.finish(1)));
        assertTrue(rules.applySurpriseCoins(0, 30, ids.surprise()));
        assertEquals(260, economy.balanceOf(0));
        assertFalse(economy.credit(0, 30, ids.capture(0)));
        assertFalse(economy.credit(0, 50, ids.answer()));
        assertFalse(economy.credit(0, 50, ids.finish(1)));
        assertFalse(economy.credit(0, 30, ids.surprise()));
    }

    @Test
    void invalidRewardEventsLeaveBalanceUnchanged() {
        assertThrows(IllegalArgumentException.class, () -> rules.rewardCapture(0, ""));
        assertThrows(IllegalArgumentException.class, () -> rules.rewardFinish(0, ""));
        assertThrows(IllegalArgumentException.class, () -> rules.applySurpriseCoins(0, 100, "landing-1"));
        assertThrows(NullPointerException.class, () -> rules.rewardQuestion(0, null, true, false, "q1"));
        assertEquals(100, economy.balanceOf(0));
    }
}
