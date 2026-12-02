package name.ulbricht.sound.audio;

/// Renders a tone generator without an audio output, for tests in other packages.
public final class ToneRendering {

    private ToneRendering() {
    }

    /// Renders blocks of the given generator for the given time, filling its waveform buffer.
    ///
    /// @param generator the generator, not started
    /// @param seconds   the time to render
    public static void render(final ToneGenerator generator, final double seconds) {
        final var block = new byte[ToneGenerator.BLOCK_FRAMES * ToneGenerator.BYTES_PER_FRAME];
        final var blocks = (int) Math.ceil(seconds * ToneGenerator.SAMPLE_RATE / ToneGenerator.BLOCK_FRAMES);
        for (var i = 0; i < blocks; i++) {
            generator.renderBlock(block);
        }
    }
}
