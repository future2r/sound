package name.ulbricht.sound.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.Arrays;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.RepaintManager;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import name.ulbricht.sound.audio.ToneGenerator;
import name.ulbricht.sound.audio.ToneRendering;

/// Sends events to the view without showing it, with a tone generator that plays nothing.
class MainViewTest {

    private static final int WIDTH = 201;
    private static final int HEIGHT = 101;

    private final MainViewModel viewModel = new MainViewModel(new ToneGenerator());

    @Test
    void thePointerAndTheWheelControlTheTone() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            final var view = new MainView(this.viewModel);
            final var scope = Arrays.stream(view.getComponents()).filter(ScopeView.class::isInstance)
                    .findFirst().orElseThrow();

            // Without a size there is no position to apply
            send(scope, MouseEvent.MOUSE_MOVED, 5, 5);
            assertEquals(440, this.viewModel.getFrequency());

            scope.setSize(WIDTH, HEIGHT);
            send(scope, MouseEvent.MOUSE_MOVED, 0, 0);
            assertPosition(1760, -1);
            send(scope, MouseEvent.MOUSE_DRAGGED, WIDTH - 1, HEIGHT - 1);
            assertPosition(55, 1);
            send(scope, MouseEvent.MOUSE_PRESSED, (WIDTH - 1) / 2, 0);
            assertPosition(1760, 0);

            // Away from the user is a negative rotation and raises the volume
            scope.dispatchEvent(new MouseWheelEvent(scope, MouseEvent.MOUSE_WHEEL, 0, 0, 0, 0, 0, false,
                    MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, -1));
            assertEquals("35 %", this.viewModel.getVolumeText());

            view.close();
        });
    }

    @Test
    void theLabelsShowTheCurrentValues() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            final var view = new MainView(this.viewModel);
            assertEquals(this.viewModel.getFrequencyText(), value(view, 1));
            assertEquals("center", value(view, 3));
            assertEquals("30 %", value(view, 5));

            this.viewModel.setPointer(0, 1);
            this.viewModel.changeVolume(-1);
            assertEquals(this.viewModel.getFrequencyText(), value(view, 1));
            assertEquals("left 100 %", value(view, 3));
            assertEquals("25 %", value(view, 5));

            view.close();
        });
    }

    @Test
    void closingTheViewReleasesTheAudioOutput() throws Exception {
        final var calls = new CopyOnWriteArrayList<String>();
        final var generator = ToneRendering.createGenerator(method -> {
            calls.add(method);
            return 0;
        });
        generator.start();

        SwingUtilities.invokeAndWait(() -> new MainView(new MainViewModel(generator)).close());

        assertEquals("close", calls.getLast());
    }

    @Test
    void theDisplayIsRepaintedUntilTheViewIsClosed() throws Exception {
        final var repaints = new Semaphore(0);
        SwingUtilities.invokeAndWait(() -> RepaintManager.setCurrentManager(new RepaintManager() {
            @Override
            public void addDirtyRegion(final JComponent component, final int x, final int y, final int width,
                    final int height) {
                if (component instanceof ScopeView) {
                    repaints.release();
                }
            }
        }));
        try {
            final var view = new AtomicReference<MainView>();
            SwingUtilities.invokeAndWait(() -> view.set(new MainView(this.viewModel)));
            repaints.drainPermits();
            assertTrue(repaints.tryAcquire(2, 10, TimeUnit.SECONDS));

            SwingUtilities.invokeAndWait(view.get()::close);
            repaints.drainPermits();
            assertFalse(repaints.tryAcquire(200, TimeUnit.MILLISECONDS));

            // The same for a view that is closed right after it was created
            SwingUtilities.invokeAndWait(() -> {
                new MainView(this.viewModel).close();
                repaints.drainPermits();
            });
            assertFalse(repaints.tryAcquire(200, TimeUnit.MILLISECONDS));
        } finally {
            SwingUtilities.invokeAndWait(() -> RepaintManager.setCurrentManager(null));
        }
    }

    private void assertPosition(final double frequency, final double pan) {
        assertEquals(frequency, this.viewModel.getFrequency(), 1e-9);
        assertEquals(pan, this.viewModel.getPan(), 1e-9);
    }

    private static void send(final Component target, final int id, final int x, final int y) {
        target.dispatchEvent(new MouseEvent(target, id, 0, 0, x, y, 0, false));
    }

    /// Returns the text at the given place of the value panel, which is the first component of the view.
    private static String value(final MainView view, final int index) {
        return ((JLabel) ((JPanel) view.getComponent(0)).getComponent(index)).getText();
    }
}
