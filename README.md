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

Every `build` and `deployToInstance` also copies the jar, and the `.ogg` files in `<instance_dir>/music`, into `share_dir` (set in `gradle.properties`), even if the game is running. `./gradlew deployToShare` does only that.

## Configuring

`config/terramusic/terramusic.json` starts out nearly empty: put only what you want to change in it, and everything else comes from the defaults (listed in full in `terramusic.defaults.json`). Files from 0.6.0-0.6.2, which copied every default, are slimmed to your changes once, with the original kept as `terramusic.json.v1-backup`. Saving it reloads it in game within a couple of seconds, and `/terramusic reload` also works. Problems such as a misspelled slot name or broken JSON are shown in chat. A broken file keeps the previous settings.

- **Merging:** maps (`slots`, `biomeGroups`, `bosses`, `mobEvents`, `lycanitesDungeons`) merge with the defaults key by key. Add or change only what you want.
- **Turning things off:** set a value to `""` to turn an entry off, or `[]` to silence a slot.
- **Structure rules add:** your `structures` rules are checked before the default rules (first match wins), so list only the ones you want. A rule with `"slot": ""` stops a name from turning music on, which is how to switch off a default rule.
- **`bossBarExcludes` replaces:** when present, it replaces the default list.
- **Reference copy:** `terramusic.defaults.json` is rewritten every launch with the current defaults.

| Section | What it holds |
|---|---|
| `general` | Crossfade time, volume, focus pause, altitude bands, boss ranges, feature switches |
| `slots` | Slot → track keys. Keys are the file name without the album prefix, track number and `.ogg`, e.g. `overworld_day`. `/terramusic slots` lists them. |
| `biomeGroups` | Biome ID or `modid:*` → `evil`, `eerie`, `hallow`, `snow`, `desert`, `jungle`, `mushroom`, `ocean`, `default`. Biomes not listed use their Forge tags. `biome-groups.txt` shows where every biome landed. |
| `bosses` | Mob ID → boss slot. `entity-ids.txt` and `/terramusic nearby` list mob IDs. |
| `bossBarExcludes` | Boss bar names that never trigger the Boss 1 fallback |
| `mobEvents`, `mobEventFallback` | Lycanites mob event → slot |
| `lycanitesDungeons` | Lycanites dungeon theme → slot |
| `structures` | Recurrent Complex structure name rules, checked in order ahead of the defaults (singleplayer) |

**Per-world memory:** remembered dungeons, and whether the intro has played, are kept on your computer in `config/terramusic/worlds/` (one file per singleplayer world or server address), so nothing is needed on a server. A world that is younger than when it was last saved, because it was deleted and recreated under the same name or the server was reset, starts fresh.

## Commands

`/terramusic force <slot>|off`, `fade [seconds]`, `skip`, `status`, `slots`, `nearby`, `reload`. F3 shows what's playing and why.

## Credits

- Build setup from [CleanroomMC/TemplateDevEnv](https://github.com/CleanroomMC/TemplateDevEnv) (MIT, see `licenses/`).
- Inspired by [Musify](https://github.com/KwemberDev/BiomeMusic) and [MusicEvents](https://github.com/Vortron-rd/MusicEvents).
