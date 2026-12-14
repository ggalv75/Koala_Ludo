package Controller;

import Model.ApplicationData;
import Model.GameHistoryRepository;
import View.Dialogs;
import View.GameSounds;
import View.SoundManager;

import javax.swing.*;
import java.io.IOException;
import java.sql.SQLException;

/** Opens persistent data, then starts the application on the Swing event thread. */
public final class LudoApplication {
    /** Prevent construction of the application entry-point utility. */
    private LudoApplication() { }

    /** Launch the application safely on the Swing event dispatch thread. */
    public static void main(String[] args) {
        final ApplicationData data;
        try {
            // Database work runs before creating Swing components.
            data = ApplicationData.openDefault();
        } catch (IOException | SQLException | RuntimeException error) {
            String message = "לא ניתן לפתוח את נתוני המשחק.\n"
                    + "יש לוודא שקובצי הנתונים ומפתח בסיס הנתונים זמינים.";
            SwingUtilities.invokeLater(() -> Dialogs.error(null, message));
            return;
        }

        SwingUtilities.invokeLater(() -> {
            try {
                // The cross-platform look keeps colours and Hebrew layout the same on every computer.
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (ReflectiveOperationException | UnsupportedLookAndFeelException ignored) {
                // The default look and feel is fine as well.
            }

            GameSounds sounds = null;
            try {
                sounds = new SoundManager();
                GameSounds activeSounds = sounds;
                Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                    activeSounds.shutdown();
                    data.close();
                }, "koala-data-shutdown"));
                // The history is kept per computer, in the same user folder as the question database.
                GameHistoryRepository history = GameHistoryRepository.inAppFolder(data.directory());
                new GameController(sounds, history, data).start();
            } catch (RuntimeException error) {
                if (sounds != null) sounds.shutdown();
                data.close();
                Dialogs.error(null, "לא ניתן להפעיל את המשחק.");
            }
        });
    }
}