package name.ulbricht.sound.audio;

import java.lang.reflect.Proxy;
import java.util.function.ToIntFunction;

import javax.sound.sampled.SourceDataLine;

/// Renders a tone generator without an audio output, for the tests.
public final class ToneRendering {

    private ToneRendering() {
    }

    /// Creates a tone generator that can be started but plays nothing, because it writes to a simulated line.
    ///
    /// @param line receives the name of every method called on the line and returns the number of bytes a
    ///             write accepts; the result is ignored for the other methods
    /// @return the generator, not started
    public static ToneGenerator createGenerator(final ToIntFunction<String> line) {
        return new ToneGenerator(_ -> (SourceDataLine) Proxy.newProxyInstance(ToneRendering.class.getClassLoader(),
                new Class<?>[] {SourceDataLine.class}, (_, method, _) -> line.applyAsInt(method.getName())));
    }

    /// Renders blocks of the given generator for the given time, filling its waveform buffer.
    ///
    /// @param generator the generator, not started
    /// @param seconds   the time to render
    /// @return the last block
    public static byte[] render(final ToneGenerator generator, final double seconds) {
        final var block = new byte[ToneGenerator.BLOCK_FRAMES * ToneGenerator.BYTES_PER_FRAME];
        final var blocks = (int) Math.ceil(seconds * ToneGenerator.SAMPLE_RATE / ToneGenerator.BLOCK_FRAMES);
        for (var i = 0; i < blocks; i++) {
            generator.renderBlock(block);
        }
        return block;
    }
}
