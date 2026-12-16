package name.ulbricht.sound;

import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

import name.ulbricht.sound.view.MainView;

/// Application setup of Sound: sets the system look and feel, shows the main window, or an
/// error message if there is no audio output, and releases the audio output when the window is closed.
public final class SoundApp {

    private SoundApp() {
    }

    /// Sets the system look and feel and shows the main window on the event dispatch thread.
    static void launch() {
        // Use the system look and feel
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (ReflectiveOperationException | UnsupportedLookAndFeelException _) {
            // Fall back to the default look and feel
        }

        SwingUtilities.invokeLater(() -> createAndShow(MainView::new, SoundApp::showWindow, SoundApp::showError));
    }

    /// Creates the main view and shows it, or reports that the audio output is not available.
    ///
    /// @param factory creates the main view and starts the tone
    /// @param window  shows the main view
    /// @param error   shows an error message; without a window the application ends afterwards
    static void createAndShow(final Supplier<MainView> factory, final Consumer<MainView> window,
            final Consumer<String> error) {
        final MainView mainView;
        try {
            mainView = factory.get();
        } catch (final IllegalStateException ex) {
            error.accept(ex.getMessage());
            return;
        }
        window.accept(mainView);
    }

    /// Shows an error message and waits until it is closed.
    private static void showError(final String message) {
        JOptionPane.showMessageDialog(null, message, "Sound", JOptionPane.ERROR_MESSAGE);
    }

    /// Shows the main application window.
    private static void showWindow(final MainView mainView) {
        final var frame = new JFrame("Sound");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        AppIcons.apply(frame);

        frame.setContentPane(mainView);

        // The window closing event is delivered before EXIT_ON_CLOSE terminates the process,
        // so the audio output is released in an orderly fashion
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(final WindowEvent event) {
                mainView.close();
            }
        });

        frame.setSize(600, 500);
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }
}
