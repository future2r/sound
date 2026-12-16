# Sound

An example application exploring continuous, situation-dependent sound generation with Java 27,
Java Sound (`javax.sound.sampled`) and Swing.

![Sound: pitch, panning and volume above the two waveforms of the left and the right channel](docs/screenshot.png)

The idea is a sound that never stops but keeps changing with the situation - like an engine sound
that follows speed and revolutions per minute. Such a sound is not played as a fixed file. Instead
the application continuously feeds small blocks of samples to the audio system and interpolates the
controlling parameters within each block.

**Current state:** a sine tone runs from application start until the window is closed. Its pitch,
stereo position and volume are controlled with the mouse, and the window displays the samples that
are actually being sent to the audio output.

## Requirements

- JDK 27, with `JAVA_HOME` pointing to it: Maven runs on it.
- An entry for this JDK in `~/.m2/toolchains.xml`: compiling, testing, running and packaging use it.

  ```xml
  <toolchains>
      <toolchain>
          <type>jdk</type>
          <provides>
              <version>27</version>
          </provides>
          <configuration>
              <jdkHome>/path/to/jdk-27</jdkHome>
          </configuration>
      </toolchain>
  </toolchains>
  ```

Maven itself is provided by the Maven Wrapper.

## Build and run

| Command | Result |
|---|---|
| `./mvnw verify` | Compiles (warnings are errors), checks the code style with Checkstyle, runs the tests, checks the Javadoc for completeness |
| `./mvnw compile exec:exec` | Starts the application |
| `./mvnw -Ppackage package` | Runtime image (`target/image`), application folder (`target/dist/Sound`) and its ZIP |

On Windows use `mvnw.cmd` instead of `./mvnw`.

The picture at the top of this file is rendered without a window and without playing a sound:
`./mvnw test -Dtest=ReadmeScreenshotTest -Dscreenshot=docs/screenshot.png`.

## Usage

The tone starts with the application and stops when the window is closed. It is controlled by the
pointer position over the sunken area in the middle of the window, which at the same time displays
the waveforms:

| Input | Effect | Range |
| --- | --- | --- |
| Pointer up / down | Higher / lower pitch | 55 Hz to 1760 Hz, five octaves, logarithmic |
| Pointer left / right | Tone moves to the left / right channel | fully left to fully right |
| Mouse wheel | Volume | 0 % to 100 % in steps of 5 % |

The mapping is absolute: a position on the area always means the same values, so the area works like
an XY pad. Moving the pointer off the area leaves the tone at its last values, unless a mouse button
is held down: then the tone keeps following the pointer, and the nearest edge counts.

If no audio output is available, the application shows an error message and ends.

The pitch mapping is logarithmic, so equal distances change the pitch by equal intervals. Panning
uses a constant power law, which keeps the perceived loudness the same across the stereo field.

The window shows the current frequency, stereo position and volume as numbers, and the waveform of
each channel.

## Visualization

The display shows the samples that were actually written to the audio output, not a signal
recalculated from the parameters. That makes the parameter smoothing visible: move the pointer fast
and the waveform glides to its new shape instead of jumping.

* The upper curve is the left channel, the lower one the right channel, each with its own zero line.
  Panning is visible in the two amplitudes, which move in opposite directions.
* The visible window is 20 ms wide. That is about one period at 55 Hz and about 35 periods at
  1760 Hz, where the curve becomes a dense band.
* At the initial window size a pixel column covers more than one sample, so the column is drawn from
  the minimum to the maximum of the signal across it. Picking a single sample per column instead would
  undersample the signal and paint a misleading picture at high frequencies.
* The picture is **triggered**: it does not start at the newest sample but at a rising zero crossing,
  which makes the wave stand still. Without this the repaint rate and the tone would be unsynchronized
  and every picture would start at an arbitrary point of the wave, so the curve would jump across the
  area.
    * The search runs on the sum of both channels. A single channel falls silent when the tone is
      panned fully to the other side, while the sum always carries the full wave.
    * To find a crossing the display reads a full period of the lowest tone in addition to the visible
      window, so it reads about 38 ms to show 20 ms.

A still picture needs more than the trigger, because the samples do not sit at the same place relative
to the wave in every picture. Two details take care of that, and both were arrived at by measuring how
many pixels change between two renders with the pointer held still:

* Each column is scanned at evenly spaced **fractional** positions rather than at the whole samples
  falling inside it, so the scan keeps its distance to the trigger point. Whole samples made the
  picture depend on where the trigger sat between two samples.
* The signal is read with **cubic** interpolation through four samples. A straight line between two
  samples is off by about a tenth of a pixel at the highest tone, where a period covers only 27
  samples, and that error moves with the sample grid - enough to make the rounded pixel row flip.
  Cubic interpolation reduced the changing pixels at 1642 Hz from about 270 to about 28 out of 207360,
  and to zero at 311 Hz and below.

The samples travel from the audio thread to the display through `WaveformBuffer`, a ring buffer of
4096 frames per channel. The writer appends samples without any memory barrier and publishes the
whole block with a single volatile write at the end of `renderBlock`. This keeps the cost in the
render loop at one store per block instead of one per sample, and it needs no lock - blocking the
audio thread would be audible. The capacity is more than twice the window the display asks for, so
the writer catches up with a reader only if a single copy takes longer than about 47 ms. Even then
only a single picture mixes older and newer samples.

`MainView` repaints the display with a `javax.swing.Timer` every 16 ms and stops that timer when the
window closes.

## How the Sound is Generated

The audio output is `javax.sound.sampled.SourceDataLine`, which is part of `java.desktop`. The
format is 48000 Hz, 16 bit signed, two channels, little endian.

