# Terra Music (rlcraft-terraria-music)

A client-side Forge 1.12.2 mod that plays the Terraria soundtrack in RLCraft and copies Terraria's music behaviour: tracks chosen by situation, random re-picks when a track ends, and real crossfades.

See [PLAN.md](PLAN.md) for the design, the track mapping, and the decisions made so far.

## Building

Requirements: **JDK 25+** to run Gradle, because RetroFuturaGradle 2.x is compiled for Java 25. The build downloads a Java 8 toolchain for compiling, plus Minecraft and Forge, on first run.

On this machine, Temurin 25 is unzipped (not installed) in `C:\Users\Justin\.jdks`:

```bash
export JAVA_HOME="/c/Users/Justin/.jdks/jdk-25.0.5+8"
./gradlew build
```

The mod jar is written to `build/libs/terramusic-<version>.jar`.

## Deploying to the test instance

```bash
./gradlew deployToInstance
```

This builds the mod and copies the jar into `<instance_dir>/mods`, replacing any older `terramusic-*.jar`. Set `instance_dir` in `gradle.properties`, or override it with `-Pinstance_dir=...`.

Music files are read from `<instance>/music/`.

## Credits

- Build setup from [CleanroomMC/TemplateDevEnv](https://github.com/CleanroomMC/TemplateDevEnv) (MIT, see `licenses/`).
- Inspired by [Musify](https://github.com/KwemberDev/BiomeMusic) and [MusicEvents](https://github.com/Vortron-rd/MusicEvents).
