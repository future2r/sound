package name.ulbricht.sound.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;

import javax.sound.sampled.LineUnavailableException;

import org.junit.jupiter.api.Test;

/// Renders blocks directly or writes them to a simulated line, so no audio output is opened.
class ToneGeneratorTest {

    private static final int BLOCK_BYTES = ToneGenerator.BLOCK_FRAMES * ToneGenerator.BYTES_PER_FRAME;

    private final ToneGenerator generator = new ToneGenerator();

    @Test
    void fadesInInsteadOfStartingWithAClick() {
        this.generator.renderBlock(new byte[BLOCK_BYTES]);

        final var left = new float[ToneGenerator.BLOCK_FRAMES];
        final var right = new float[ToneGenerator.BLOCK_FRAMES];
        assertEquals(ToneGenerator.BLOCK_FRAMES, this.generator.getWaveform().read(left, right));

        // The volume glides up from zero, so the first frame is practically silent
        assertTrue(Math.abs(left[0]) < 1e-4 && Math.abs(right[0]) < 1e-4);
        // and the envelope grows within the first block
        assertTrue(peak(left, 0, 32) < peak(left, ToneGenerator.BLOCK_FRAMES - 32, ToneGenerator.BLOCK_FRAMES));
    }

    @Test
    void panningKeepsThePowerConstant() {
        this.generator.setVolume(0.5);

        assertPeaks(-1, 0.5, 0);
        assertPeaks(0, 0.5 * Math.sqrt(0.5), 0.5 * Math.sqrt(0.5));
        assertPeaks(0.5, 0.5 * Math.sin(Math.PI / 8), 0.5 * Math.cos(Math.PI / 8));
        assertPeaks(1, 0, 0.5);
    }

    @Test
    void writesTheDisplayedSamplesAsSixteenBitLittleEndian() {
        final var block = ToneRendering.render(this.generator, 0.1);

        final var left = new float[ToneGenerator.BLOCK_FRAMES];
        final var right = new float[ToneGenerator.BLOCK_FRAMES];
        this.generator.getWaveform().read(left, right);

        for (var frame = 0; frame < ToneGenerator.BLOCK_FRAMES; frame++) {
            final var offset = frame * ToneGenerator.BYTES_PER_FRAME;
            final var leftSample = (short) ((block[offset] & 0xff) | (block[offset + 1] << 8));
            final var rightSample = (short) ((block[offset + 2] & 0xff) | (block[offset + 3] << 8));
            assertEquals(left[frame] * Short.MAX_VALUE, leftSample, 1);
            assertEquals(right[frame] * Short.MAX_VALUE, rightSample, 1);
        }
    }

    @Test
    void theToneIsOneContinuousSineAcrossBlocks() {
        this.generator.setFrequency(1000);
        this.generator.setPan(-1);
        this.generator.setVolume(1);
        ToneRendering.render(this.generator, 1);

        final var left = new float[WaveformBuffer.getCapacity()];
        this.generator.getWaveform().read(left, new float[left.length]);

        // Every sample of a sine of constant frequency follows from its two predecessors, also where a new
        // block begins
        final var factor = 2 * Math.cos(2 * Math.PI * 1000 / ToneGenerator.SAMPLE_RATE);
        for (var index = 2; index < left.length; index++) {
            assertEquals(factor * left[index - 1] - left[index - 2], left[index], 1e-4, "frame " + index);
        }
    }

    @Test
    void jumpingParametersDoNotProduceAStep() {
        this.generator.setFrequency(55);
        this.generator.setPan(-1);
        this.generator.setVolume(1);
        ToneRendering.render(this.generator, 1);

        this.generator.setFrequency(1760);
        this.generator.setPan(1);
        this.generator.setVolume(0.5);
        ToneRendering.render(this.generator, 0.06);

        final var left = new float[WaveformBuffer.getCapacity()];
        final var right = new float[WaveformBuffer.getCapacity()];
        this.generator.getWaveform().read(left, right);

        // A full-scale sine of 1760 Hz changes by at most this much from one frame to the next
        final var steepest = 2 * Math.PI * 1760 / ToneGenerator.SAMPLE_RATE;
        for (var index = 1; index < left.length; index++) {
            assertEquals(left[index - 1], left[index], steepest, "left frame " + index);
            assertEquals(right[index - 1], right[index], steepest, "right frame " + index);
        }
    }

