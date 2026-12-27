package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Component;
import java.awt.Container;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import View.GameBoardView;
import View.GameSounds;

class ExactMoveDisplayIntegrationTest {

    @Test
    void exactMovePurchaseShowsExtendedStepsWithoutChangingTheDiceRoll() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            GameEngine engine = ExtremeTestSupport.engine(
                    ExtremeTestSupport.plainBoard(), 2, 3, 2);
            GameState state = engine.state();
            state.piece(0).moveTo(20);

            GameBoardView view = new GameBoardView(
                    () -> 0L,
                    () -> {},
                    pieceId -> {},
                    () -> {},
                    GameSounds.silent());

            try {
                engine.addListener(view);
                view.onStateChanged(state);

                engine.rollDice();
                DiceRoll originalRoll = state.latestRoll();
                assertEquals(3, originalRoll.trackSteps());

                ExtremeCardShop.Snapshot shop = engine.cardShop();
                ExtremeCardShop.Offer offer = shop.offers().stream()
                        .filter(item -> item.card() == ExtremeCard.EXACT_MOVE)
                        .findFirst()
                        .orElseThrow();

                assertTrue(offer.available(), offer.reason());

                ExtremeCardShop.Target target = offer.targets().stream()
                        .filter(item -> item.id().equals("exact:0:1"))
                        .findFirst()
                        .orElseThrow();

                ExtremeCardShop.PurchaseResult result = engine.buyCard(
                        new ExtremeCardShop.PurchaseRequest(
                                shop.turnId(),
                                shop.playerIndex(),
                                ExtremeCard.EXACT_MOVE,
                                target.id()));

                assertTrue(result.successful(), result.message());
                assertEquals(originalRoll, state.latestRoll());
                assertTrue(state.hasDisplayedTrackStepsOverride());
                assertEquals(4, state.displayedTrackSteps());

                JLabel trackSteps = findLabel(view, "track-steps-info");
                assertNotNull(trackSteps);
                assertTrue(trackSteps.isVisible());
                assertEquals("צעדים במסלול: 4", trackSteps.getText());
            } finally {
                engine.removeListener(view);
                view.stopClock();
            }
        });
    }

    private static JLabel findLabel(Component component, String name) {
        if (component instanceof JLabel label && name.equals(label.getName())) {
            return label;
        }

        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                JLabel found = findLabel(child, name);
                if (found != null) {
                    return found;
                }
            }
        }

        return null;
    }
}