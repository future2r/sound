package name.ulbricht.sound.view;

import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import name.ulbricht.sound.audio.ToneGenerator;
import name.ulbricht.sound.audio.ToneRendering;

/// Renders the picture at the top of `README.md` without opening a window or playing a sound:
/// `mvnw test -Dtest=ReadmeScreenshotTest -Dscreenshot=docs/screenshot.png`.
///
/// The tone generator is never started; its blocks are rendered directly, which fills the waveform
/// the scope view shows.
@EnabledIfSystemProperty(named = "screenshot", matches = ".+")
class ReadmeScreenshotTest {

    /// Size of the content of the window the application opens.
    private static final int WIDTH = 584;
    private static final int HEIGHT = 461;

    /// Pointer position on the scope, as fractions of its width and height: a bit to the left
    /// (louder on the left channel) and a bit above the middle (a few hundred Hertz).
    private static final double POINTER_X = 0.3;
    private static final double POINTER_Y = 0.55;

    @Test
    void renderReadmeScreenshot() throws Exception {
        final var file = Path.of(System.getProperty("screenshot")).toAbsolutePath();
        Files.createDirectories(file.getParent());
        // The values are formatted with the default locale; keep the picture the same on every system
        final var defaultLocale = Locale.getDefault();
        Locale.setDefault(Locale.US);
        try {
            final var view = new AtomicReference<MainView>();
            SwingUtilities.invokeAndWait(() -> view.set(createView()));
            // The view fills its labels in a task it queues on the event dispatch thread; this task
            // runs after it
            final var image = new AtomicReference<BufferedImage>();
            SwingUtilities.invokeAndWait(() -> {
                image.set(paint(view.get()));
                view.get().close();
            });
            ImageIO.write(image.get(), "png", file.toFile());
        } finally {
            Locale.setDefault(defaultLocale);
        }
    }

    private static MainView createView() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (ReflectiveOperationException | UnsupportedLookAndFeelException _) {
            // keep the default look and feel, as the application does
        }
        final var generator = new ToneGenerator();
        final var viewModel = new MainViewModel(generator);
        viewModel.setPointer(POINTER_X, POINTER_Y);
        // Long enough for frequency, panning and volume to reach their targets
        ToneRendering.render(generator, 1);
        final var view = new MainView(viewModel);
        view.setSize(WIDTH, HEIGHT);
        layout(view);
        return view;
    }

    private static BufferedImage paint(final MainView view) {
        final var image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        final var g = image.createGraphics();
        try {
            view.paint(g);
        } finally {
            g.dispose();
        }
        return image;
    }

    /// Lays out the component tree without a window.
    private static void layout(final Component component) {
        component.doLayout();
        if (component instanceof Container container) {
            for (final var child : container.getComponents()) {
                layout(child);
            }
        }
    }
}