    @Test
    void aJumpingFrequencyIsApproachedWithAGlide() {
        this.generator.setFrequency(55);
        this.generator.setPan(-1);
        this.generator.setVolume(1);
        ToneRendering.render(this.generator, 1);

        this.generator.setFrequency(1760);
        this.generator.renderBlock(new byte[BLOCK_BYTES]);

        final var left = new float[ToneGenerator.BLOCK_FRAMES];
        this.generator.getWaveform().read(left, new float[left.length]);
        var steepest = 0.0;
        for (var index = 1; index < left.length; index++) {
            steepest = Math.max(steepest, Math.abs(left[index] - left[index - 1]));
        }

        // The steepest step of a full-scale sine tells its frequency: after one block it has left 55 Hz but
        // is still far from 1760 Hz
        final var frequency = steepest * ToneGenerator.SAMPLE_RATE / (2 * Math.PI);
        assertTrue(frequency > 110 && frequency < 880, "frequency: " + frequency);
    }

    @Test
    void startFailsWithTheDocumentedExceptionIfNoLineIsAvailable() {
        for (final var cause : List.of(new LineUnavailableException(), new IllegalArgumentException())) {
            final var unavailable = new ToneGenerator(_ -> {
                if (cause instanceof LineUnavailableException inUse) {
                    throw inUse;
                }
                throw new IllegalArgumentException(cause);
            });
            final var exception = assertThrows(IllegalStateException.class, unavailable::start);
            assertInstanceOf(cause.getClass(), exception.getCause());
            // Closing after a failed start does nothing
            unavailable.close();
        }
    }

    @Test
    void writesBlocksUntilItIsClosedAndReleasesTheLine() throws InterruptedException {
        final var calls = new CopyOnWriteArrayList<String>();
        final var severalBlocks = new CountDownLatch(3);
        final var playing = ToneRendering.createGenerator(method -> {
            calls.add(method);
            if ("write".equals(method)) {
                severalBlocks.countDown();
                // Keeps the render loop from filling the memory with recorded calls
                LockSupport.parkNanos(1_000_000);
            }
            return BLOCK_BYTES;
        });

        playing.start();
        // A second start keeps the line that is already playing
        playing.start();
        assertTrue(severalBlocks.await(10, TimeUnit.SECONDS));
        playing.close();
        playing.close();

        assertEquals(List.of("open", "start", "write", "drain", "stop", "close"), calls.stream().distinct().toList());
        assertEquals(1, calls.stream().filter("open"::equals).count());
        assertEquals(1, calls.stream().filter("close"::equals).count());
        assertEquals("close", calls.getLast());
    }

    @Test
    void stopsRenderingWhenTheLineFails() throws InterruptedException {
        final var calls = new CopyOnWriteArrayList<String>();
        final var firstBlock = new CountDownLatch(1);
        final var writer = new AtomicReference<Thread>();
        final var failing = ToneRendering.createGenerator(method -> {
            calls.add(method);
            if ("write".equals(method)) {
                writer.set(Thread.currentThread());
                firstBlock.countDown();
            }
            return 0;
        });

        failing.start();
        try {
            assertTrue(firstBlock.await(10, TimeUnit.SECONDS));
            assertTrue(writer.get().join(Duration.ofSeconds(10)), "the render thread keeps running");
            assertFalse(calls.contains("close"));
        } finally {
            failing.close();
        }

        assertEquals(1, calls.stream().filter("write"::equals).count());
        assertEquals("close", calls.getLast());
    }

    /// Pans the tone and checks the amplitudes of both channels once the glide is over.
    private void assertPeaks(final double pan, final double expectedLeft, final double expectedRight) {
        this.generator.setPan(pan);
        ToneRendering.render(this.generator, 1);

        final var left = new float[WaveformBuffer.getCapacity()];
        final var right = new float[WaveformBuffer.getCapacity()];
        this.generator.getWaveform().read(left, right);

        assertEquals(expectedLeft, peak(left, 0, left.length), 1e-3, "left at " + pan);
        assertEquals(expectedRight, peak(right, 0, right.length), 1e-3, "right at " + pan);
    }

    private static double peak(final float[] samples, final int from, final int to) {
        var peak = 0.0;
        for (var index = from; index < to; index++) {
            peak = Math.max(peak, Math.abs(samples[index]));
        }
        return peak;
    }
}
