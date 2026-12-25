package Model;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The engine gives every Extreme game its own balances, and the other levels none
 * (Koala-Extreme-Final, p. 4 and 6). Owner: Gal (Extreme).
 */
class ExtremeGameSetupTest {

    private static final int GAL = 0;

    @ParameterizedTest(name = "{0} players")
    @DisplayName("P. 4: every player starts with 100 coins, and nothing is carried over to the next game")
    @ValueSource(ints = {2, 3, 4})
    void everyGameStartsWithNewBalances(int players) {
        GameState first = ExtremeTestSupport.engine(Difficulty.EXTREME, players).state();
        ExtremeEconomy economy = first.economy().orElseThrow();
        assertTrue(economy.tryPurchase(GAL, ExtremeCard.SHIELD, first.eventIds().purchase()));
        assertEquals(40, first.economy().orElseThrow().balanceOf(GAL));

        GameState second = ExtremeTestSupport.engine(Difficulty.EXTREME, players).state();
        for (int player = 0; player < players; player++) {
            assertEquals(100, second.economy().orElseThrow().balanceOf(player));
        }
        assertTrue(second.economy().orElseThrow()
                .tryPurchase(GAL, ExtremeCard.SHIELD, second.eventIds().purchase()), "The same id in a new game");
    }

    @ParameterizedTest
    @DisplayName("Regression, p. 6: no coins at the three original levels")
    @EnumSource(value = Difficulty.class, names = "EXTREME", mode = EnumSource.Mode.EXCLUDE)
    void originalLevelsHaveNoCoins(Difficulty difficulty) {
        assertTrue(ExtremeTestSupport.engine(difficulty, 2).state().economy().isEmpty());
    }
}
