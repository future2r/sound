# Sound

An example application exploring continuous, situation-dependent sound generation with Java 27,
Java Sound (`javax.sound.sampled`) and Swing.

![Sound: pitch, panning and volume above the two waveforms of the left and the right channel](docs/screenshot.png)

The sound never stops but keeps changing with the situation, like an engine sound that follows the speed: the
application continuously renders small blocks of samples instead of playing a file.

## Requirements

JDK 27 as `JAVA_HOME` (Maven runs on it) and as a toolchain in `~/.m2/toolchains.xml` (compiling, tests, running and
packaging use it).

## Build and run

| Command | Result |
|---|---|
| `./mvnw verify` | Compiles (warnings are errors), checks the code style with Checkstyle, runs the tests, checks the Javadoc for completeness |
| `./mvnw compile exec:exec` | Starts the application |
| `./mvnw -Ppackage package` | Runtime image (`target/image`), application folder (`target/dist/Sound`) and its ZIP |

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
