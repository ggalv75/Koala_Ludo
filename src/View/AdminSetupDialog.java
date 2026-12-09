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
        /** The password array is temporary and is cleared immediately after this call. */
        void create(String username, char[] password) throws Exception;
    }

    private final SetupAction action;
    private final int minimumPasswordLength;
    private final JTextField username = Theme.textField();
    private final JPasswordField password = new JPasswordField(20);
    private final JPasswordField confirmation = new JPasswordField(20);
    private final JLabel error = Theme.label(" ", 13, false);
    private boolean created;

    AdminSetupDialog(Window owner, int minimumPasswordLength, SetupAction action) {
        super(owner, "הגדרת מנהל ראשוני", ModalityType.APPLICATION_MODAL);
        this.action = Objects.requireNonNull(action, "action");
        if (minimumPasswordLength < 1) throw new IllegalArgumentException("Invalid password length");
        this.minimumPasswordLength = minimumPasswordLength;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setContentPane(buildContent());
        applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    public static boolean show(Component parent, int minimumPasswordLength, SetupAction action) {
        Window owner = parent instanceof Window window ? window
                : parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        AdminSetupDialog dialog = new AdminSetupDialog(owner, minimumPasswordLength, action);
        dialog.setVisible(true);
        return dialog.created;
    }

    private JPanel buildContent() {
        JPanel panel = new JPanel(new BorderLayout(0, 14));
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createEmptyBorder(22, 24, 22, 24));
        JLabel title = Theme.label("הגדרת חשבון מנהל לניהול השאלות", 20, true);
        title.setHorizontalAlignment(SwingConstants.CENTER);
        panel.add(title, BorderLayout.NORTH);
        username.setColumns(22);
        username.setName("admin-setup-username");
        password.setName("admin-setup-password");
        confirmation.setName("admin-setup-confirmation");
        error.setName("admin-setup-error");
        error.setForeground(Theme.KOALA_ERROR);
        password.setFont(Theme.font(15, false));
        confirmation.setFont(Theme.font(15, false));
        JPanel fields = new JPanel(new GridLayout(0, 1, 0, 6));
        fields.setOpaque(false);
        fields.add(Theme.label("שם משתמש", 14, true));
        fields.add(username);
        fields.add(Theme.label("סיסמה", 14, true));
        fields.add(password);
        fields.add(Theme.label("אימות סיסמה", 14, true));
        fields.add(confirmation);
        fields.add(Theme.label("הסיסמה צריכה להכיל לפחות "
                + minimumPasswordLength + " תווים.", 13, false));
        fields.add(error);
        panel.add(fields, BorderLayout.CENTER);
        JButton submit = Theme.button("יצירת מנהל", true);
        submit.setName("admin-setup-submit");
        submit.addActionListener(event -> submit());
        JButton cancel = Theme.button("ביטול", false);
        cancel.setName("admin-setup-cancel");
        cancel.addActionListener(event -> dispose());
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.CENTER));
        actions.setOpaque(false);
        actions.add(submit);
        actions.add(cancel);
        panel.add(actions, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(submit);
        return panel;
    }

    void submit() {
        if (created) return;
        char[] secret = password.getPassword();
        char[] repeated = confirmation.getPassword();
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
            action.create(user, secret);
            created = true;
            dispose();
        } catch (Exception problem) {
            error.setText("לא ניתן להשלים את הגדרת המנהל. נסו שוב.");
        } finally {
            Arrays.fill(secret, '\0');
            Arrays.fill(repeated, '\0');
            password.setText("");
            confirmation.setText("");
        }
    }

    @Override
    public void dispose() {
        password.setText("");
        confirmation.setText("");
        super.dispose();
    }

    void fill(String user, String secret, String repeated) {
        username.setText(user);
        password.setText(secret);
        confirmation.setText(repeated);
    }

    boolean wasCreated() { return created; }
    String errorText() { return error.getText().strip(); }
}
