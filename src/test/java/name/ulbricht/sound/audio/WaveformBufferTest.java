package name.ulbricht.sound.audio;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class WaveformBufferTest {

    @Test
    void framesBecomeVisibleOnlyWhenPublished() {
        final var buffer = new WaveformBuffer();
        buffer.write(1, -1);
        buffer.write(2, -2);

        final var left = new float[4];
        final var right = new float[4];
        assertEquals(0, buffer.read(left, right));

        buffer.publish();
        assertEquals(2, buffer.read(left, right));
        assertArrayEquals(new float[] {1, 2, 0, 0}, left);
        assertArrayEquals(new float[] {-1, -2, 0, 0}, right);
    }

    @Test
    void readReturnsTheNewestFramesOldestFirstAcrossTheWrap() {
        final var buffer = new WaveformBuffer();
        final var total = WaveformBuffer.getCapacity() + 10;
        for (var index = 0; index < total; index++) {
            buffer.write(index, -index);
        }
        buffer.publish();

        final var left = new float[3];
        final var right = new float[3];
        assertEquals(3, buffer.read(left, right));
        assertArrayEquals(new float[] {total - 3, total - 2, total - 1}, left);
        assertArrayEquals(new float[] {3 - total, 2 - total, 1 - total}, right);
    }
}
