package name.ulbricht.sound;

import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

import name.ulbricht.sound.view.MainView;

/// Entry point of the Sound application.
public final class SoundApplication {

    /// Launches the application.
    ///
    /// @param args the command-line arguments
    static void main(String[] args) {
        // Use the system look and feel
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (ReflectiveOperationException | UnsupportedLookAndFeelException _) {
            // Fall back to the default look and feel
        }

        SwingUtilities.invokeLater(SoundApplication::createAndShowGui);
    }

    /// Creates and shows the main application window.
    private static void createAndShowGui() {
        final var frame = new JFrame("Sound");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        final var mainView = new MainView();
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
