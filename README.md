# Sound on Java Platform

## Introduction

This is an example application exploring continuous, situation-dependent sound generation:

* Java Platform
* Swing GUI Framework

The idea is a sound that never stops but keeps changing with the situation - like an engine sound
that follows speed and revolutions per minute. Such a sound is not played as a fixed file. Instead
the application continuously feeds small blocks of samples to the audio system and interpolates the
controlling parameters within each block.

**Current state:** a sine tone runs from application start until the window is closed. Its pitch,
stereo position and volume are controlled with the mouse, and the window displays the samples that
are actually being sent to the audio output.

## Prerequisites

Install VS Code:

    winget install --id Microsoft.VisualStudioCode

Install VS Code extensions:

    code --install-extension vscjava.vscode-java-pack
    code --install-extension redhat.vscode-xml

Install Java Development Kit (JDK):

    winget install --id Microsoft.OpenJDK.25

## Workspace

Open the workspace in VS Code:

    File > Open Workspace from File... > Sound.code-workspace

This workspace contains editor settings, Maven configuration and extension recommendations.

Configure JDK in your user settings:

    "java.jdt.ls.java.home": "C:/Program Files/Microsoft/jdk-25.0.4.7-hotspot",
    "java.home": "C:/Program Files/Microsoft/jdk-25.0.4.7-hotspot",
    "java.configuration.runtimes": [
        {
            "name": "JavaSE-25",
            "path": "C:/Program Files/Microsoft/jdk-25.0.4.7-hotspot"
        }
    ]

One debug launch configuration is available (F5):

* **Sound** - Starts the application

## Build and Run

Build the project:

    ./mvnw clean package

Run the application from VS Code using the launch configuration (F5).

Alternatively, run it from the command line (requires `JAVA_HOME` to be set and a prior build):

    java --module-path target/lib --module name.ulbricht.sound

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
an XY pad. Moving the pointer off the area leaves the tone at its last values.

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
* A pixel column covers more than one sample, so the column is drawn from the minimum to the maximum
  of the signal across it. Picking a single sample per column instead would undersample the signal and
  paint a misleading picture at high frequencies.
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
  samples is off by about a tenth of a pixel at the highest tone, where a period covers only 29
  samples, and that error moves with the sample grid - enough to make the rounded pixel row flip.
  Cubic interpolation reduced the changing pixels at 1642 Hz from about 270 to about 28 out of 207360,
  and to zero at 311 Hz and below.

The samples travel from the audio thread to the display through `WaveformBuffer`, a ring buffer of
4096 frames per channel. The writer appends samples without any memory barrier and publishes the
whole block with a single volatile write at the end of `renderBlock`. This keeps the cost in the
render loop at one store per block instead of one per sample, and it needs no lock - blocking the
audio thread would be audible. The capacity is several times the window a reader asks for, so the
writer cannot catch up with a reader in the middle of a copy.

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

## Project Structure

The project is organized as a single-module Maven project:

* `pom.xml` - Build configuration, targets Java 25, no third-party dependencies
* `src/main/java/module-info.java` - Java module `name.ulbricht.sound`
* `src/main/java/name/ulbricht/sound/` - Application code
    * `SoundApplication` - Entry point, sets the system look and feel, shows the main window and
      releases the audio output when the window is closed
* `src/main/java/name/ulbricht/sound/audio/` - Audio synthesis and output
    * `ToneGenerator` - Owns the output line and the render thread, produces the sine tone
    * `WaveformBuffer` - Lock-free ring buffer handing the rendered samples to the display
* `src/main/java/name/ulbricht/sound/view/` - Swing views following the MVVM pattern
    * `MainView` - The content pane of the main window: the value display, the scope view and the
      hint text; also owns the repaint timer
    * `MainViewModel` - Backs `MainView`, owns the `ToneGenerator`, maps pointer positions to audio
      parameters and exposes them as bound properties over `PropertyChangeSupport`
    * `ScopeView` - Draws both waveforms and is the surface the pointer is tracked on

The build produces the application JAR in `target/lib` and copies the runtime dependencies next to
it, so the application can be started from the module path.

