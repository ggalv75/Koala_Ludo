package Model;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ExtremeEconomyTest {

    @Test
    void priceListMatchesExtremeSpecification() {
        assertEquals(8, ExtremeCard.values().length);
        assertEquals(45, ExtremeCard.EXACT_MOVE.price());
        assertEquals(60, ExtremeCard.SHIELD.price());
        assertEquals(50, ExtremeCard.DICE_LOCK.price());
        assertEquals(15, ExtremeCard.DOUBLE_REWARD.price());
        assertEquals(40, ExtremeCard.MANDATORY_QUESTION.price());
        assertEquals(100, ExtremeCard.BASE_EXIT.price());
        assertEquals(30, ExtremeCard.CONDITIONAL_REROLL.price());
        assertEquals(20, ExtremeCard.SNAKE_IMMUNITY.price());
    }

    @Test
    void everyPlayerStartsWithOneHundredCoins() {
        for (int playerCount = 2; playerCount <= 4; playerCount++) {
            ExtremeEconomy economy = new ExtremeEconomy(playerCount);
            for (int index = 0; index < playerCount; index++) {
                assertEquals(100, economy.balanceOf(index));
            }
        }
    }

    @Test
    void rejectsInvalidPlayerCounts() {
        assertThrows(IllegalArgumentException.class, () -> new ExtremeEconomy(1));
        assertThrows(IllegalArgumentException.class, () -> new ExtremeEconomy(5));
    }

    @Test
    void purchaseDeductsOnlyTheBuyersBalance() {
        ExtremeEconomy economy = new ExtremeEconomy(4);
        assertTrue(economy.canAfford(1, ExtremeCard.EXACT_MOVE));
        assertTrue(economy.tryPurchase(1, ExtremeCard.EXACT_MOVE, "purchase-1"));
        assertEquals(55, economy.balanceOf(1));
        assertEquals(100, economy.balanceOf(0));
        assertEquals(100, economy.balanceOf(2));
        assertEquals(100, economy.balanceOf(3));
    }

    @Test
    void balanceOfFortyFourRejectsFortyFiveCoinPurchase() {
        ExtremeEconomy economy = new ExtremeEconomy(2);
        economy.applyPenalty(0, 56, "penalty-1");
        assertFalse(economy.canAfford(0, ExtremeCard.EXACT_MOVE));
        assertFalse(economy.tryPurchase(0, ExtremeCard.EXACT_MOVE, "purchase-1"));
        assertEquals(44, economy.balanceOf(0));
    }

    @Test
    void exactBalanceAllowsPurchaseAndLeavesZero() {
        ExtremeEconomy economy = new ExtremeEconomy(2);
        economy.applyPenalty(0, 55, "penalty-1");
        assertTrue(economy.tryPurchase(0, ExtremeCard.EXACT_MOVE, "purchase-1"));
        assertEquals(0, economy.balanceOf(0));
        assertFalse(economy.tryPurchase(0, ExtremeCard.DOUBLE_REWARD, "purchase-2"));
    }

    @Test
    void duplicatePurchaseDoesNotChargeTwice() {
        ExtremeEconomy economy = new ExtremeEconomy(2);
        assertTrue(economy.tryPurchase(0, ExtremeCard.EXACT_MOVE, "purchase-1"));
        assertFalse(economy.canPurchase(0, ExtremeCard.EXACT_MOVE, "purchase-1"));
        assertFalse(economy.tryPurchase(0, ExtremeCard.EXACT_MOVE, "purchase-1"));
        assertEquals(55, economy.balanceOf(0));
    }

    @Test
    void checkingPurchaseAvailabilityDoesNotCharge() {
        ExtremeEconomy economy = new ExtremeEconomy(2);
        assertTrue(economy.canPurchase(0, ExtremeCard.SHIELD, "purchase-1"));
        assertTrue(economy.canPurchase(0, ExtremeCard.SHIELD, "purchase-1"));
        assertEquals(100, economy.balanceOf(0));
    }

    @Test
    void rewardIsCreditedOnce() {
        ExtremeEconomy economy = new ExtremeEconomy(2);
        assertTrue(economy.credit(0, 30, "reward-1"));
        assertFalse(economy.credit(0, 30, "reward-1"));
        assertEquals(130, economy.balanceOf(0));
    }

    @Test
    void penaltyStopsAtZeroAndCannotBeRepeated() {
        ExtremeEconomy economy = new ExtremeEconomy(2);
        economy.applyPenalty(0, 88, "penalty-1");
        assertEquals(12, economy.balanceOf(0));
        assertTrue(economy.applyPenalty(0, 30, "penalty-2"));
        assertEquals(0, economy.balanceOf(0));
        economy.credit(0, 20, "reward-1");
        assertFalse(economy.applyPenalty(0, 30, "penalty-2"));
        assertEquals(20, economy.balanceOf(0));
    }

    @Test
    void monetaryEventIdCannotBeAppliedThroughAnotherOperation() {
        ExtremeEconomy economy = new ExtremeEconomy(2);
        assertTrue(economy.credit(0, 20, "event-1"));
        assertFalse(economy.applyPenalty(0, 30, "event-1"));
        assertFalse(economy.tryPurchase(0, ExtremeCard.SHIELD, "event-1"));
        assertEquals(120, economy.balanceOf(0));
    }

    @Test
    void newGameStartsFreshAndDoesNotInheritProcessedEvents() {
        ExtremeEconomy firstGame = new ExtremeEconomy(2);
        firstGame.tryPurchase(0, ExtremeCard.SHIELD, "purchase-1");
        ExtremeEconomy secondGame = new ExtremeEconomy(2);
        assertEquals(100, secondGame.balanceOf(0));
        assertTrue(secondGame.tryPurchase(0, ExtremeCard.SHIELD, "purchase-1"));
        assertEquals(40, secondGame.balanceOf(0));
    }

    @Test
    void invalidInputsLeaveBalanceUnchanged() {
        ExtremeEconomy economy = new ExtremeEconomy(2);
        assertThrows(IllegalArgumentException.class,
                () -> economy.balanceOf(-1));
        assertThrows(IllegalArgumentException.class,
                () -> economy.credit(2, 20, "reward-1"));
        assertThrows(IllegalArgumentException.class,
                () -> economy.credit(0, -1, "reward-2"));
        assertThrows(IllegalArgumentException.class,
                () -> economy.applyPenalty(0, 0, "penalty-1"));
        assertThrows(IllegalArgumentException.class,
                () -> economy.tryPurchase(0, ExtremeCard.SHIELD, ""));
        assertThrows(NullPointerException.class,
                () -> economy.tryPurchase(0, null, "purchase-1"));
        assertEquals(100, economy.balanceOf(0));
    }
}
