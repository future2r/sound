package name.ulbricht.sound.view;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;

import name.ulbricht.sound.audio.ToneGenerator;
import name.ulbricht.sound.audio.WaveformBuffer;

/// Implements the model for the main view.
///
/// Owns the [ToneGenerator] and translates pointer positions into audio parameters.
public final class MainViewModel {

    /// Property name for the frequency.
    public static final String PROPERTY_FREQUENCY = "frequency";
    /// Property name for the stereo position.
    public static final String PROPERTY_PAN = "pan";
    /// Property name for the volume.
    public static final String PROPERTY_VOLUME = "volume";

    /// Lowest frequency in Hertz, reached at the bottom edge.
    private static final double MIN_FREQUENCY = 55;

    /// Highest frequency in Hertz, reached at the top edge.
    private static final double MAX_FREQUENCY = 1760;

    /// Volume change per notch of the mouse wheel.
    private static final double VOLUME_STEP = 0.05;

    /// Time in seconds the waveform display covers.
    private static final double WINDOW_TIME = 0.020;

    private final PropertyChangeSupport propertyChangeSupport = new PropertyChangeSupport(this);

    private final ToneGenerator toneGenerator;

    private double frequency = 440;
    private double pan;
    private double volume = 0.3;

    /// Creates a new instance of the main view model and starts the tone.
    public MainViewModel() {
        this(new ToneGenerator());
        this.toneGenerator.start();
    }

    /// Creates a view model for the given tone generator without starting it, so that nothing is
    /// played; used to render the view off-screen.
    ///
    /// @param toneGenerator the tone generator to control
    MainViewModel(final ToneGenerator toneGenerator) {
        this.toneGenerator = toneGenerator;
        this.toneGenerator.setFrequency(this.frequency);
        this.toneGenerator.setPan(this.pan);
        this.toneGenerator.setVolume(this.volume);
    }

    /// Stops the tone and releases the audio output.
    public void close() {
        this.toneGenerator.close();
    }

    /// Adds a property change listener.
    ///
    /// @param listener the listener to add
    public void addPropertyChangeListener(final PropertyChangeListener listener) {
        this.propertyChangeSupport.addPropertyChangeListener(listener);
    }

    /// Removes a property change listener.
    ///
    /// @param listener the listener to remove
    public void removePropertyChangeListener(final PropertyChangeListener listener) {
        this.propertyChangeSupport.removePropertyChangeListener(listener);
    }

    /// Applies a pointer position to frequency and stereo position.
    ///
    /// Both ratios follow the screen geometry, so a vertical ratio of 0 is the top edge and yields
    /// the highest frequency.
    ///
    /// @param horizontalRatio the horizontal position from 0 for the left edge to 1 for the right edge
    /// @param verticalRatio   the vertical position from 0 for the top edge to 1 for the bottom edge
    public void setPointer(final double horizontalRatio, final double verticalRatio) {
        setFrequency(toFrequency(Math.clamp(verticalRatio, 0, 1)));
        setPan(Math.clamp(horizontalRatio, 0, 1) * 2 - 1);
    }

    /// Changes the volume by the given number of steps.
    ///
    /// @param steps the number of steps, positive to increase the volume
    public void changeVolume(final int steps) {
        setVolume(Math.clamp(this.volume + steps * VOLUME_STEP, 0, 1));
    }

    /// {@return the frequency in Hertz}
    public double getFrequency() {
        return this.frequency;
    }

    /// {@return the stereo position from -1 for fully left to 1 for fully right}
    public double getPan() {
        return this.pan;
    }

    /// {@return the volume from 0 for silence to 1 for full scale}
    public double getVolume() {
        return this.volume;
    }

    /// {@return the number of frames the waveform display covers}
    public int getDisplayFrames() {
        return (int) Math.min(Math.round(WINDOW_TIME * ToneGenerator.SAMPLE_RATE), WaveformBuffer.getCapacity());
    }

    /// {@return the number of frames to read for one picture}
    ///
    /// Larger than [#getDisplayFrames()], because the display has to look back a full period of the
    /// lowest tone to find the point it starts drawing at.
    public int getSampleFrames() {
        // One extra frame, so a full period is always enclosed by two samples that can be compared
        final var lookBack = (int) Math.ceil(ToneGenerator.SAMPLE_RATE / MIN_FREQUENCY) + 1;
        return Math.min(getDisplayFrames() + lookBack, WaveformBuffer.getCapacity());
    }

    /// Copies the most recently rendered samples into the given arrays, oldest first.
    ///
    /// @param left  receives the samples of the left channel
    /// @param right receives the samples of the right channel
    /// @return the number of frames copied
    public int readWaveform(final float[] left, final float[] right) {
        return this.toneGenerator.getWaveform().read(left, right);
    }

    /// {@return the frequency as a text for display}
    public String getFrequencyText() {
        return "%.1f Hz".formatted(this.frequency);
    }

    /// {@return the stereo position as a text for display}
    public String getPanText() {
        final var percent = (int) Math.round(Math.abs(this.pan) * 100);
        if (percent == 0) {
            return "center";
        }
        return "%s %d %%".formatted(this.pan < 0 ? "left" : "right", percent);
    }

    /// {@return the volume as a text for display}
    public String getVolumeText() {
        return "%d %%".formatted(Math.round(this.volume * 100));
    }

    /// Sets the frequency and passes it on to the tone generator.
    ///
    /// @param frequency the frequency in Hertz
    private void setFrequency(final double frequency) {
        final var oldValue = this.frequency;
        this.frequency = frequency;
        this.toneGenerator.setFrequency(frequency);
        this.propertyChangeSupport.firePropertyChange(PROPERTY_FREQUENCY, oldValue, frequency);
    }

    /// Sets the stereo position and passes it on to the tone generator.
    ///
    /// @param pan the position from -1 for fully left to 1 for fully right
    private void setPan(final double pan) {
        final var oldValue = this.pan;
        this.pan = pan;
        this.toneGenerator.setPan(pan);
        this.propertyChangeSupport.firePropertyChange(PROPERTY_PAN, oldValue, pan);
    }

    /// Sets the volume and passes it on to the tone generator.
    ///
    /// @param volume the volume from 0 for silence to 1 for full scale
    private void setVolume(final double volume) {
        final var oldValue = this.volume;
        this.volume = volume;
        this.toneGenerator.setVolume(volume);
        this.propertyChangeSupport.firePropertyChange(PROPERTY_VOLUME, oldValue, volume);
    }

    /// Maps a vertical ratio to a frequency.
    ///
    /// The mapping is logarithmic, so that equal distances change the pitch by equal intervals.
    ///
    /// @param verticalRatio the vertical position from 0 for the top edge to 1 for the bottom edge
    /// @return the frequency in Hertz
    private static double toFrequency(final double verticalRatio) {
        return MIN_FREQUENCY * Math.pow(MAX_FREQUENCY / MIN_FREQUENCY, 1 - verticalRatio);
    }
}
