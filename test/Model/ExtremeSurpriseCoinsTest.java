package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The engine side of the coin surprises (Koala-Extreme-Final, p. 4). Drawing them with the Extreme odds
 * belongs to the surprise draw, so here a fixed ticket stands for the tested outcome.
 * Owner: Gal (Extreme).
 */
class ExtremeSurpriseCoinsTest {

    private static final int GAL = 0;
    private static final int DOR = 1;
    private static final Position SURPRISE = new HardBoardLayout().routes().get(PlayerColor.RED).get(22);

    @ParameterizedTest(name = "{0}: 100 to {1}")
    @DisplayName("The player who landed wins or loses the coins, and the turn passes as usual")
    @CsvSource({"WIN_50_COINS, 150", "WIN_30_COINS, 130", "LOSE_30_COINS, 70"})
    void coinsGoToThePlayerWhoLanded(SurpriseType type, int balance) {
        GameEngine engine = engineDrawing(type, 2, 2);
        engine.state().piece(0).moveTo(20);
        engine.rollDice();
        engine.movePiece(0);
        assertEquals(balance, coins(engine, GAL));
        assertEquals(100, coins(engine, DOR));
        assertEquals(22, engine.state().piece(0).step());
        assertEquals(DOR, engine.state().currentPlayerIndex());
    }

    @Test
    @DisplayName("Every landing is a new event, and a penalty stops at 0")
    void penaltyOfASecondLandingStopsAtZero() {
        GameEngine engine = engineDrawing(SurpriseType.LOSE_30_COINS, 2, 2, 3, 2, 2);
        GameState state = engine.state();
        state.piece(0).moveTo(20);
        state.piece(1).moveTo(20);
        ExtremeCardShop.Snapshot shop = engine.cardShop();
        assertTrue(engine.buyCard(new ExtremeCardShop.PurchaseRequest(
                shop.turnId(), GAL, ExtremeCard.DICE_LOCK, "player:1")).successful());
        engine.rollDice();
        engine.movePiece(0);
        assertEquals(20, coins(engine, GAL));       // 100 - 50 - 30
        engine.rollDice();                          // Dor: 3, step die only, no move
        assertEquals(GAL, state.currentPlayerIndex());
        engine.rollDice();
        engine.movePiece(1);
        assertEquals(0, coins(engine, GAL));
    }

    private static GameEngine engineDrawing(SurpriseType type, Integer... dice) {
        int scriptedValue = switch (type) {
            case WIN_50_COINS -> 1;
            case WIN_30_COINS -> 27;
            case LOSE_30_COINS -> 42;
            default -> throw new IllegalArgumentException(
                    "Expected a coin surprise, got " + type);
        };

        return new GameEngine(
                ExtremeTestSupport.boardWithSurpriseAt(SURPRISE),
                List.of("Gal", "Dor"),
                List.of(PlayerColor.values()).subList(0, 2),
                new Dice(new TestSupport.ScriptedRandom(dice)),
                new TestSupport.ManualClock(),
                new SurpriseSelector(
                        new TestSupport.ScriptedRandom(scriptedValue, scriptedValue)));
    }
    private static int coins(GameEngine engine, int player) {
        return engine.coinsOf(engine.state().players().get(player));
    }
}
