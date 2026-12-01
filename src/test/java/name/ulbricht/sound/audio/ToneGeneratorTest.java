package name.ulbricht.sound.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/// Renders blocks directly, without opening an audio output.
class ToneGeneratorTest {

    private final ToneGenerator generator = new ToneGenerator();
    private final byte[] block = new byte[ToneGenerator.BLOCK_FRAMES * ToneGenerator.BYTES_PER_FRAME];

    @Test
    void fadesInInsteadOfStartingWithAClick() {
        this.generator.renderBlock(this.block);

        final var left = new float[ToneGenerator.BLOCK_FRAMES];
        final var right = new float[ToneGenerator.BLOCK_FRAMES];
        assertEquals(ToneGenerator.BLOCK_FRAMES, this.generator.getWaveform().read(left, right));

        // The volume glides up from zero, so the first frame is practically silent
        assertTrue(Math.abs(left[0]) < 1e-4 && Math.abs(right[0]) < 1e-4);
        // and the envelope grows within the first block
        assertTrue(peak(left, 0, 32) < peak(left, ToneGenerator.BLOCK_FRAMES - 32, ToneGenerator.BLOCK_FRAMES));
    }

    @Test
    void glidesToFullyLeftWithConstantPower() {
        this.generator.setPan(-1);
        this.generator.setVolume(0.5);
        renderSeconds(1);

        final var left = new float[WaveformBuffer.getCapacity()];
        final var right = new float[WaveformBuffer.getCapacity()];
        this.generator.getWaveform().read(left, right);

        assertEquals(0.5, peak(left, 0, left.length), 1e-3);
        assertEquals(0, peak(right, 0, right.length), 1e-6);
    }

    @Test
    void writesTheDisplayedSamplesAsSixteenBitLittleEndian() {
        renderSeconds(0.1);

        final var left = new float[ToneGenerator.BLOCK_FRAMES];
        final var right = new float[ToneGenerator.BLOCK_FRAMES];
        this.generator.getWaveform().read(left, right);

        for (var frame = 0; frame < ToneGenerator.BLOCK_FRAMES; frame++) {
            final var offset = frame * ToneGenerator.BYTES_PER_FRAME;
            final var leftSample = (short) ((this.block[offset] & 0xff) | (this.block[offset + 1] << 8));
            final var rightSample = (short) ((this.block[offset + 2] & 0xff) | (this.block[offset + 3] << 8));
            assertEquals(left[frame] * Short.MAX_VALUE, leftSample, 1);
            assertEquals(right[frame] * Short.MAX_VALUE, rightSample, 1);
        }
    }

    private void renderSeconds(final double seconds) {
        final var blocks = (int) Math.ceil(seconds * ToneGenerator.SAMPLE_RATE / ToneGenerator.BLOCK_FRAMES);
        for (var count = 0; count < blocks; count++) {
            this.generator.renderBlock(this.block);
        }
    }

    private static double peak(final float[] samples, final int from, final int to) {
        var peak = 0.0;
        for (var index = from; index < to; index++) {
            peak = Math.max(peak, Math.abs(samples[index]));
        }
        return peak;
    }
}
