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
    void narrowWindowUsesTwoColumnsAndAReallyNarrowWindowStacksCards() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel panel = ExtremeCardShopDialog.createContent(() -> snapshot(100, false),
                    request -> new ExtremeCardShop.PurchaseResult(false, "נדחה"), () -> {});
            panel.setSize(590, 750);
            layoutRepeatedly(panel);
            Component first = find(panel, "card-EXACT_MOVE");
            Component second = find(panel, "card-SHIELD");
            Component third = find(panel, "card-DICE_LOCK");
            assertEquals(first.getY(), second.getY());
            assertNotEquals(first.getX(), second.getX());
            assertTrue(third.getY() > first.getY());
            JScrollPane scroll = (JScrollPane) find(panel, "shop-scroll");
            assertEquals(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER, scroll.getHorizontalScrollBarPolicy());

            panel.setSize(410, 750);
            layoutRepeatedly(panel);
            assertEquals(first.getX(), second.getX());
            assertTrue(second.getY() > first.getY());
        });
    }

    @Test
    void cardPricesComeFromModelAndBaseExitCostsOneHundred() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel panel = ExtremeCardShopDialog.createContent(() -> snapshot(100, false),
                    request -> new ExtremeCardShop.PurchaseResult(false, "נדחה"), () -> {});
            for (ExtremeCard card : ExtremeCard.values()) {
                assertEquals(Integer.toString(card.price()),
                        ((JLabel) find(panel, "price-" + card.name())).getText());
            }
            assertEquals("100", ((JLabel) find(panel, "price-BASE_EXIT")).getText());
        });
    }

    @Test
    void targetSelectionUpdatesAvailabilityAndKeepsKeyboardControls() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel panel = ExtremeCardShopDialog.createContent(() -> snapshot(100, false),
                    request -> new ExtremeCardShop.PurchaseResult(false, "נדחה"), () -> {});
            JTextArea status = (JTextArea) find(panel, "status-BASE_EXIT");
            JComboBox<?> targets = (JComboBox<?>) find(panel, "target-BASE_EXIT");
            JButton buy = (JButton) find(panel, "buy-BASE_EXIT");
            assertTrue(status.getText().contains("מטרה"));
            assertTrue(targets.isFocusable());
            assertTrue(buy.isFocusable());
            targets.setSelectedIndex(0);
            assertTrue(status.getText().contains("זמין לרכישה"));
            assertTrue(buy.isEnabled());
            targets.setSelectedIndex(-1);
            assertFalse(buy.isEnabled());
        });
    }

    @Test
    void illustratedCardsInWideLayoutPreserveDescriptionsDurationsAndActions() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel panel = ExtremeCardShopDialog.createContent(() -> snapshot(100, false),
                    request -> new ExtremeCardShop.PurchaseResult(false, "נדחה"), () -> {});
            panel.setSize(960, 815);
            layoutRepeatedly(panel);
            Component first = find(panel, "card-EXACT_MOVE");
            Component fourth = find(panel, "card-DOUBLE_REWARD");
            Component fifth = find(panel, "card-MANDATORY_QUESTION");
            assertEquals(first.getY(), fourth.getY());
            assertNotEquals(first.getX(), fourth.getX());
            assertTrue(fifth.getY() > first.getY());
            for (ExtremeCard card : ExtremeCard.values()) {
                JPanel tile = (JPanel) find(panel, "card-" + card.name());
                Component artwork = find(panel, "art-" + card.name());
                assertNotNull(artwork);
                assertTrue(artwork.getHeight() >= 80);
                assertTrue(tile.getHeight() >= artwork.getHeight());
                assertTextFits((JTextArea) find(panel, "description-" + card.name()));
                assertTextFits((JTextArea) find(panel, "duration-" + card.name()));
                assertTextFits((JTextArea) find(panel, "status-" + card.name()));
                assertTrue(((JButton) find(panel, "buy-" + card.name())).getHeight() >= 28);
            }
        });
    }

    @Test
    void longUnavailableReasonsRemainVisibleAfterResizing() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            ExtremeCardShop.Snapshot base = snapshot(100, false);
            List<ExtremeCardShop.Offer> offers = Arrays.stream(ExtremeCard.values())
                    .map(card -> new ExtremeCardShop.Offer(card, false,
                            "כבר בוצעה רכישה בתור זה או שהתור הסתיים.", List.of()))
                    .toList();
            ExtremeCardShop.Snapshot unavailable = new ExtremeCardShop.Snapshot(
                    base.playerName(), base.playerIndex(), base.balance(), base.turnId(), base.window(), offers);
            JPanel panel = ExtremeCardShopDialog.createContent(() -> unavailable,
                    request -> new ExtremeCardShop.PurchaseResult(false, "נדחה"), () -> {});
            for (int width : new int[]{1060, 960, 590, 410}) {
                panel.setSize(width, 815);
                layoutRepeatedly(panel);
                for (ExtremeCard card : ExtremeCard.values()) {
                    assertTextFits((JTextArea) find(panel, "description-" + card.name()));
                    assertTextFits((JTextArea) find(panel, "duration-" + card.name()));
                    JTextArea status = (JTextArea) find(panel, "status-" + card.name());
                    assertTextFits(status);
                    assertFalse(((JButton) find(panel, "buy-" + card.name())).isEnabled());
                }
            }
        });
    }

    private void assertTextFits(JTextArea area) {
        assertNotNull(area);
        assertTrue(area.getWidth() > 0, area.getName());
        try {
            java.awt.geom.Rectangle2D last = area.modelToView2D(area.getText().length());
            assertNotNull(last, area.getName());
            assertTrue(last.getMaxY() <= area.getHeight() - area.getInsets().bottom + 1,
                    area.getName() + ": text clipped, height=" + area.getHeight() + ", end=" + last);
        } catch (javax.swing.text.BadLocationException failure) {
            fail(failure);
        }
    }

    private void layoutRepeatedly(Container panel) {
        for (int i = 0; i < 4; i++) layoutRecursively(panel);
    }

    private void layoutRecursively(Container parent) {
        parent.doLayout();
        for (Component component : parent.getComponents()) {
            if (component instanceof Container child) layoutRecursively(child);
        }
    }
}
