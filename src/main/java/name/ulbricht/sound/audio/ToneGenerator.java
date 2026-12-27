package name.ulbricht.sound.audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

/// Generates a continuous sine tone and writes it to the system audio output.
///
/// The tone never stops once [#start()] has been called. It is rendered in small blocks by a
/// dedicated thread that blocks in [SourceDataLine#write(byte[], int, int)], so the audio hardware
/// determines the timing. The render loop neither allocates memory nor acquires locks nor performs
/// any I/O other than writing to the line, because a stalled render loop is immediately audible as a
/// dropout.
///
/// Frequency, panning and volume can be changed at any time from any thread. The new value is not
/// applied instantly but approached with a short glide, so that a jumping parameter does not produce
/// an audible step.
public final class ToneGenerator implements AutoCloseable {

    /// Samples per second and channel.
    public static final float SAMPLE_RATE = 48000f;

    /// Bits per sample.
    private static final int SAMPLE_SIZE_IN_BITS = 16;

    /// Number of channels, two for stereo.
    private static final int CHANNELS = 2;

    /// Bytes occupied by one frame, which holds one sample per channel.
    static final int BYTES_PER_FRAME = CHANNELS * SAMPLE_SIZE_IN_BITS / 8;

    /// Frames rendered per block. At 48 kHz this is about 5.3 ms of audio.
    static final int BLOCK_FRAMES = 256;

    /// Number of blocks the line buffers, which defines the output latency.
    private static final int LINE_BLOCKS = 4;

    /// Time in seconds a parameter needs to cover about 63 percent of the way to its target value.
    private static final double SMOOTHING_TIME = 0.020;

    /// Fraction of the remaining distance a parameter covers per frame.
    private static final double SMOOTHING_COEFFICIENT = 1 - Math.exp(-1 / (SMOOTHING_TIME * SAMPLE_RATE));

    /// Largest amplitude of a signed 16 bit sample.
    private static final double SAMPLE_SCALE = Short.MAX_VALUE;

    /// The audio format used for the output line.
    private static final AudioFormat FORMAT = new AudioFormat(SAMPLE_RATE, SAMPLE_SIZE_IN_BITS, CHANNELS, true, false);

    // Target values, written by the caller and read by the render thread
    private volatile double targetFrequency = 440;
    private volatile double targetPan;
    private volatile double targetVolume = 0.3;

    // Current values, touched by the render thread only.
    // The volume starts at zero, so the tone fades in instead of starting with a click.
    private double currentFrequency = this.targetFrequency;
    private double currentPan = this.targetPan;
    private double currentVolume;
    private double phase;

    private final WaveformBuffer waveform = new WaveformBuffer();

    private final LineSource lineSource;

    private volatile boolean running;

    private SourceDataLine line;
    private Thread thread;

    /// Creates a tone generator for the system audio output. It plays nothing until [#start()] is called.
    public ToneGenerator() {
        this(AudioSystem::getSourceDataLine);
    }

    /// Creates a tone generator for the given audio output; used by tests that must not play anything.
    ///
    /// @param lineSource provides the line to write to
    ToneGenerator(final LineSource lineSource) {
        this.lineSource = lineSource;
    }

    /// {@return the buffer holding the most recently rendered samples}
    public WaveformBuffer getWaveform() {
        return this.waveform;
    }

    /// Opens the audio output and starts rendering the tone.
    ///
    /// @throws IllegalStateException if the audio output is not available
    public void start() {
        if (this.running) {
            return;
        }

        try {
            this.line = this.lineSource.getLine(FORMAT);
            this.line.open(FORMAT, LINE_BLOCKS * BLOCK_FRAMES * BYTES_PER_FRAME);
        } catch (final LineUnavailableException | IllegalArgumentException ex) {
            // Without any audio device there is no matching line, which is an IllegalArgumentException
            throw new IllegalStateException("Audio output is not available", ex);
        }
        this.line.start();

        this.running = true;

        this.thread = new Thread(this::render, "audio");
        this.thread.setDaemon(true);
        this.thread.setPriority(Thread.MAX_PRIORITY);
        this.thread.start();
    }

