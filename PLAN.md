# RLCraft Terraria Music — Plan

Status: **first draft**. The open questions at the bottom aren't answered yet, and anything marked *(default)* may change.

## Goal

Play the Terraria soundtrack in RLCraft (Minecraft 1.12.2 Forge, RLCraft 2.9.3) and copy Terraria's music behaviour as closely as possible:

- **The right track for where you are and what's happening:** biome, surface vs. underground, time of day, weather, events, bosses, dungeons, towns.
- **Random re-pick when a track ends.** When a track finishes, the next one is drawn at random from that situation's playlist, and the same track may come up again (e.g. Overworld Day vs. Alternate Day). Tracks don't loop forever (Musify's behaviour), and changing the situation doesn't force a new track every time (MusicEvents' behaviour).
- **Crossfading.** The old track fades out while the new one fades in. If you go back and forth between two areas, both tracks keep playing at shifting volumes and keep their place, so there's never a gap with no music.
- **Client-side only.**

## Background research

### Existing mods

| Mod | What's useful | Why it isn't enough |
|---|---|---|
| [Musify](https://github.com/KwemberDev/BiomeMusic) | Biome, underground, boss, dungeon, Recurrent Complex, Doomlike and Roguelike support | Loops the chosen track forever. Its structure features rely on server-side generation events plus network packets, and only know about structures generated after it was installed. |
| [MusicEvents](https://github.com/Vortron-rd/MusicEvents) (MIT) | Playlists, biome tags, in-game config | Forces a new track on every change. Dropped the boss and structure features. Fades out completely before the next track starts. |
| [Music Triggers](https://www.curseforge.com/minecraft/mc-mods/music-triggers) | Lots of triggers, works with Bloodmoon and Serene Seasons | Current 7.x versions are listed as required on both client and server. Not Terraria's playback model, and crossfading on 1.12.2 isn't confirmed. |

**Key technical finding:** MusicEvents doesn't use Minecraft's sound system. It decodes audio on its own thread and writes it straight to Java's audio output (`javax.sound.sampled.SourceDataLine`). That's what makes real crossfading practical: we control the audio samples, so we can mix several tracks ourselves.

### Decision: write a new mod

The parts that matter most (the crossfading mixer, the re-pick when a track ends, the priority stack) are the engine itself. Both existing engines play one track at a time, so retrofitting either one would mean a rewrite anyway. We'll borrow ideas and small pieces of code from MusicEvents where useful (MIT licensed, with attribution).

### What RLCraft gives us to work with

- **Recurrent Complex structures** (`structures/active`):
  - Towns: `P_PlainsCity*`, `RLCraft_SmallTown`, `P_TownMeridor`, `P_IceCity`, `P_IslandCity*`, `P_JungleVillage`, `P_SeasidePort*`, `RLCraft_DesertTown`, `RLCraft_LargeUndergroundTown`, `P_Village*`
  - Dungeons and landmarks: `P_CathedralOfMadness`, `RLCraft_MegaBattleTower*`, `RLCraft_End_MegaCity_*`, `RLCraft_NetherCity_*`, `P_SkyCastle`, `P_MayanTemple*`, `P_WitchDungeon`, `PirateHideout`, …
- **Lycanites dungeons** (`config/lycanitesmobs/dungeons`):
  - `aberrantstation` is the "alien tower", built from `lycanitesmobs:aberrant*` blocks.
  - The others: `shadowlabyrinth`, `ashenmausoleum`, `demonictemple`, `lushtomb`, `desertcrypts`, `streamshrine`, plus the `vespid_hive` theme.
- **Doomlike Dungeons themes:** common, continentalShelf, dank, desert, frozen, jungle, mesa, nether, oceanic, urban, villagelike.
- **Roguelike Dungeons (Fnar edition):** themed by biome (desert, forest, grassland, ice, jungle, mesa, mountain, swamp).
- **Battle Towers:** the Golem boss.
- **Bloodmoon (lumien):** `lumien.bloodmoon.client.ClientBloodmoonHandler` reports on the client whether a blood moon is active.
- **Serene Seasons:** the current season is available on the client.
- **Biome mods:** Traverse, Defiled Lands, SRParasites (`srparasites:biome_parasite`), Ice and Fire (glacier), BetterNether, plus vanilla biomes.
- **Bosses and mini-bosses:**
  - Lycanites (Amalgalich, Asmodeus, Rahovart)
  - Ice and Fire (dragons, sea serpent, cyclops, gorgon)
  - Defiled Lands (Destroyer, Mourner)
  - Vanilla Wither and Ender Dragon
  - Battle Tower Golem
  - SRParasites
  - Not counted as bosses: Scaling Health blights, Champions, Infernal Mobs.

## Architecture

### 1. Audio engine

- One audio output thread mixes any number of **voices** (playing tracks) in software. OGG decoding uses JOrbis, which Minecraft already ships.
- Each voice has a `slot`, a `track`, a `volume`, a `target` (0 or 1) and a fade rate. Audio is streamed, never fully loaded into memory.
- Every tick the resolver names exactly one **active slot**:
  - That slot's voice moves towards volume 1. If the slot has no voice yet, one is started from its playlist.
  - Every other voice moves towards 0, and is freed only when it reaches silence.
  - Going back to a slot whose voice is still fading out picks it up again where it is, so it keeps its place (Terraria-style).
- When a voice's track ends, the next track is drawn at random from that slot's playlist (repeats allowed *(default)*). It keeps going without a fade, the way Terraria moves straight to the next song.
- Fade time is about 3 s for a full crossfade *(default)*, set in the config.
- Volume is master × music slider × config multiplier, read live every buffer so changing the sliders takes effect right away.
- Vanilla music is muted by cancelling `PlaySoundEvent` for the `MUSIC` category and stopping the `MusicTicker`. Music dips while a jukebox is playing nearby.
- Pausing: keep playing in the pause menu *(default — open question)*. Fade out when the world is left; Title Screen music on the main menu.

### 2. Game state reader (client tick, every ~10 ticks)

Builds an immutable `Context`:

| Field | Source |
|---|---|
| dimension, biome, biome tags | client world, Forge `BiomeDictionary` |
| underground / depth | blocks of cover above the player, not a fixed Y (handles mountains and RTG terrain) |
| altitude band | Y above which counts as "space" or "high wind" |
| time of day | `worldTime % 24000`, recalculated every time, so sleeping or skipping time works automatically |
| rain / thunder / snowing | `world.isRaining()`, `isThundering()`, biome temperature at the player (Serene Seasons-adjusted) < 0.15 |
| season | Serene Seasons API, if it's loaded |
| blood moon | Bloodmoon client handler (optional, loaded by reflection) |
| Lycanites mob event | Lycanites client world data (optional) |
| boss | vanilla boss bars on screen (`GuiBossOverlay`) plus a configured list of mob types within range, checking that it's fighting (for dragons) |
| structure | signature scan, see below |
| town | villagers nearby plus village blocks; in singleplayer, Recurrent Complex town locations (optional) |

All mod hooks are optional and fail quietly, so the mod still works if a mod is missing or a version changes.

### 3. Structure and cave detection (client-only)

- **Spawners:** count `TileEntityMobSpawner` in the loaded chunks near the player. That's cheap, because chunks keep a list of their tile entities, and the client knows each spawner's mob type.
- **Block signatures:** a rate-limited sampled scan, spread over several ticks, of a box around the player that counts configured blocks. Examples:
  - Lycanites themes: `lycanitesmobs:aberrant*` → aberrant, shadow / ashen / demonic / lush / desert / stream blocks
  - Gem caves: crystal/gem blocks (exact block names to be confirmed)
  - Spider caves: `minecraft:web` count + spider/cave_spider spawners
  - Doomlike / Roguelike: spawner density + mossy/stone brick mix
- **Singleplayer extra *(default: on)*:** read the integrated server's Recurrent Complex structure data to get names and bounding boxes. This works on existing worlds, unlike Musify's CSV. It switches itself off on multiplayer servers.
- Results are cached for a short time, and a structure has to stay detected a little while before it switches the music, so walking along a dungeon wall doesn't flicker between tracks.

### 4. Slot resolver (priority order, highest first)

1. **Boss** — mapped mob, else Boss 1 fallback
2. **Event** — blood moon (night only), Lycanites mob events
3. **Structure** — specific dungeon or Lycanites theme, then generic Dungeon, gem cave, spider cave
4. **Town** — Town Day / Town Night
5. **Biome**, surface or underground variant, plus snow overrides
6. **Surface weather** — rain, storm, sandstorm, high wind
7. **Default** — Day pool / Night / Underground pool (Nether and End have their own defaults)

Menu: Title Screen / Alternate Title *(default)*.

## Proposed default mapping (draft — edit freely)

| Slot | Situation | Tracks |
|---|---|---|
| day | surface, day, no other match | Overworld Day, Alternate Day |
| night | surface, night | Overworld Night |
| underground | underground, no biome match | Underground, Alternate Underground |
| rain | surface rain (not snowy/desert) | Rain; Morning Rain early in the day |
| storm | thunderstorm on surface | Storm |
| high_wind | very high altitude / mountain peaks | High Wind |
| space | sky-island height | Space Day (day) / Space (night) |
| ice / ice_ug | snowy biome or snowing / underground | Ice / Underground Ice |
| desert / desert_ug | desert & mesa / underground | Desert / Underground Desert |
| sandstorm | "rain" while in a desert | Sandstorm |
| jungle / jungle_night / jungle_ug | jungle biomes | Jungle / Jungle Night / Underground Jungle |
| ocean / ocean_night | ocean & beach | Ocean / Ocean Night |
| mushroom | mushroom island | Mushrooms |
| corruption / corruption_ug | Defiled Lands *(Q4)* | Corruption / Underground Corruption |
| crimson / crimson_ug | SRParasites biome *(Q4)* | Crimson / Underground Crimson |
| underworld | Nether | Underworld |
| end | The End | Space *(Q9)* |
| gem_cave | gem caves *(Q5)* | Underground Hallow |
| spider_cave | spider caves *(Q6)* | TBD |
| dungeon | generic dungeon | Dungeon |
| aberrant | Lycanites Aberrant Station | Martian Madness |
| lihzahrd | Lycanites Lush Tomb / Mayan temples | Lihzahrd |
| town_day / town_night | town | Town Day / Town Night |
| blood_moon | blood moon | Eerie |
| invasion_* | Lycanites mob events *(Q13)* | Goblin Army, Pirate Invasion, Pumpkin Moon, Frost Moon, Old One's Army, Eclipse, Slime Rain |
| boss | fallback | Boss 1 (Eye of Cthulhu) |
| menu | title screen | Title Screen, Alternate Title |

### Boss mapping (draft — Q8)

| Entity | Track |
|---|---|
| `defiledlands:the_destroyer` | The Destroyer |
| `defiledlands:the_mourner` | Eater of Worlds |
| Battle Towers Golem | Golem |
| `iceandfire:seaserpent` | Duke Fishron |
| `iceandfire:firedragon` | Plantera |
| `iceandfire:icedragon` | Deerclops remix |
| `iceandfire:cyclops` | Brain of Cthulhu |
| `iceandfire:gorgon` | Queen Bee |
| `lycanitesmobs:amalgalich` | Lunatic Cultist |
| `lycanitesmobs:asmodeus` | Wall of Flesh |
| `lycanitesmobs:rahovart` | Skeletron |
| `minecraft:wither` | Skeletron Prime |
| `minecraft:ender_dragon` | Moon Lord |
| anything else with a boss bar | Boss 1 |

Exact entity IDs get checked in game (`/terramusic debug`).

## Config

- `config/terramusic/terramusic.json` holds slots → track lists, the priority order, biome → slot (by biome ID or Forge tag), entity → slot, block signatures, fade times, volume and detection ranges. It reloads in game with `/terramusic reload`.
- The RLCraft defaults ship in the jar. Track files stay in the instance `music/` folder.

## Debugging tools

- F3 lines: active slot, current voices with their volumes and positions, key parts of the game state, detected structure, boss.
- `/terramusic` commands (client-side): `reload`, `debug`, `force <slot>`, `skip`, `list`.

## Development setup

- **Repo:** [`justinrissler/rlcraft-terraria-music`](https://github.com/justinrissler/rlcraft-terraria-music) (private), cloned to `C:\Users\Justin\source\repos personal\rlcraft-terraria-music`
- **Toolchain:** Forge 1.12.2 using a modern template (CleanroomMC TemplateDevEnv / RetroFuturaGradle) so it builds on a current Gradle and JDK, with Java 8 output.
- **Deploy:** a Gradle task copies the jar into the test instance `RLCraft n SIMPLE tomb n tmusic ME claude/mods` and disables the MusicEvents jar.
- **Mod ID:** `terramusic` *(Q2)*

## Phases

1. **Scaffold.** Gradle template, an empty mod that loads in the instance, deploy task.
2. **Engine.** Mixer, voices, crossfade, re-pick on track end, volume sync, muting vanilla music, menu music, F3 debug lines.
3. **Core rules.** Day/night, underground, rain/storm/snow, biome map with underground variants, Nether and End, altitude.
4. **Events and bosses.** Blood moon, Lycanites events, boss bars plus the mob map, the dragon fighting check.
5. **Structures.** Spawner and block signature scanner, Lycanites themes, gem and spider caves, generic dungeons, towns, the singleplayer Recurrent Complex reader.
6. **Config and polish.** JSON config with reload, commands, performance pass.
7. **Playtest.** Go through the scenario checklist below, then tune.

## Playtest checklist

- [ ] Day music re-picks randomly when a track ends (repeats are possible)
- [ ] Walking between forest and desert repeatedly crossfades without silence; both tracks keep their place
- [ ] Sleeping through the night switches to day music at dawn; blood moon music stops at dawn even if you sleep
- [ ] Rain starts → Rain music on the surface; underground isn't affected
- [ ] Snowfall in a cold biome → Ice; winter without snow in plains → normal Day
- [ ] Defiled Lands surface vs. cave → Corruption vs. Underground Corruption
- [ ] Entering a Lycanites Aberrant Station → Martian Madness
- [ ] Generic dungeon → Dungeon; leaving fades back to the biome track
- [ ] Gem cave → Underground Hallow
- [ ] Boss fight → mapped track; blights/champions don't trigger it
- [ ] Town → Town Day/Night
- [ ] Music volume slider changes take effect immediately
- [ ] Works on a multiplayer server that doesn't have the mod (if Q1 says it should)

## Open questions

1. What does "entirely client-side" mean: must it work on multiplayer servers that don't have the mod, or only in singleplayer? Is the singleplayer-only Recurrent Complex reader OK as an extra? *(default: works on servers; singleplayer extra on)*
2. Repo / mod name. *(default: `rlcraft-terraria-music` / `terramusic`)*
3. Day pool: just Day and Alternate Day? Add The Journey Begins or the Day remix? Any weighting? *(default: Day + Alt Day, equal)*
4. Corruption vs. Crimson: random in Defiled Lands, or Defiled = Corruption and SRParasites = Crimson? *(default: split)*
5. Gem caves: are they Quark crystal caves? If not, a block ID or coordinates would help.
6. Spider caves: which track? *(default: Eerie or plain Underground)*
7. Dragons: boss music only when awake and fighting, not while sleeping in a roost? *(default: yes)*
8. Boss mapping: approve or edit the table above.
9. Leftover tracks (Queen Slime, Empress of Light, Mechdusa, Slime Rain, Aether, Torch God, Twins, Credits, etc.): where should they go? Ideas: Aether for sky islands, Empress for the End MegaCity, Torch God for Nether cities.
10. Swamps and other biomes with no Terraria equivalent: Graveyard at night, or normal day/night? *(default: normal)*
11. Pausing: keep playing in the pause menu and inventory? *(default: keep playing)*
12. Fade speed: about 3 s, adjustable in the config? *(default: yes)*
13. Lycanites mob events → invasion music OK? *(default: yes)*
14. Remove MusicEvents and Musify from the instance once replaced, keeping their configs as backups? *(default: yes)*

## Decision log

- 2026-11-15 — Write a new mod instead of forking Musify or MusicEvents (see Background research).
