package View;

import static org.junit.jupiter.api.Assertions.*;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JPasswordField;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class AdminSetupDialogTest {
    private static final String PASSWORD = "Only-A-Test-Admin-Password-27!";

    @AfterEach void closeDialogs() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (Window window : Window.getWindows())
                if (window instanceof AdminSetupDialog) window.dispose();
        });
    }

    @Test void validInputCreatesAccountAndClearsTemporaryPassword() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            List<char[]> seen = new ArrayList<>();
            AdminSetupDialog dialog = new AdminSetupDialog(null, 12, "admin-setup.key", (username, password, code) -> {
                assertEquals("dor-admin", username);
                assertEquals(PASSWORD, new String(password));
                seen.add(password);
            });
            dialog.fill("  dor-admin  ", PASSWORD, PASSWORD);
            dialog.submit();
            assertTrue(dialog.wasCreated());
            assertFalse(dialog.isDisplayable());
            assertEquals(1, seen.size());
            for (char ch : seen.get(0)) assertEquals('\0', ch);
            assertPasswordsEmpty(dialog);
        });
    }

    @Test void mismatchDoesNotCallTheModel() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AtomicInteger calls = new AtomicInteger();
            AdminSetupDialog dialog = new AdminSetupDialog(null, 12, "admin-setup.key", (user, pass, code) -> calls.incrementAndGet());
            dialog.fill("dor-admin", PASSWORD, "A-Different-Password-27!");
            dialog.submit();
            assertEquals(0, calls.get());
            assertFalse(dialog.wasCreated());
            assertEquals("הסיסמאות אינן תואמות.", dialog.errorText());
            assertPasswordsEmpty(dialog);
        });
    }

    @Test void blankUsernameIsRejected() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AdminSetupDialog dialog = new AdminSetupDialog(null, 12, "admin-setup.key", (user, pass, code) -> fail("Unexpected setup"));
            dialog.fill("   ", PASSWORD, PASSWORD);
            dialog.submit();
            assertFalse(dialog.wasCreated());
            assertTrue(dialog.errorText().contains("שם משתמש"));
        });
    }

    @Test void shortPasswordIsRejected() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AdminSetupDialog dialog = new AdminSetupDialog(null, 12, "admin-setup.key", (user, pass, code) -> fail("Unexpected setup"));
            dialog.fill("dor-admin", "short", "short");
            dialog.submit();
            assertFalse(dialog.wasCreated());
            assertTrue(dialog.errorText().contains("12"));
        });
    }

    @Test void whitespaceOnlyPasswordIsRejected() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AdminSetupDialog dialog = new AdminSetupDialog(null, 12, "admin-setup.key", (user, pass, code) -> fail("Unexpected setup"));
            dialog.fill("dor-admin", " ".repeat(12), " ".repeat(12));
            dialog.submit();
            assertFalse(dialog.wasCreated());
            assertFalse(dialog.errorText().isEmpty());
        });
    }

    @Test void storageFailureShowsGenericErrorAndDoesNotCompleteSetup() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            List<char[]> seen = new ArrayList<>();
            AdminSetupDialog dialog = new AdminSetupDialog(null, 12, "admin-setup.key", (user, pass, code) -> {
                seen.add(pass);
                throw new IllegalStateException("Internal database details");
            });
            dialog.fill("dor-admin", PASSWORD, PASSWORD);
            dialog.submit();
            assertFalse(dialog.wasCreated());
            assertEquals("לא ניתן להשלים את הגדרת המנהל. נסו שוב.", dialog.errorText());
            for (char ch : seen.get(0)) assertEquals('\0', ch);
            assertPasswordsEmpty(dialog);
        });
    }

    @Test void closingWithoutSubmissionDoesNotCreateAccountAndClearsFields() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AdminSetupDialog dialog = new AdminSetupDialog(null, 12, "admin-setup.key", (user, pass, code) -> fail("Unexpected setup"));
            dialog.fill("dor-admin", PASSWORD, PASSWORD);
            dialog.dispose();
            assertFalse(dialog.wasCreated());
            assertPasswordsEmpty(dialog);
        });
    }

    private static void assertPasswordsEmpty(Container root) {
        for (Component component : root.getComponents()) {
            if (component instanceof JPasswordField field) assertEquals(0, field.getPassword().length);
            if (component instanceof Container child) assertPasswordsEmpty(child);
        }
    }
}
