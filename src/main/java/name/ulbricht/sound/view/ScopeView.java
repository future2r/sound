package name.ulbricht.sound.view;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;

import javax.swing.BorderFactory;
import javax.swing.JPanel;

/// Draws the rendered samples of both channels.
///
/// This component doubles as the surface the pointer is tracked on. The curves are painted by the
/// component itself rather than by nested components on purpose: Swing delivers a mouse event to the
/// innermost component only, so an embedded panel would make the pointer control dead in its area.
///
/// @serial exclude
@SuppressWarnings("serial") // Swing components of this application are never serialized
public final class ScopeView extends JPanel {

    /// Gap between the two curves.
    private static final int GAP = 8;

    /// Smallest area that is still worth painting.
    private static final int MIN_AREA_SIZE = 16;

    private static final Color LEFT_COLOR = new Color(0x1F, 0x77, 0xB4);
    private static final Color RIGHT_COLOR = new Color(0xD9, 0x69, 0x1A);
    private static final Color GRID_COLOR = new Color(0x00, 0x00, 0x00, 0x30);
    private static final Color LABEL_COLOR = new Color(0x00, 0x00, 0x00, 0x80);

    private final MainViewModel viewModel;

    private final float[] left;
    private final float[] right;
    private final int displayFrames;

    /// Creates a new scope view.
    ///
    /// @param viewModel the view model to read the samples from
    public ScopeView(final MainViewModel viewModel) {
        this.viewModel = viewModel;

        this.displayFrames = viewModel.getDisplayFrames();

        final var sampleFrames = viewModel.getSampleFrames();
        this.left = new float[sampleFrames];
        this.right = new float[sampleFrames];

        setBorder(BorderFactory.createLoweredSoftBevelBorder());
    }

    @Override
    protected void paintComponent(final Graphics g) {
        super.paintComponent(g);

        final var insets = getInsets();
        final var width = getWidth() - insets.left - insets.right;
        final var height = getHeight() - insets.top - insets.bottom;
        if (width < MIN_AREA_SIZE || height < MIN_AREA_SIZE) {
            return;
        }

        final var count = this.viewModel.readWaveform(this.left, this.right);
        final var start = findTrigger(count);

        final var g2 = (Graphics2D) g.create(insets.left, insets.top, width, height);
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

            final var curveHeight = (height - GAP) / 2;
            drawWaveform(g2, new Rectangle(0, 0, width, curveHeight), this.left, count, start, LEFT_COLOR, "L");
            drawWaveform(g2, new Rectangle(0, curveHeight + GAP, width, curveHeight), this.right, count, start,
                    RIGHT_COLOR, "R");
        } finally {
            g2.dispose();
        }
    }

    /// Finds the position the display starts drawing at.
    ///
    /// Without this the picture would be unusable: the repaint rate is not synchronized with the tone,
    /// so every picture would start at an arbitrary point of the wave and the curve would jump across
    /// the area. Starting at a rising zero crossing instead makes the wave stand still.
    ///
    /// The search runs on the sum of both channels, because a single channel falls silent when the
    /// tone is panned fully to the other side, while the sum always carries the full wave.
    ///
    /// The crossing is refined between the two samples enclosing it. Rounding to whole samples would
    /// leave the picture trembling by up to one sample, which is close to one pixel.
    ///
    /// @param count the number of valid samples
    /// @return the position to start drawing at, or 0 if there is no crossing to start from
    private double findTrigger(final int count) {
        final var last = count - this.displayFrames - 1;

        var previous = this.left[0] + this.right[0];
        for (var index = 0; index < last; index++) {
            final var current = this.left[index + 1] + this.right[index + 1];
            if (previous <= 0 && current > 0) {
                return index + (double) -previous / (current - previous);
            }
            previous = current;
        }

        return 0;
    }

    /// Draws the samples of one channel into the given area.
    ///
    /// Unless the window is very wide, a pixel column covers more than one sample, so the column shows
    /// the minimum and the maximum of the signal across it. Picking a single sample per column instead
    /// would undersample the signal and paint a misleading picture at high frequencies.
    ///
    /// The column is scanned at evenly spaced fractional positions rather than at the whole samples
    /// falling inside it. Whole samples would make the picture depend on where the start position sits
    /// between two samples, which changes from picture to picture and leaves the curve trembling by
    /// about a pixel. The fractional positions keep their distance to the start, so as long as the
    /// start is a fixed point of the wave the picture is identical every time. The positions are
    /// spaced closer than one sample, so no extreme of the signal is skipped.
    ///
    /// @param g2      the graphics to draw on
    /// @param area    the area to draw in
    /// @param samples the samples of the channel
    /// @param count   the number of valid samples
    /// @param start   the position to start drawing at
    /// @param color   the color of the curve
    /// @param label   the label naming the channel
    private void drawWaveform(final Graphics2D g2, final Rectangle area, final float[] samples, final int count,
            final double start, final Color color, final String label) {
        final var center = area.y + area.height / 2f;
        final var scale = area.height / 2f;

        drawCenterLineAndLabel(g2, area, Math.round(center), label);

        if (count <= 1) {
            return;
        }

        final var samplesPerColumn = (double) this.displayFrames / area.width;
        final var scanSteps = Math.max((int) Math.ceil(samplesPerColumn) + 1, 2);

        g2.setColor(color);
        for (var column = 0; column < area.width; column++) {
            final var from = start + column * samplesPerColumn;

            var min = Float.MAX_VALUE;
            var max = -Float.MAX_VALUE;
            for (var scanStep = 0; scanStep <= scanSteps; scanStep++) {
                final var value = interpolate(samples, count, from + samplesPerColumn * scanStep / scanSteps);
                min = Math.min(min, value);
                max = Math.max(max, value);
            }

            final var x = area.x + column;
            g2.drawLine(x, Math.round(center - max * scale), x, Math.round(center - min * scale));
        }
    }

    /// Draws what is visible in the area of a channel even without a signal.
    private static void drawCenterLineAndLabel(final Graphics2D g2, final Rectangle area, final int centerRow,
            final String label) {
        g2.setColor(GRID_COLOR);
        g2.drawLine(area.x, centerRow, area.x + area.width - 1, centerRow);

        g2.setColor(LABEL_COLOR);
        g2.drawString(label, area.x + 4, area.y + g2.getFontMetrics().getAscent());
    }

    /// Reads the signal at a fractional position.
    ///
    /// Interpolates with a cubic curve (Catmull-Rom spline) through four samples. A straight line
    /// between two samples would be off by about a tenth of a pixel at the highest tone, where a period
    /// covers only 27 samples. That error changes with the position of the sample grid and would
    /// therefore make the rounded pixel row flip back and forth between pictures. The cubic error is
    /// about 30 times smaller, so this rarely happens.
    ///
    /// @param samples  the samples of the channel
    /// @param count    the number of valid samples
    /// @param position the position to read at, not negative
    /// @return the interpolated sample
    private static float interpolate(final float[] samples, final int count, final double position) {
        final var index = (int) position;
        if (index >= count - 1) {
            return samples[count - 1];
        }

        final var previous = samples[Math.max(index - 1, 0)];
        final var start = samples[index];
        final var end = samples[index + 1];
        final var next = samples[Math.min(index + 2, count - 1)];

        final var fraction = (float) (position - index);
        return start + 0.5f * fraction * (end - previous + fraction * (2 * previous - 5 * start + 4 * end - next
                + fraction * (3 * (start - end) + next - previous)));
    }
}
