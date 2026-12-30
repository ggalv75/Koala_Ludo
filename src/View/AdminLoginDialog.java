package View;

import Model.AdminAuthenticator;
import Model.AuthenticationService;

import javax.swing.*;
import java.awt.*;
import java.util.Arrays;
import java.util.Objects;

/**
 * Administrator login before the question management wizard (SRS FR-54, NFR-03).
 *
 * <p>Security choices on this screen:
 * <ul>
 *   <li>the password is typed in a {@link JPasswordField}, so it is never shown and is read as a
 *       {@code char[]} that is cleared right after the check (a {@code String} would stay in memory);</li>
 *   <li>the message after a failed login does not say whether the user name or the password was wrong;</li>
 *   <li>when no attempts are left the window closes, and it does not open again until the
 *       application is restarted.</li>
 * </ul>
 * The check itself and the count of failed logins belong to the {@link AdminAuthenticator}; this
 * class never sees stored credentials, and reopening the window does not give new attempts.
 */
public final class AdminLoginDialog extends JDialog {
    private static final long serialVersionUID = 1L;

    private final transient AdminAuthenticator authenticator;
    private final JTextField username = Theme.textField();
    private final JPasswordField password = new JPasswordField();
    private final JLabel error = Theme.label(" ", 13, false);
    private boolean authenticated;

    /** Build the modal login window over the given parent. */
    AdminLoginDialog(Window owner, AdminAuthenticator authenticator) {
        super(owner, "כניסת מנהל", ModalityType.APPLICATION_MODAL);
        this.authenticator = Objects.requireNonNull(authenticator, "authenticator");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setContentPane(buildContent());
        // Failures from an earlier opening still count, so the user sees what is left.
        if (authenticator.remainingAttempts() < AuthenticationService.MAX_FAILED_ATTEMPTS) {
            showError(attemptsLeftText());
        }
        applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    /** How the login window was closed. */
    public enum Outcome {
        /** An administrator logged in. */
        AUTHENTICATED,
        /** The user pressed cancel or closed the window. */
        CANCELLED,
        /** Too many failed attempts; access is denied until the application is restarted. */
        LOCKED
    }

    /**
     * Show the login window, wait until it closes and report how it was closed.
     * When the login is already blocked the window is not shown at all.
     */
    public static Outcome show(Component parent, AdminAuthenticator authenticator) {
        if (authenticator.remainingAttempts() == 0) return Outcome.LOCKED;
        Window owner = parent instanceof Window window ? window
                : parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        AdminLoginDialog dialog = new AdminLoginDialog(owner, authenticator);
        dialog.setVisible(true);
        return dialog.outcome();
    }

    /** The result so far: authenticated, locked after too many failures, or otherwise cancelled. */
    public Outcome outcome() {
        if (authenticated) return Outcome.AUTHENTICATED;
        return authenticator.remainingAttempts() == 0 ? Outcome.LOCKED : Outcome.CANCELLED;
    }

    /** Current error text (for tests). */
    String errorText() { return error.getText().trim(); }

    /** Fill the fields as a user would type them (for tests). */
    void fill(String user, String pass) {
        username.setText(user);
        password.setText(pass);
    }

    /** Check the entered details: empty fields, then the authenticator, then the attempt limit. */
    void submit() {
        if (outcome() == Outcome.LOCKED) return;
        String user = username.getText().trim();
        char[] secret = password.getPassword();
        try {
            if (user.isEmpty() || secret.length == 0) {
                showError("יש להזין שם משתמש וסיסמה.");
                return;
            }
            final boolean accepted;
            try {
                accepted = authenticator.authenticate(user, secret);
            } catch (IllegalStateException unavailable) {
                // A credential store failure is not a wrong password.
                password.setText("");
                showError("לא ניתן לאמת את פרטי הכניסה כרגע. נסו שוב.");
                return;
            }
            if (accepted) {
                authenticated = true;
                dispose();
                return;
            }
            password.setText("");
            if (outcome() == Outcome.LOCKED) {
                dispose(); // the Controller reports the blocked access (Outcome.LOCKED)
                return;
            }
            showError("שם המשתמש או הסיסמה שגויים. " + attemptsLeftText());
        } finally {
            Arrays.fill(secret, '\0'); // do not keep the password in memory
        }
    }

    /** How many failed logins are still allowed. */
    private String attemptsLeftText() {
        int left = authenticator.remainingAttempts();
        return left == 1 ? "נותר ניסיון אחד." : "נותרו " + left + " ניסיונות.";
    }

    /** Show the message in red under the fields. */
    private void showError(String text) {
        error.setText(text);
        error.setForeground(Theme.KOALA_ERROR);
    }

    /** Fields, error line and buttons. */
    private JPanel buildContent() {
        AdminForm form = new AdminForm("כניסת מנהל", "הזינו את פרטי החשבון לניהול מאגר השאלות");
        username.setName("admin-username");
        password.setName("admin-password");
        error.setName("admin-error");
        form.field("שם משתמש", username);
        form.field("סיסמה", password);
        JButton login = Theme.button("כניסה", true);
        login.setName("admin-login");
        JButton cancel = Theme.button("ביטול", false);
        cancel.setName("admin-cancel");
        login.addActionListener(e -> submit());
        cancel.addActionListener(e -> dispose());
        getRootPane().setDefaultButton(login);
        form.actions(error, login, cancel);
        return form;
    }
}