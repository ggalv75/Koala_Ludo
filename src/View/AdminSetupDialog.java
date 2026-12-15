package View;

import javax.swing.*;
import java.awt.*;
import java.util.Arrays;
import java.util.Objects;

/** Creates the first administrator; persistence and validation remain in the Model. */
public final class AdminSetupDialog extends JDialog {
    private static final long serialVersionUID = 1L;

    @FunctionalInterface
    public interface SetupAction {
        /** The password and code arrays are temporary and are cleared immediately after this call. */
        void create(String username, char[] password, char[] setupCode) throws Exception;
    }

    private final SetupAction action;
    private final int minimumPasswordLength;
    private final JTextField username = Theme.textField();
    private final JPasswordField password = new JPasswordField(20);
    private final JPasswordField confirmation = new JPasswordField(20);
    private final JPasswordField setupCode = new JPasswordField(20);
    private final String codeLocation;
    private final JLabel error = Theme.label(" ", 13, false);
    private boolean created;

    AdminSetupDialog(Window owner, int minimumPasswordLength, String codeLocation, SetupAction action) {
        super(owner, "הגדרת מנהל ראשוני", ModalityType.APPLICATION_MODAL);
        this.action = Objects.requireNonNull(action, "action");
        this.codeLocation = Objects.requireNonNull(codeLocation, "codeLocation");
        if (minimumPasswordLength < 1) throw new IllegalArgumentException("Invalid password length");
        this.minimumPasswordLength = minimumPasswordLength;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setContentPane(buildContent());
        applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    public static boolean show(Component parent, int minimumPasswordLength, String codeLocation,
                               SetupAction action) {
        Window owner = parent instanceof Window window ? window
                : parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        AdminSetupDialog dialog = new AdminSetupDialog(owner, minimumPasswordLength, codeLocation, action);
        dialog.setVisible(true);
        return dialog.created;
    }

    private JPanel buildContent() {
        AdminForm form = new AdminForm("הגדרת מנהל ראשוני",
                "בחרו שם משתמש וסיסמה באורך " + minimumPasswordLength + " תווים לפחות");
        username.setName("admin-setup-username");
        password.setName("admin-setup-password");
        confirmation.setName("admin-setup-confirmation");
        setupCode.setName("admin-setup-code");
        error.setName("admin-setup-error");
        form.field("שם משתמש", username);
        form.field("סיסמה", password);
        form.field("אימות סיסמה", confirmation);
        form.field("קוד הגדרה חד־פעמי", setupCode);
        form.setupHint(codeLocation);
        JButton submit = Theme.button("יצירת מנהל", true);
        submit.setName("admin-setup-submit");
        submit.addActionListener(event -> submit());
        JButton cancel = Theme.button("ביטול", false);
        cancel.setName("admin-setup-cancel");
        cancel.addActionListener(event -> dispose());
        form.actions(error, submit, cancel);
        getRootPane().setDefaultButton(submit);
        return form;
    }

    void submit() {
        if (created) return;
        char[] secret = password.getPassword();
        char[] repeated = confirmation.getPassword();
        char[] code = setupCode.getPassword();
        try {
            String user = username.getText().strip();
            if (user.isEmpty() || user.length() > 100) {
                error.setText("יש להזין שם משתמש באורך 1 עד 100 תווים.");
                return;
            }
            boolean nonWhitespace = false;
            for (char ch : secret) if (!Character.isWhitespace(ch)) nonWhitespace = true;
            if (secret.length < minimumPasswordLength || secret.length > 1024 || !nonWhitespace) {
                error.setText("יש להזין סיסמה תקינה באורך "
                        + minimumPasswordLength + " עד 1024 תווים.");
                return;
            }
            if (!Arrays.equals(secret, repeated)) {
                error.setText("הסיסמאות אינן תואמות.");
                return;
            }
            if (code.length == 0) {
                error.setText("יש להזין את קוד ההגדרה.");
                return;
            }
            action.create(user, secret, code);
            created = true;
            dispose();
        } catch (Exception problem) {
            error.setText("לא ניתן להשלים את הגדרת המנהל. נסו שוב.");
        } finally {
            Arrays.fill(secret, '\0');
            Arrays.fill(repeated, '\0');
            Arrays.fill(code, '\0');
            password.setText("");
            confirmation.setText("");
            setupCode.setText("");
        }
    }

    @Override
    public void dispose() {
        password.setText("");
        confirmation.setText("");
        setupCode.setText("");
        super.dispose();
    }

    void fill(String user, String secret, String repeated) {
        fill(user, secret, repeated, "test-setup-code");
    }

    void fill(String user, String secret, String repeated, String code) {
        username.setText(user);
        password.setText(secret);
        confirmation.setText(repeated);
        setupCode.setText(code);
    }

    boolean wasCreated() { return created; }
    String errorText() { return error.getText().strip(); }
}
