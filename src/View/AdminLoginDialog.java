package View;

import Model.AdminAuthenticator;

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
 *   <li>after {@link #MAX_ATTEMPTS} failed logins the window closes and access is denied.</li>
 * </ul>
 * The check itself is done by an {@link AdminAuthenticator}; this class never sees stored credentials.
 */
public final class AdminLoginDialog extends JDialog {
    private static final long serialVersionUID = 1L;

    /** Failed logins allowed each time the window is opened. */
    public static final int MAX_ATTEMPTS = 3;

    private final transient AdminAuthenticator authenticator;
    private final JTextField username = Theme.textField();
    private final JPasswordField password = new JPasswordField();
    private final JLabel error = Theme.label(" ", 13, false);
    private int failedAttempts;
    private boolean authenticated;

    /** Build the modal login window over the given parent. */
    AdminLoginDialog(Window owner, AdminAuthenticator authenticator) {
        super(owner, "כניסת מנהל", ModalityType.APPLICATION_MODAL);
        this.authenticator = Objects.requireNonNull(authenticator, "authenticator");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setContentPane(buildContent());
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
        /** Too many failed attempts; access is denied. */
        LOCKED
    }

    /** Show the login window, wait until it closes and report how it was closed. */
    public static Outcome show(Component parent, AdminAuthenticator authenticator) {
        Window owner = parent instanceof Window window ? window
                : parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        AdminLoginDialog dialog = new AdminLoginDialog(owner, authenticator);
        dialog.setVisible(true);
        return dialog.outcome();
    }

    /** The result so far: authenticated, locked after too many failures, or otherwise cancelled. */
    public Outcome outcome() {
        if (authenticated) return Outcome.AUTHENTICATED;
        return failedAttempts >= MAX_ATTEMPTS ? Outcome.LOCKED : Outcome.CANCELLED;
    }

    /** Failed logins so far (for tests). */
    int failedAttempts() { return failedAttempts; }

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
            if (authenticator.authenticate(user, secret)) {
                authenticated = true;
                dispose();
                return;
            }
            failedAttempts++;
            password.setText("");
            int left = MAX_ATTEMPTS - failedAttempts;
            if (left <= 0) {
                dispose(); // the Controller reports the blocked access (Outcome.LOCKED)
                return;
            }
            showError("שם המשתמש או הסיסמה שגויים. נותרו " + left + " ניסיונות.");
        } finally {
            Arrays.fill(secret, '\0'); // do not keep the password in memory
        }
    }

    /** Show the message in red under the fields. */
    private void showError(String text) {
        error.setText(text);
        error.setForeground(Theme.KOALA_ERROR);
    }

    /** Fields, error line and buttons. */
    private JPanel buildContent() {
        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBackground(Color.WHITE);
        content.setBorder(BorderFactory.createEmptyBorder(20, 24, 18, 24));

        JLabel title = Theme.label("ניהול שאלות - כניסת מנהל", 20, true);
        title.setForeground(Theme.KOALA_TEXT);
        title.setHorizontalAlignment(SwingConstants.CENTER);
        content.add(title, BorderLayout.NORTH);

        username.setName("admin-username");
        password.setName("admin-password");
        password.setFont(Theme.font(15, false));
        password.setBorder(username.getBorder());
        username.setColumns(18);
        password.setColumns(18);
        error.setName("admin-error");

        JPanel fields = new JPanel(new GridLayout(0, 1, 0, 6));
        fields.setOpaque(false);
        fields.add(Theme.label("שם משתמש", 14, true));
        fields.add(username);
        fields.add(Theme.label("סיסמה", 14, true));
        fields.add(password);
        fields.add(error);
        content.add(fields, BorderLayout.CENTER);

        JButton login = Theme.button("כניסה", true);
        login.setName("admin-login");
        login.setBackground(Theme.KOALA_PRIMARY);
        login.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.KOALA_PRIMARY_DARK),
                BorderFactory.createEmptyBorder(8, 22, 8, 22)));
        JButton cancel = Theme.button("ביטול", false);
        cancel.setName("admin-cancel");
        login.addActionListener(e -> submit());
        cancel.addActionListener(e -> dispose());
        getRootPane().setDefaultButton(login);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        buttons.setOpaque(false);
        buttons.add(login);
        buttons.add(cancel);
        content.add(buttons, BorderLayout.SOUTH);
        return content;
    }
}
