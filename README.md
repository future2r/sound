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
stereo position and volume are controlled with the mouse.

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
pointer position over the sunken area in the middle of the window:

| Input | Effect | Range |
| --- | --- | --- |
| Pointer up / down | Higher / lower pitch | 55 Hz to 1760 Hz, five octaves, logarithmic |
| Pointer left / right | Tone moves to the left / right channel | fully left to fully right |
| Mouse wheel | Volume | 0 % to 100 % in steps of 5 % |

The mapping is absolute: a position on the area always means the same values, so the area works like
an XY pad. Moving the pointer off the area leaves the tone at its last values.

The pitch mapping is logarithmic, so equal distances change the pitch by equal intervals. Panning
uses a constant power law, which keeps the perceived loudness the same across the stereo field.

The window shows the current frequency, stereo position and volume.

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
* `src/main/java/name/ulbricht/sound/view/` - Swing views following the MVVM pattern
    * `MainView` - The content pane of the main window: the value display, the control surface the
      pointer is tracked on, and the hint text
    * `MainViewModel` - Backs `MainView`, owns the `ToneGenerator`, maps pointer positions to audio
      parameters and exposes them as bound properties over `PropertyChangeSupport`

The build produces the application JAR in `target/lib` and copies the runtime dependencies next to
it, so the application can be started from the module path.

Not present yet, but this is where it would go:

* `src/main/resources/name/ulbricht/sound/image/` - Application icons (PNG)
* `src/main/resources/name/ulbricht/sound/i18n/` - Localization (currently the UI texts are
  hard-coded in `MainView`, the application is English only)
* `src/test/java/` - Unit tests (JUnit); requires adding the JUnit dependency to `pom.xml`

## Project Setup

These steps document how the project was created from scratch.

The project was modeled on the template project https://github.com/future2r/macchiato, reduced to a
single Maven module and without localization, icons and tests.

The Maven Wrapper was taken over from that project, so no local Maven installation is needed.
To bootstrap it from scratch instead, download Apache Maven from https://maven.apache.org and run:

    $env:JAVA_HOME = "C:/Program Files/Microsoft/jdk-25.0.4.7-hotspot"
    ./apache-maven-3.9.14/bin/mvn wrapper:wrapper

After this, you can delete Maven and use `mvnw` to run it.
If you start Maven commands from within VS Code, make sure the setting `maven.terminal.useJavaHome`
is set in the workspace. If you run Maven from plain terminal, make sure `JAVA_HOME` is permanently
set.