A continuously changing tone cannot be played from a file. Instead `ToneGenerator` renders the
signal in small blocks of 256 frames, about 5.3 ms each, and hands every block to the line. The line
buffers four blocks, so the output latency stays around 21 ms.

A few properties of the implementation are load-bearing:

* A dedicated daemon thread renders the blocks and blocks in `SourceDataLine.write(...)`. The audio
  hardware therefore sets the pace - the application does not need a timer.
* The render loop allocates no memory, acquires no locks and performs no I/O other than the write.
  A stall in this loop would be immediately audible as a dropout.
* Parameters are handed from the event dispatch thread to the render thread through `volatile double`
  fields. Reads and writes of a `volatile double` are atomic, so no locking is needed.
* Parameters are interpolated per sample, not per block. Applying a new value once per block would
  produce a step every 256 samples, audible as a rasping artifact. A one-pole filter with a time
  constant of 20 ms smooths the change instead.
* The oscillator phase is a field and continues across block boundaries. The tone is one continuous
  signal, not a sequence of independent buffers - the block is only a transport window.

## Releases

A release is a commit whose POM carries the version without `-SNAPSHOT`, with a tag `vX.Y.Z` on it
(numbers only, as jpackage requires). The next commit moves on to the next `-SNAPSHOT` version. The
example releases `1.0.0` from an up-to-date `main` without local changes; the quotes are needed in
PowerShell.

1. Set the release version. The property `app.version` in `pom.xml` never has the suffix `-SNAPSHOT`
   and must already be the same version; if not, set it as in step 4.

   ```
   ./mvnw versions:set "-DnewVersion=1.0.0" "-DgenerateBackupPoms=false"
   ```

2. Check the build.

   ```
   ./mvnw verify
   ```

3. Commit and tag.

   ```
   git commit -am "Release 1.0.0"
   git tag v1.0.0
   ```

4. Set the next development version, check the build again and commit.

   ```
   ./mvnw versions:set "-DnewVersion=1.0.1-SNAPSHOT" "-DgenerateBackupPoms=false"
   ./mvnw versions:set-property "-Dproperty=app.version" "-DnewVersion=1.0.1" "-DgenerateBackupPoms=false"
   ./mvnw verify
   git commit -am "Start development of 1.0.1"
   ```

5. Push the branch and the tag.

   ```
   git push origin main v1.0.0
   ```

The tag starts the workflow `.github/workflows/release.yml`. It stops if the tag, the version of the
project and `app.version` differ. Otherwise it builds and tests the application with `-Ppackage` on
Windows (x64) and Linux (x64), and publishes a GitHub release with the two ZIPs
`sound-X.Y.Z-win.zip` and `sound-X.Y.Z-linux.zip`. The ZIPs contain the application folder with its
own Java runtime; nothing needs to be installed. They are not signed.

Afterwards, complete the release notes on GitHub: the generated ones list only pull requests. If the
workflow fails because of the code or the configuration, fix it and release the next version instead
of moving the tag.

## Icons

The application icon shows a sine wave running from a loudspeaker. It is drawn with Java2D by
`tools/IconGenerator.java`, a single-file program outside the Maven sources. Run it from the project
root with JDK 27 to regenerate all icon files:

```
java tools/IconGenerator.java
```

It overwrites:

* `src/main/resources/name/ulbricht/sound/icons/app-<size>.png` - the window icons in 16, 20, 24, 32,
  40, 48, 64, 128 and 256 pixels, set on the main window by `AppIcons`
* `src/packaging/windows/sound.ico`, `src/packaging/linux/sound.png` and
  `src/packaging/macos/sound.icns` - the icons `jpackage` gives the packaged application

The generated files are committed; never edit them by hand.

## Project Structure

The project is organized as a single-module Maven project:

* `pom.xml` - Build configuration, targets Java 27, no runtime dependencies
* `src/main/java/module-info.java` - Java module `name.ulbricht.sound`
* `src/main/java/name/ulbricht/sound/` - Application code
    * `Main` - Entry point, only starts `SoundApp`
    * `SoundApp` - Application setup: sets the system look and feel, shows the main window, or an
      error message if there is no audio output, and releases the audio output when the window is closed
    * `AppIcons` - Loads the application icon in all sizes and sets it on a window
* `src/main/java/name/ulbricht/sound/audio/` - Audio synthesis and output
    * `ToneGenerator` - Owns the output line and the render thread, produces the sine tone
    * `WaveformBuffer` - Lock-free ring buffer handing the rendered samples to the display
* `src/main/java/name/ulbricht/sound/view/` - Swing views following the MVVM pattern
    * `MainView` - The content pane of the main window: the value display, the scope view and the
      hint text; also owns the repaint timer
    * `MainViewModel` - Backs `MainView`, owns the `ToneGenerator`, maps pointer positions to audio
      parameters and exposes them as bound properties over `PropertyChangeSupport`
    * `ScopeView` - Draws both waveforms and is the surface the pointer is tracked on
* `src/main/resources/name/ulbricht/sound/icons/` - The window icons, generated
* `src/test/java/name/ulbricht/sound/` - Tests of the generated icon files and of the start without an audio
  output; they need no display
* `src/test/java/name/ulbricht/sound/audio/` - Unit tests for the tone generator and the waveform
  buffer; they render blocks directly or write to a simulated line and need no audio device.
  `ToneRendering` renders blocks for the tests of both packages
* `src/test/java/name/ulbricht/sound/view/` - Unit tests for the views and the view model; they paint
  into an image and play nothing. `ReadmeScreenshotTest` renders `docs/screenshot.png` and runs only
  with `-Dscreenshot=...`
* `docs/screenshot.png` - The picture at the top of this file, generated
* `src/packaging/` - The icons for `jpackage`, generated
* `tools/IconGenerator.java` - Draws the application icon and writes all icon files

## License

[MIT License](LICENSE)
