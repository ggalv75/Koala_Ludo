package View;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import Model.AdminAuthenticator;

/** Administrator login (FR-54, NFR-03): the dialog is driven without showing it. */
class AdminLoginDialogTest {

    private final List<char[]> passwordsSeen = new ArrayList<>();

    /** Accepts only admin / koala123 and remembers the arrays it was given. */
    private final AdminAuthenticator authenticator = (user, password) -> {
        passwordsSeen.add(password);
        return user.equals("admin") && new String(password).equals("koala123");
    };

    private AdminLoginDialog dialog() {
        return new AdminLoginDialog(null, authenticator);
    }

    @Test
    void storeFailureDoesNotConsumeAnAttemptOrExposeDetails() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AdminLoginDialog login = new AdminLoginDialog(null, (user, secret) -> {
                if (passwordsSeen.isEmpty()) {
                    passwordsSeen.add(secret);
                    throw new IllegalStateException("private database details",
                            new java.sql.SQLException("connection failed"));
                }
                return true;
            });
            try {
                login.fill("admin", "sample");
                login.submit();
                assertEquals(AdminLoginDialog.Outcome.CANCELLED, login.outcome());
                assertEquals(0, login.failedAttempts());
                assertEquals("לא ניתן לאמת את פרטי הכניסה כרגע. נסו שוב.", login.errorText());
                assertArrayEquals(new char[6], passwordsSeen.get(0));
                login.submit();
                assertEquals("יש להזין שם משתמש וסיסמה.", login.errorText());
                login.fill("admin", "sample");
                login.submit();
                assertEquals(AdminLoginDialog.Outcome.AUTHENTICATED, login.outcome());
            } finally {
                login.dispose();
            }
        });
    }

    @Test
    void correctDetailsAuthenticate() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AdminLoginDialog dialog = dialog();
            dialog.fill("admin", "koala123");
            dialog.submit();
            assertEquals(AdminLoginDialog.Outcome.AUTHENTICATED, dialog.outcome());
            assertFalse(dialog.isDisplayable(), "the window closes after login");
        });
    }

    @Test
    void emptyFieldsAreRejectedWithoutCallingAuthenticatorOrCountingAttempt() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AdminLoginDialog dialog = dialog();
            dialog.fill("admin", "");
            dialog.submit();
            assertTrue(passwordsSeen.isEmpty());
            assertEquals(0, dialog.failedAttempts());
            assertEquals("יש להזין שם משתמש וסיסמה.", dialog.errorText());
            dialog.dispose();
        });
    }

    @Test
    void wrongPasswordShowsGenericMessageAndAttemptsLeft() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AdminLoginDialog dialog = dialog();
            dialog.fill("admin", "wrong");
            dialog.submit();
            assertEquals(1, dialog.failedAttempts());
            assertEquals("שם המשתמש או הסיסמה שגויים. נותרו 2 ניסיונות.", dialog.errorText());
            assertEquals(AdminLoginDialog.Outcome.CANCELLED, dialog.outcome());
            dialog.dispose();
        });
    }

    @Test
    void threeFailuresLockTheLogin() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AdminLoginDialog dialog = dialog();
            for (int i = 0; i < AdminLoginDialog.MAX_ATTEMPTS; i++) {
                dialog.fill("admin", "wrong" + i);
                dialog.submit();
            }
            assertEquals(AdminLoginDialog.Outcome.LOCKED, dialog.outcome());
            assertFalse(dialog.isDisplayable());

            dialog.fill("admin", "koala123");
            dialog.submit();
            assertEquals(AdminLoginDialog.Outcome.LOCKED, dialog.outcome(), "no login after the lock");
        });
    }

    @Test
    void passwordArrayIsClearedAfterCheck() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AdminLoginDialog dialog = dialog();
            dialog.fill("admin", "wrong");
            dialog.submit();
            char[] used = passwordsSeen.get(0);
            for (char c : used) assertEquals('\0', c);
            dialog.dispose();
        });
    }

    @Test
    void denyAllRejectsEveryLogin() {
        assertFalse(AdminAuthenticator.denyAll().authenticate("admin", "koala123".toCharArray()));
    }
}
