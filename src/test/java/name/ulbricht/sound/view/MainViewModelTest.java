package name.ulbricht.sound.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import name.ulbricht.sound.audio.ToneGenerator;
import name.ulbricht.sound.audio.ToneRendering;

/// Uses a tone generator that is never started, so nothing is played.
class MainViewModelTest {

    private final ToneGenerator generator = new ToneGenerator();
    private final MainViewModel viewModel = new MainViewModel(this.generator);

    @Test
    void theEdgesAreTheLimitsOfPitchAndPanning() {
        this.viewModel.setPointer(0, 0);
        assertEquals(1760, this.viewModel.getFrequency(), 1e-9);
        assertEquals(-1, this.viewModel.getPan());

        this.viewModel.setPointer(1, 1);
        assertEquals(55, this.viewModel.getFrequency(), 1e-9);
        assertEquals(1, this.viewModel.getPan());
    }

    @Test
    void equalDistancesChangeThePitchByEqualIntervals() {
        // Five octaves, so a fifth of the height is one octave
        for (var octave = 0; octave <= 5; octave++) {
            this.viewModel.setPointer(0.5, 1 - octave / 5.0);
            assertEquals(55 * Math.pow(2, octave), this.viewModel.getFrequency(), 1e-9);
        }
        assertEquals(0, this.viewModel.getPan());
    }

    @Test
    void positionsOutsideTheAreaCountAsItsEdge() {
        this.viewModel.setPointer(-0.5, -3);
        assertEquals(1760, this.viewModel.getFrequency(), 1e-9);
        assertEquals(-1, this.viewModel.getPan());

        this.viewModel.setPointer(1.5, 4);
        assertEquals(55, this.viewModel.getFrequency(), 1e-9);
        assertEquals(1, this.viewModel.getPan());
    }

    @Test
    void theVolumeChangesInStepsOfFivePercentUpToItsLimits() {
        assertEquals("30 %", this.viewModel.getVolumeText());
        this.viewModel.changeVolume(1);
        assertEquals("35 %", this.viewModel.getVolumeText());
        this.viewModel.changeVolume(-2);
        assertEquals("25 %", this.viewModel.getVolumeText());
        this.viewModel.changeVolume(100);
        assertEquals(1, this.viewModel.getVolume());
        this.viewModel.changeVolume(-100);
        assertEquals(0, this.viewModel.getVolume());
    }

    @Test
    void thePanningIsShownAsSideAndPercentage() {
        assertEquals("center", this.viewModel.getPanText());
        this.viewModel.setPointer(0, 0.5);
        assertEquals("left 100 %", this.viewModel.getPanText());
        this.viewModel.setPointer(0.75, 0.5);
        assertEquals("right 50 %", this.viewModel.getPanText());
        // Less than half a percent has no side
        this.viewModel.setPointer(0.499, 0.5);
        assertEquals("center", this.viewModel.getPanText());
    }

    @Test
    void theFrequencyIsShownWithOneDecimal() {
        // The decimal separator depends on the locale
        assertEquals("440.0 Hz", this.viewModel.getFrequencyText().replace(',', '.'));
    }

    @Test
    void listenersAreNotifiedOfChangesOnly() {
        final var changes = new ArrayList<String>();
        this.viewModel.addPropertyChangeListener(event -> changes.add(event.getPropertyName()));

        this.viewModel.setPointer(0, 0);
        this.viewModel.changeVolume(1);
        assertEquals(List.of(MainViewModel.PROPERTY_FREQUENCY, MainViewModel.PROPERTY_PAN,
                MainViewModel.PROPERTY_VOLUME), changes);

        this.viewModel.setPointer(0, 0);
        assertEquals(3, changes.size());
    }

    @Test
    void theToneFollowsTheParameters() {
        this.viewModel.setPointer(1, 0);
        this.viewModel.changeVolume(100);
        ToneRendering.render(this.generator, 1);

        final var left = new float[1200];
        final var right = new float[1200];
        assertEquals(1200, this.viewModel.readWaveform(left, right));

        var rising = 0;
        var peak = 0f;
        for (var index = 1; index < right.length; index++) {
            assertEquals(0, left[index], 1e-6);
            peak = Math.max(peak, right[index]);
            if (right[index - 1] <= 0 && right[index] > 0) {
                rising++;
            }
        }
        assertEquals(1, peak, 0.01);
        // 1200 frames are 25 ms and hold 44 periods of 1760 Hz
        assertEquals(44, rising, 1);
    }

    @Test
    void aPictureReadsAFullPeriodOfTheLowestToneMoreThanItShows() {
        assertEquals(960, this.viewModel.getDisplayFrames());
        assertTrue(this.viewModel.getSampleFrames() - this.viewModel.getDisplayFrames()
                > ToneGenerator.SAMPLE_RATE / 55);
    }
}