    /// Stops rendering and releases the audio output.
    @Override
    public void close() {
        if (!this.running) {
            return;
        }

        this.running = false;

        try {
            this.thread.join();
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }

        // Let the buffered audio finish instead of discarding it
        this.line.drain();
        this.line.stop();
        this.line.close();
    }

    /// Sets the frequency the tone glides to.
    ///
    /// @param frequency the frequency in Hertz
    public void setFrequency(final double frequency) {
        this.targetFrequency = frequency;
    }

    /// Sets the stereo position the tone glides to.
    ///
    /// @param pan the position from -1 for fully left over 0 for centered to 1 for fully right
    public void setPan(final double pan) {
        this.targetPan = pan;
    }

    /// Sets the volume the tone glides to.
    ///
    /// @param volume the volume from 0 for silence to 1 for full scale
    public void setVolume(final double volume) {
        this.targetVolume = volume;
    }

    /// Renders block after block until [#close()] is called or the line fails.
    ///
    /// A failed line no longer blocks but accepts less than a whole block. The loop ends
    /// then, because without that timing it would occupy a processor core.
    ///
    /// Runs on the audio thread. Everything this loop needs is allocated up front.
    private void render() {
        final var block = new byte[BLOCK_FRAMES * BYTES_PER_FRAME];

        var written = block.length;
        while (this.running && written == block.length) {
            renderBlock(block);
            written = this.line.write(block, 0, block.length);
        }
    }

    /// Renders one block of audio into the given buffer.
    ///
    /// The parameters are interpolated per frame rather than per block, otherwise a parameter change
    /// would be a step every 256 samples and audible as a rasping artifact. The oscillator phase is
    /// a field and therefore continues across block boundaries, which makes the tone one continuous
    /// signal rather than a sequence of independent buffers.
    ///
    /// @param block the buffer to fill
    void renderBlock(final byte[] block) {
        var index = 0;

        for (var frame = 0; frame < BLOCK_FRAMES; frame++) {
            glideParameters();
            advancePhase();

            final var sample = Math.sin(this.phase) * this.currentVolume;

            // Constant power panning, so that the loudness stays the same across the stereo field
            final var angle = (this.currentPan + 1) / 2 * Math.PI / 2;
            final var leftValue = sample * Math.cos(angle);
            final var rightValue = sample * Math.sin(angle);

            this.waveform.write((float) leftValue, (float) rightValue);

            final var left = (short) (leftValue * SAMPLE_SCALE);
            final var right = (short) (rightValue * SAMPLE_SCALE);

            block[index++] = (byte) left;
            block[index++] = (byte) (left >> 8);
            block[index++] = (byte) right;
            block[index++] = (byte) (right >> 8);
        }

        // One barrier per block makes the whole block visible to the display at once
        this.waveform.publish();
    }

    /// Moves the current parameters one frame closer to their target values.
    private void glideParameters() {
        this.currentFrequency += (this.targetFrequency - this.currentFrequency) * SMOOTHING_COEFFICIENT;
        this.currentPan += (this.targetPan - this.currentPan) * SMOOTHING_COEFFICIENT;
        this.currentVolume += (this.targetVolume - this.currentVolume) * SMOOTHING_COEFFICIENT;
    }

    /// Advances the oscillator by one frame, keeping the phase within one turn.
    private void advancePhase() {
        this.phase += 2 * Math.PI * this.currentFrequency / SAMPLE_RATE;
        if (this.phase >= 2 * Math.PI) {
            this.phase -= 2 * Math.PI;
        }
    }

    /// Provides the line the tone is written to.
    @FunctionalInterface
    interface LineSource {

        /// Returns a line that is not open yet.
        ///
        /// @param format the audio format the line has to support
        /// @return the line
        /// @throws LineUnavailableException if the line is in use by another application
        SourceDataLine getLine(AudioFormat format) throws LineUnavailableException;
    }
}
