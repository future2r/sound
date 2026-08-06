package name.ulbricht.sound.audio;

/// Holds the most recently rendered samples of both channels so they can be displayed.
///
/// The buffer is written by the audio thread and read by the user interface. It carries no lock,
/// because blocking the audio thread would be audible. Instead the writer appends samples without any
/// memory barrier and calls [#publish()] once per block. Only that single volatile write makes the
/// block visible to the reader, so the cost per block is one store rather than one store per sample.
///
/// The capacity is several times the window a reader asks for, so the writer cannot catch up with a
/// reader in the middle of a copy. The remaining race is benign: at worst a single frame of the
/// display mixes samples from two blocks.
public final class WaveformBuffer {

    /// Number of frames the buffer holds per channel. A power of two, so the index wraps with a mask.
    private static final int CAPACITY = 4096;

    /// Mask that wraps an index into the buffer.
    private static final int MASK = CAPACITY - 1;

    private final float[] left = new float[CAPACITY];
    private final float[] right = new float[CAPACITY];

    /// Frames written so far. Touched by the writer only, therefore not volatile.
    private long total;

    /// Frames visible to a reader.
    private volatile long published;

    /// {@return the number of frames the buffer holds per channel}
    public static int getCapacity() {
        return CAPACITY;
    }

    /// Appends one frame.
    ///
    /// Called by the audio thread for every frame. Carries no memory barrier, so the frame becomes
    /// visible to a reader only with the next call to [#publish()].
    ///
    /// @param left  the sample of the left channel
    /// @param right the sample of the right channel
    public void write(final float left, final float right) {
        final var slot = (int) this.total & MASK;
        this.left[slot] = left;
        this.right[slot] = right;
        this.total++;
    }

    /// Makes all frames written so far visible to a reader.
    ///
    /// Called by the audio thread once per block.
    public void publish() {
        this.published = this.total;
    }

    /// Copies the most recent frames into the given arrays, oldest first.
    ///
    /// @param leftOut  receives the samples of the left channel
    /// @param rightOut receives the samples of the right channel
    /// @return the number of frames copied, which is less than requested while the buffer fills up
    public int read(final float[] leftOut, final float[] rightOut) {
        final var available = this.published;
        final var count = (int) Math.min(Math.min(leftOut.length, rightOut.length), available);

        var slot = (int) (available - count) & MASK;
        for (var index = 0; index < count; index++) {
            leftOut[index] = this.left[slot];
            rightOut[index] = this.right[slot];
            slot = (slot + 1) & MASK;
        }

        return count;
    }
}
