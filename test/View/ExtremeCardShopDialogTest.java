package View;

import Model.CardWindow;
import Model.ExtremeCard;
import Model.ExtremeCardShop;
import javax.swing.*;
import java.awt.Component;
import java.awt.Container;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExtremeCardShopDialogTest {

    private ExtremeCardShop.Snapshot snapshot(int balance, boolean bought) {
        List<ExtremeCardShop.Offer> offers = Arrays.stream(ExtremeCard.values())
                .map(card -> {
                    boolean available = !bought && card != ExtremeCard.EXACT_MOVE;
                    List<ExtremeCardShop.Target> targets = !available ? List.of()
                            : card == ExtremeCard.BASE_EXIT
                            ? List.of(new ExtremeCardShop.Target("piece:0", "כלי 1"),
                                      new ExtremeCardShop.Target("piece:1", "כלי 2"))
                            : List.of(ExtremeCardShop.NO_TARGET);
                    return new ExtremeCardShop.Offer(card, available,
                            available ? "" : "הרכישה אינה זמינה כעת.", targets);
                }).toList();
        return new ExtremeCardShop.Snapshot("Diana", 0, balance, "turn-1",
                bought ? CardWindow.CLOSED : CardWindow.BEFORE_FIRST_THROW, offers);
    }

    private Component find(Component component, String name) {
        if (name.equals(component.getName())) return component;
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                Component found = find(child, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    @Test
    void contentContainsAllEightCardsAndDisplaysBalance() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel panel = ExtremeCardShopDialog.createContent(() -> snapshot(100, false),
                    request -> new ExtremeCardShop.PurchaseResult(false, "לא בוצע"), () -> {});
            for (ExtremeCard card : ExtremeCard.values()) {
                assertNotNull(find(panel, "card-" + card.name()));
            }
            assertEquals("100", ((JLabel) find(panel, "shop-balance")).getText());
            assertFalse(((JButton) find(panel, "buy-EXACT_MOVE")).isEnabled());
        });
    }

    @Test
    void multipleTargetsRequireExplicitChoice() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AtomicReference<ExtremeCardShop.PurchaseRequest> sent = new AtomicReference<>();
            JPanel panel = ExtremeCardShopDialog.createContent(() -> snapshot(100, false),
                    request -> {
                        sent.set(request);
                        return new ExtremeCardShop.PurchaseResult(false, "נדחה");
                    }, () -> {});
            JButton buy = (JButton) find(panel, "buy-BASE_EXIT");
            assertFalse(buy.isEnabled());
            JComboBox<?> targets = (JComboBox<?>) find(panel, "target-BASE_EXIT");
            targets.setSelectedIndex(1);
            assertTrue(buy.isEnabled());
            buy.doClick();
            assertEquals("piece:1", sent.get().targetId());
            assertEquals("turn-1", sent.get().turnId());
            assertEquals(0, sent.get().playerIndex());
            assertEquals(ExtremeCard.BASE_EXIT, sent.get().card());
        });
    }

    @Test
    void successfulPurchaseRefreshesBalanceAndDisablesFurtherPurchases() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AtomicReference<ExtremeCardShop.Snapshot> state = new AtomicReference<>(snapshot(100, false));
            AtomicInteger calls = new AtomicInteger();
            JPanel panel = ExtremeCardShopDialog.createContent(state::get, request -> {
                calls.incrementAndGet();
                assertEquals(ExtremeCard.DOUBLE_REWARD, request.card());
                state.set(snapshot(85, true));
                return new ExtremeCardShop.PurchaseResult(true, "הקלף נרכש בהצלחה");
            }, () -> {});
            ((JButton) find(panel, "buy-DOUBLE_REWARD")).doClick();
            assertEquals("85", ((JLabel) find(panel, "shop-balance")).getText());
            assertFalse(((JButton) find(panel, "buy-DOUBLE_REWARD")).isEnabled());
            assertFalse(((JButton) find(panel, "buy-BASE_EXIT")).isEnabled());
            assertEquals(1, calls.get());
            assertEquals("הקלף נרכש בהצלחה", ((JLabel) find(panel, "shop-feedback")).getText());
        });
    }

    @Test
    void rejectedPurchaseDoesNotShowSuccessOrChangeBalance() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel panel = ExtremeCardShopDialog.createContent(() -> snapshot(100, false),
                    request -> new ExtremeCardShop.PurchaseResult(false, "אין מטרה חוקית"), () -> {});
            ((JButton) find(panel, "buy-DOUBLE_REWARD")).doClick();
            assertEquals("100", ((JLabel) find(panel, "shop-balance")).getText());
            assertEquals("אין מטרה חוקית", ((JLabel) find(panel, "shop-feedback")).getText());
        });
    }

    @Test
    void closingShopDoesNotPurchaseAnything() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AtomicInteger purchases = new AtomicInteger();
            AtomicInteger closes = new AtomicInteger();
            JPanel panel = ExtremeCardShopDialog.createContent(() -> snapshot(100, false),
                    request -> {
                        purchases.incrementAndGet();
                        return new ExtremeCardShop.PurchaseResult(true, "נרכש");
                    }, closes::incrementAndGet);
            ((JButton) find(panel, "shop-close")).doClick();
            assertEquals(0, purchases.get());
            assertEquals(1, closes.get());
        });
    }

    @Test
    void narrowWindowStacksCardsInsteadOfClippingHorizontally() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel panel = ExtremeCardShopDialog.createContent(() -> snapshot(100, false),
                    request -> new ExtremeCardShop.PurchaseResult(false, "נדחה"), () -> {});
            panel.setSize(590, 750);
            layoutRecursively(panel);
            layoutRecursively(panel);
            Component first = find(panel, "card-EXACT_MOVE");
            Component second = find(panel, "card-SHIELD");
            assertEquals(first.getX(), second.getX());
            assertTrue(second.getY() > first.getY());
        });
    }

    private void layoutRecursively(Container parent) {
        parent.doLayout();
        for (Component component : parent.getComponents()) {
            if (component instanceof Container child) layoutRecursively(child);
        }
    }
}
