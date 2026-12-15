package View;

import java.awt.*;

/** All message boxes of the application. */
public final class Dialogs {

    /** Prevent external construction of the dialog helper. */
    private Dialogs() { }

    /** Show a themed error dialog. */
    public static void error(Component parent,String message) {
        MessageDialog.show(parent,"שגיאה",message,MessageDialog.Type.ERROR);
    }

    /** Show a themed validation warning. */
    public static void warning(Component parent,String message) {
        MessageDialog.show(parent,"בדיקת קלט",message,MessageDialog.Type.WARNING);
    }

    /** Show a themed informational message. */
    public static void info(Component parent,String title,String message) {
        MessageDialog.show(parent,title,message,MessageDialog.Type.INFO);
    }

    /** Ask the user to confirm a potentially destructive action. */
    public static boolean confirm(Component parent,String title,String message) {
        return confirm(parent,title,message,"כן","לא");
    }

    /** Confirmation with custom button captions. */
    public static boolean confirm(Component parent,String title,String message,String yesText,String noText) {
        return ConfirmDialog.show(parent,title,message,yesText,noText);
    }

    /** Display the custom Koala rules dialog. */
    public static void rules(Component parent) {
        RulesDialog.show(parent);
    }

    /** Escape untrusted text before rendering it as Swing HTML. */
    static String escape(String text) {
        return text.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
    }
}