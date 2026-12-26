# Sound

An example application exploring continuous, situation-dependent sound generation with Java 27,
Java Sound (`javax.sound.sampled`) and Swing.

![Sound: pitch, panning and volume above the two waveforms of the left and the right channel](docs/screenshot.png)

The idea is a sound that never stops but keeps changing with the situation - like an engine sound
that follows speed and revolutions per minute. Such a sound is not played as a fixed file. Instead
the application continuously feeds small blocks of samples to the audio system and interpolates the
controlling parameters within each block.

A sine tone runs from application start until the window is closed. Its pitch,
stereo position and volume are controlled with the mouse, and the window displays the samples that
are actually being sent to the audio output.

## Requirements

JDK 27 as `JAVA_HOME` (Maven runs on it) and as a toolchain in `~/.m2/toolchains.xml` (compiling, tests, running and
packaging use it).

## Build and run

| Command | Result |
|---|---|
| `./mvnw verify` | Compiles (warnings are errors), checks the code style with Checkstyle, runs the tests, checks the Javadoc for completeness |
| `./mvnw compile exec:exec` | Starts the application |
| `./mvnw -Ppackage package` | Runtime image (`target/image`), application folder (`target/dist/Sound`) and its ZIP |

## Visualization

The display shows the samples that were actually written to the audio output, not a signal recalculated from the
parameters. That makes the parameter smoothing visible.

* A pixel column covers more than one sample, so it is drawn from the minimum to the maximum of the signal across it.
  A single sample per column would undersample the signal at high frequencies.
* The picture is **triggered** at a rising zero crossing; otherwise the curve would jump with every repaint. The search
  runs on the sum of both channels, because a single channel falls silent when the tone is panned to the other side. It
  needs a full period of the lowest tone in addition to the visible 20 ms.
* Each column is scanned at evenly spaced **fractional** positions with **cubic** interpolation, so the scan keeps its
  distance to the trigger. Whole samples or linear interpolation make a still picture flicker, because the sample grid
  moves relative to the wave.

The samples travel from the audio thread to the display through `WaveformBuffer`, a ring buffer. The writer appends
samples without any memory barrier and publishes the block with a single volatile write. That costs one store per block
and needs no lock, which would be audible. The capacity is more than twice the window the display asks for; if a reader
is overtaken nevertheless, only a single picture mixes older and newer samples.

## How the Sound is Generated

The audio output is `javax.sound.sampled.SourceDataLine`, which is part of `java.desktop`. The
format is 48000 Hz, 16 bit signed, two channels, little endian.

`ToneGenerator` renders the signal in small blocks of 256 frames, about 5.3 ms each, and hands every block to the line. The line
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
* The pitch mapping is logarithmic, so equal distances change the pitch by equal intervals. Panning uses a constant
  power law, which keeps the perceived loudness the same across the stereo field.

## Releases

A release is a commit whose POM carries the version without `-SNAPSHOT`, with a tag `vX.Y.Z` on it (numbers only, as
jpackage requires). The property `app.version` never has the suffix and must already be the release version. To release
`1.0.0` from an up-to-date `main` without local changes (the quotes are for PowerShell):

```
./mvnw versions:set "-DnewVersion=1.0.0" "-DgenerateBackupPoms=false"
./mvnw verify
git commit -am "Release 1.0.0"
git tag v1.0.0
./mvnw versions:set "-DnewVersion=1.0.1-SNAPSHOT" "-DgenerateBackupPoms=false"
./mvnw versions:set-property "-Dproperty=app.version" "-DnewVersion=1.0.1" "-DgenerateBackupPoms=false"
./mvnw verify
git commit -am "Start development of 1.0.1"
git push origin main v1.0.0
```

The tag starts `release.yml`, which stops if the tag, the project version and `app.version` differ. It builds, tests
and publishes a GitHub release with unsigned ZIPs for Windows and Linux (x64). Afterwards, complete the release notes on
GitHub: the generated ones list only pull requests. If the workflow fails because of the code, fix it and release the
next version instead of moving the tag.

## License

[MIT License](LICENSE)
