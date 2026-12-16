package name.ulbricht.sound.view;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import name.ulbricht.sound.audio.ToneGenerator;
import name.ulbricht.sound.audio.ToneRendering;

/// Paints the view into an image, with a tone generator that is never started.
class ScopeViewTest {

    private static final int WIDTH = 400;
    private static final int HEIGHT = 300;

    private final ToneGenerator generator = new ToneGenerator();
    private final MainViewModel viewModel = new MainViewModel(this.generator);
    private final ScopeView view = new ScopeView(this.viewModel);

    @Test
    void thePictureOfASteadyToneStandsStill() {
        // The middle and the bottom edge (55 Hz, the longest search for a place to start at), centered and
        // panned to each side
        for (final var vertical : new double[] {0.5, 1}) {
            for (final var horizontal : new double[] {0, 0.5, 1}) {
                this.viewModel.setPointer(horizontal, vertical);
                ToneRendering.render(this.generator, 1);
                final var expected = pixels();
                for (var picture = 0; picture < 10; picture++) {
                    ToneRendering.render(this.generator, 0.016);
                    assertArrayEquals(expected, pixels(), "pointer at " + horizontal + ", " + vertical);
                }
            }
        }
    }

    @Test
    void theAmplitudesShowThePanning() {
        this.viewModel.changeVolume(100);
        this.viewModel.setPointer(0, 0.5);
        ToneRendering.render(this.generator, 1);
        final var pixels = pixels();

        // The left curve uses its half of the area, the right one is a flat line,
        // which antialiasing may spread over two rows
        assertTrue(leftRows(pixels) > HEIGHT / 2 - 20);
        final var flat = rightRows(pixels);
        assertTrue(flat == 1 || flat == 2, "rows: " + flat);
    }

    @Test
    void nothingIsDrawnBeforeTheFirstBlock() {
        final var pixels = pixels();
        assertEquals(0, leftRows(pixels));
        assertEquals(0, rightRows(pixels));
    }

    @Test
    void theFirstBlocksAreDrawnAlthoughTheyDoNotFillTheDisplay() {
        ToneRendering.render(this.generator, 0.005);
        final var pixels = pixels();
        assertTrue(leftRows(pixels) > 0);
        assertTrue(rightRows(pixels) > 0);
    }

    @Test
    void anAreaTooSmallForTheCurvesStaysEmpty() {
        ToneRendering.render(this.generator, 1);
        this.view.setSize(10, 10);
        final var pixels = pixels();
        assertEquals(0, leftRows(pixels));
        assertEquals(0, rightRows(pixels));
    }

    /// Paints the view, in its default size unless the test has set another one.
    private int[] pixels() {
        if (this.view.getWidth() == 0) {
            this.view.setSize(WIDTH, HEIGHT);
        }
        final var image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        final var g = image.createGraphics();
        try {
            this.view.paint(g);
        } finally {
            g.dispose();
        }
        return image.getRGB(0, 0, WIDTH, HEIGHT, null, 0, WIDTH);
    }

    /// Counts the pixel rows containing the curve of the left channel, which is blue.
    private static int leftRows(final int[] pixels) {
        return rows(pixels, color -> color.getBlue() - color.getRed() > 40);
    }

    /// Counts the pixel rows containing the curve of the right channel, which is orange.
    private static int rightRows(final int[] pixels) {
        return rows(pixels, color -> color.getRed() - color.getBlue() > 40);
    }

    /// Counts the pixel rows containing a matching color. Antialiasing blends the curves with the gray
    /// background, so the exact color of a curve does not appear.
    private static int rows(final int[] pixels, final Predicate<Color> matcher) {
        return (int) IntStream.range(0, HEIGHT)
                .filter(y -> Arrays.stream(pixels, y * WIDTH, (y + 1) * WIDTH).mapToObj(Color::new).anyMatch(matcher))
                .count();
    }
}
