# RLCraft Terraria Music — Plan

Status: **draft 2**. The first round of questions is answered (see Decisions).

## Goal

Play the Terraria soundtrack in RLCraft (Minecraft 1.12.2 Forge, RLCraft 2.9.3) and copy Terraria's music behaviour as closely as possible:

- **The right track for where you are and what's happening:** biome, surface vs. underground, time of day, weather, events, bosses, dungeons, towns.
- **Random re-pick when a track ends.** When a track finishes, the next one is drawn at random from that situation's playlist, and the same track may come up again (e.g. Overworld Day vs. Alternate Day). Tracks don't loop forever (Musify's behaviour), and changing the situation doesn't force a new track every time (MusicEvents' behaviour).
- **Crossfading.** The old track fades out while the new one fades in. If you go back and forth between two areas, both tracks keep playing at shifting volumes and keep their place, so there's never a gap with no music.
- **Client-side only.** It works on multiplayer servers that don't have the mod, using only what the client can see. In singleplayer it also reads extra data from the built-in server.

### What's lost on a server that doesn't have the mod

- **Named structures.** Recurrent Complex names and boundaries aren't available, so towns and named dungeons fall back to guesses (villagers, spawners, block patterns).
- **Vanilla village data.** Town detection relies on villagers and village-style blocks nearby.
- **Exact mob aggro.** The dragon "is it fighting me" check uses other clues: it's awake, close, and you've hit it or it's hit you.
- **Nothing for the core features.** Biome, time, weather, season, blood moon, Lycanites events and boss bars work as normal, as long as the server runs the same RLCraft mods.

An optional server add-on could fill these gaps later. It isn't planned.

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
- When a voice's track ends, the next track is drawn at random from that slot's playlist, and repeats are allowed. It keeps going without a fade, the way Terraria moves straight to the next song.
- Fade time defaults to 6 s for a full crossfade, raised from 3 s because 3 s switched faster than Terraria in testing. Try other values in game with `/terramusic fade <seconds>`.
- Volume is master × music slider × config multiplier, read live every buffer so changing the sliders takes effect right away.
- Vanilla music is muted by cancelling `PlaySoundEvent` for the `MUSIC` category and stopping the `MusicTicker`. Music dips while a jukebox is playing nearby.
- **Pausing and focus:**
  - Keep playing in the inventory and every other menu, including the Esc pause menu.
  - Pause (quick fade) when the game window is minimized or loses focus (`Display.isActive()`), and resume when it comes back.
  - Fallback if the focus check turns out unreliable: pause only on the Esc menu.
- Fade out when you leave the world. Title Screen music plays on the main menu.

### 2. Game state reader (client tick, every ~10 ticks)

Builds an immutable `Context`:

| Field | Source |
|---|---|
| dimension, biome, biome tags | client world, Forge `BiomeDictionary` |
| underground | sunlight + overhead cover + depth below the surrounding ground, never elevation alone. Underground = sky light ≤ 4 **and** ≥ 4 opaque solid blocks overhead (leaves, glass and water don't count) **and** ≥ 2 blocks below the median natural ground level 20 blocks out in 8 directions (trunks, leaves and plants skipped). Leaves when sky light ≥ 8, cover ≤ 2, or 2+ blocks above that ground, and a change has to hold ~1 s. So a moated village below sea level (open sky), the ocean floor (water isn't cover), houses (thin roof), treehouses and floating towers (above the ground around them) stay on surface music. Caves inside mountains still count. Cave mouths on slopes may switch a little later. |
| altitude band | surface Y ≥ 112 (high hills and peaks; 124 before 0.6.7) → High Wind by day (Night at night, from 0.6.9); Y ≥ 192 → Space Day / Space. (Floating-island detection for Aether was removed in 0.6.7.) |
| time of day | `worldTime % 24000`, recalculated every time, so sleeping or skipping time works automatically |
| rain / thunder / snowing | rain/thunder strength, plus whether precipitation falls in this biome and the temperature at the player (both through Serene Seasons' own helpers when it's installed, so winter snow matches what's on screen). Below 0.15 = snow. |
| season | Serene Seasons API, if it's loaded |
| blood moon | Bloodmoon client handler (optional, loaded by reflection) |
| Lycanites mob event | Lycanites client world data (optional) |
| boss | a configured list of mob types you're fighting or about to fight (see Boss mapping), plus vanilla boss bars on screen (`GuiBossOverlay`) as a fallback |
| structure | signature scan, see below |
| town | villagers nearby plus village blocks; in singleplayer, Recurrent Complex town locations (optional) |

All mod hooks are optional and fail quietly, so the mod still works if a mod is missing or a version changes.

### 3. Structure and cave detection (client-only)

Built in 0.5.0. A scan runs about once a second:

- **Spawners:** `TileEntityMobSpawner` from the loaded tile entities within 24 blocks across and 12 up/down, with each spawner's mob read from its data (spider / cave spider spawners counted separately).
- **Block sample:** every other block on each axis in a box 16 out and 10 up/down (about 3,000 checks). Counts:
  - Lycanites dungeon blocks by theme (`<theme>stone*`, `<theme>crystal`)
  - `quark:crystal`
  - Quark cobbedstone and permafrost (`quark:biome_cobblestone` variants 2 and 1)
  - Nether bricks
  - purpur / end stone bricks
  - mossy cobblestone / stone bricks
- **Villagers** within 32 blocks, including mod villagers that extend vanilla's.
- **What each match plays** (first match wins; counts are sampled blocks, about 1 in 8; 0.5.1 thresholds):
  1. Inside a Lycanites dungeon (theme blocks ≥ 8 and a themed floor/ceiling around you) → Aberrant: Martian Madness; Lush: Lihzahrd; Shadow (Labyrinth) / Ashen (Mausoleum): Eerie; other themes: Dungeon
  2. End city blocks ≥ 12 in the End → End MegaCity (Empress of Light)
  3. Nether bricks ≥ 16 in the Nether → Nether City (Lihzahrd)
  4. 3+ non-spider spawners, or 2+ with lots of dungeon blocks (or 3+ of any kind with lots of dungeon blocks) → Dungeon. The little one-spawner cobblestone rooms don't count.
  5. Quark crystals ≥ 4 → gem cave (Underground Hallow)
  6. Underground with cobbedstone ≥ 8 (~60 blocks) → spider cave (Underground Jungle). Only Quark's spider nests generate cobbedstone (30% of their floor and walls), and unlike cobwebs it stays when the player clears a path.
  7. Underground with permafrost ≥ 32 and an icy (permafrost / packed ice) floor or ceiling around you, ≥ 3 of 10 → Underground Ice. Quark's permafrost caves are only blocks, under any cold biome, so plain taiga has them too.
  8. 2+ villagers → Town Day / Town Night
- **Singleplayer extra:** Recurrent Complex's own record of generated structures (name and bounding box) is read on the built-in server's thread. Names map by pattern (`StructureNames`): towns, Nether City, End MegaCity, Mayan temples → Lihzahrd, dungeons, towers, temples, cathedrals and spawner rooms. Loot rooms, decorations and trees are ignored. It works on existing worlds, and switches itself off on multiplayer servers.
- **No flicker:** a new structure has to be seen 2 scans in a row, and the current one is kept until it's been missing for 3 scans.
- **Remembered dungeons:** dungeon-like areas are kept for the session, per dimension, so breaking the spawners doesn't end the music while the dungeon's blocks are still around. They're forgotten when you leave the world.

### 4. Slot resolver (priority order, highest first)

0. **End credits** screen → Journey's End – Credits. **Just joined**: Title Screen keeps playing for ~2 s until the world's age arrives.
1. **Boss**: a mapped mob you're fighting, else the Boss 1 fallback
1b. **Intro**: first time in a brand-new world (under 2 minutes old) → The Journey Begins, once per world. It ends with the track, or when a boss takes over.
2. **Event** (overworld surface): Lycanites mob events, then the blood moon (night only)
3. **Structure** (any dimension): Nether City / End MegaCity / Lycanites theme, then Dungeon, then gem cave / spider cave / permafrost cave
4. **Town**: Town Day / Town Night
5. **Dimension defaults**: Nether → Underworld, End → Graveyard
6. **Biome**: surface or underground variant, plus snow overrides, space height → Space
7. **Surface weather**: rain, storm, sandstorm, then high wind
8. **Default**: Day pool / Night / Underground pool

Menu: Title Screen / Alternate Title.

## Default mapping

| Slot | Situation | Tracks |
|---|---|---|
| day | surface, day, no other match | Overworld Day, Alternate Day |
| night | surface, night | Overworld Night |
| underground | underground, no biome match | Underground, Alternate Underground |
| rain | surface rain (not snowy/desert) | Rain; Morning Rain early in the day |
| storm | thunderstorm on surface | Storm |
| high_wind | very high altitude / mountain peaks, daytime only | High Wind |
| space_day / space | Y ≥ 192 (day / night) | Space Day / Space |
| ice / ice_ug | snowy biome or snowing / underground, or in a Quark permafrost cave under any biome | Ice / Underground Ice |
| desert / desert_ug | desert & mesa / underground | Desert / Underground Desert |
| sandstorm | "rain" while in a desert | Sandstorm |
| jungle / jungle_night / jungle_ug | jungle biomes | Jungle / Jungle Night / Underground Jungle |
| ocean / ocean_night | ocean & beach | Ocean / Ocean Night |
| mushroom | mushroom island | Mushrooms |
| evil / evil_ug | Defiled Lands **and** SRParasites biome | random mix: Corruption + Crimson / Underground Corruption + Underground Crimson |
| underworld | Nether | Underworld |
| nether_city | RLCraft Nether City structures | Lihzahrd (changed from The Torch God after testing) |
| eerie | Nether ground on the overworld surface (ruined Nether portals, the netherrack crater: ≥ 16 sampled netherrack/magma/nether grass, not in towns); Spooky House, Cult Island, Defiled cult, witch towers / dungeons, swamp huts; Lycanites Shadow Labyrinth & Ashen Mausoleum | Eerie |
| end | The End (default) | Graveyard |
| end_megacity | RLCraft End MegaCity structures | Empress of Light |
| gem_cave | Quark crystal caves | Underground Hallow |
| spider_cave | Quark spider nest (cobbedstone) underground | Underground Jungle |
| swamp & other unmatched biomes | — | normal day / night |
| dungeon | generic dungeon | Dungeon |
| aberrant | Lycanites Aberrant Station | Martian Madness |
| lihzahrd | Lycanites Lush Tomb / Mayan temples | Lihzahrd |
| town_day / town_night | town | Town Day / Town Night |
| blood_moon | blood moon | Eerie |
| invasion_* | Lycanites mob events, mapped by theme (see below) | Goblin Army, Pirate Invasion, Pumpkin Moon, Frost Moon, Old One's Army, Eclipse, Slime Rain, Martian Madness |
| boss | fallback | Boss 1 (Eye of Cthulhu) |
| menu | title screen | Title Screen, Alternate Title |
| intro | first time in a brand-new world, once | The Journey Begins |
| credits | End credits screen | Journey's End – Credits |
| hallow / hallow_ug | `hallow` biome group (default: Flower Forest, `minecraft:mutated_forest`) | The Hallow / Underground Hallow |

### Boss mapping

**Every boss only counts while you're fighting it or about to** (0.4.2): you swung at it in the last 30 s (Forge's client-side attack event), it's taking damage within 32 blocks, you've reached it (within 20 blocks across and 8 up/down, with line of sight, so a golem several floors up doesn't count), or (dragons) it's breathing fire within 64 blocks while it can see you. The fight then continues while the boss can still see you within 96 blocks, which covers ranged fights and backing off to heal. It ends 30 s after the boss loses sight of you, or past 128 blocks. Sleeping dragons never count. Boss bars of mapped bosses you aren't fighting are ignored by the fallback. Tamed mobs and Ice and Fire's dead dragon bodies never count. Blights, Champions and Infernal Mobs never count, since they don't use vanilla boss bars. Lycanites rare variants (e.g. Lunar Grue) and altar summons (e.g. Phosphorescent Chupacabra) do show boss bars, so they get the Boss 1 fallback (`Settings.bossBarFallback`, with a name-exclude list). A mob is matched to a bar by name, and only if it could own one (0.6.6): a Lycanites creature must be a boss or a rare variant (both synced to the client), and other mobs need the exact bar name unless they report themselves as bosses (`isNonBoss()` false). Boss music plays anywhere, underground included. `/terramusic nearby` lists mob IDs within 48 blocks for adding more bosses.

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
| `srparasites:sim_dragone` (Assimilated Ender Dragon) *(proposed)* | Mechdusa |
| `iceandfire:myrmex_queen` *(proposed)* | Queen Slime |
| more extra bosses found later | The Twins (unassigned) |
| anything else with a boss bar | Boss 1 |

Exact entity IDs get checked in game (`/terramusic debug`).

### Lycanites event mapping

Events play on the overworld surface only, like Terraria's invasions, and take priority over the blood moon. Per-player variants (`_spawner`, `_landspawner`, …) use their base event. Altar boss summons are left to boss detection.

| Track | Events |
|---|---|
| Goblin Army | marchofthegorgomites, primalfury, raptorrampage, reptileruckus, rootriot, saltytree, boulderdash, bladeflurry, and any unknown event |
| Pirate Invasion | seastorm, sharknado, tsunami, windstorm |
| Pumpkin Moon | halloween |
| Frost Moon | rudolph, satanclaws, wintersgrasp, subzero |
| Old One's Army | shadowgames, hellsfury, cinderfall, eruption, roasting, dragonsroar |
| Eclipse | blackplague, theswarm, wingedvenom, arachnophobia |
| Slime Rain | poopparty, bamstorm |
| Martian Madness | aberrant_assimilation |

## Config

Built in 0.6.0. See the README's Configuring section for the full layout.

- **The file:** `config/terramusic/terramusic.json` has the sections `general` (tuning numbers and feature switches), `slots`, `biomeGroups` (biome ID or `modid:*`), `bosses`, `bossBarExcludes`, `mobEvents` + `mobEventFallback`, `lycanitesDungeons` and `structures`.
- **First launch:** writes a nearly empty file (readme and version). Only your changes go in it, so new defaults keep arriving with updates. `terramusic.defaults.json` is rewritten every launch as a reference.
- **Upgrading old files:** 0.6.0-0.6.2 copied every default into the file (version 1), which pinned the lists. On load, a version 1 file is slimmed to what differs from the defaults (older default lists count as defaults) and the original is kept as `terramusic.json.v1-backup`.
- **Merging:** maps merge with the defaults key by key, so updates can add entries without overwriting your edits. `""` / `[]` turns an entry off. The user's `structures` rules go ahead of the default rules (0.6.5; a rule with `"slot": ""` switches a default off), and `bossBarExcludes` replaces the default list.
- **Per-world memory** (0.6.5): remembered dungeon zones (up to 1024) and whether the intro played are saved client-side in `config/terramusic/worlds/<sp_folder or mp_address>.json`. A world younger than its saved age (recreated, or a server reset) starts fresh.
- **Live reload:** saving the file reloads it in game within ~2 s, and `/terramusic reload` also works. Problems (unknown slot, group or theme names, broken JSON) are shown in chat and the log, and a broken file keeps the previous settings.
- **Not in the config:** the priority order and detection thresholds stay in code. They're tuned rules rather than preferences.
- **Track files** stay in the instance `music/` folder.

## Debugging tools

- F3 lines: active slot, current voices with their volumes and positions, key parts of the game state, detected structure, boss.
- `/terramusic` commands (client-side): `reload`, `debug`, `force <slot>`, `skip`, `list`.

## Development setup

- **Repo:** [`justinrissler/rlcraft-terraria-music`](https://github.com/justinrissler/rlcraft-terraria-music) (private), cloned to `C:\Users\Justin\source\repos personal\rlcraft-terraria-music`
- **Toolchain:** Forge 1.12.2 on CleanroomMC TemplateDevEnv (RetroFuturaGradle 2.0.3, Gradle 9.7). Gradle runs on **JDK 25** (Temurin, unzipped to `C:\Users\Justin\.jdks`) and compiles Java 8 bytecode with an auto-downloaded Java 8 toolchain.
- **Deploy:** a Gradle task copies the jar into the test instance `RLCraft n SIMPLE tomb n tmusic ME claude/mods`. Once the new mod covers everything, rename `MusicEvents-1.0.0.jar` to `.disabled` and keep `musicevents.cfg` / `musify.cfg` as backups.
- **Mod ID:** `terramusic` (command `/terramusic`, config folder `config/terramusic/`)

## Phases

1. **Scaffold.** ✅ Gradle template, an empty mod that loads in the instance, deploy task. Verified 2026-11-15: loads in the claude instance and finds 74 tracks.
2. **Engine.** Mixer, voices, crossfade, re-pick on track end, volume sync, muting vanilla music, menu music, F3 debug lines. ✅ Built in 0.2.0, with unit tests passing on the real tracks. Verified in game 2026-11-15. Also added early: a stand-in day/night switch, `/terramusic force|fade|skip|status|slots|reload`, and title music during the loading screen.
3. **Core rules.** Day/night, underground, rain/storm/snow, biome map with underground variants, Nether and End, altitude. ✅ Built in 0.3.0, with unit tests for the rules and underground cases. Verified in game 2026-11-15, except the Nether and End.
4. **Events and bosses.** Blood moon, Lycanites events, boss bars plus the mob map, the dragon fighting check. ✅ Built in 0.4.0–0.4.2, with unit tests. Verified in game 2026-11-15; startup check confirmed all 15 boss IDs exist. Known: parts of a floating dungeon tower (ledges, near the bottom) play Aether until phase 5's structure detection, which outranks altitude, puts Dungeon music there.
5. **Structures.** Spawner and block signature scanner, Lycanites themes, gem and spider caves, generic dungeons (including Battle Towers: Dungeon music inside, Golem only once you reach him), towns, the singleplayer Recurrent Complex reader. ✅ Built in 0.5.0, with unit tests for names, classification, debounce, remembered dungeons and priorities. Verified in game 2026-11-29, except "Lycanites dungeon music only inside" (0.6.1).
6. **Config and polish.** JSON config with reload, commands, performance pass. 🔶 Config built in 0.6.0 with unit tests (merge, validation, broken files); verified in game 2026-11-29 (including the 0.6.3 slimming). Performance pass still to do.
7. **Playtest.** Go through the scenario checklist below, then tune.

## Playtest checklist

Recent changes:

- [ ] Permafrost caves play Underground Ice under any biome, and not from an ordinary cave next to one (0.6.10)
- [ ] Lycanites dungeon music only once you're inside, not from a cave next to one (0.6.1)
- [x] F3 "why" line (0.6.1)
- [x] Dark Forest back to normal day/night music (0.6.2)
- [x] Ruined Nether portals and the crater play Eerie (0.6.2)
- [x] Old full-copy config slimmed to the user's changes (0.6.3)
- [x] Spider caves detected by cobbedstone, still playing after the webs are cleared (0.6.4)
- [ ] Flower Forest plays The Hallow (0.6.5)
- [ ] A brand-new world plays The Journey Begins once, then normal music; rejoining doesn't replay it (0.6.5)
- [ ] The End credits play Journey's End (0.6.5)
- [ ] No more Aether on ledges and towers; High Wind from Y 112 (0.6.7)
- [x] No crash near Lycanites nether demons (Astaroth, Behemoth, ...) (0.6.8)
- [ ] Asmodeus still plays boss music (0.6.8)
- [ ] High Wind by day only; Night on peaks at night (0.6.9)
- [ ] Ordinary Chupacabras don't play boss music while a Phosphorescent (altar) Chupacabra's bar is up (0.6.6)
- [ ] Remembered dungeons still play after leaving and rejoining the world (0.6.5)

Original checklist:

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
- [ ] Spider cave → Underground Jungle; End → Graveyard; End MegaCity → Empress of Light; Nether City → Lihzahrd
- [ ] Music keeps playing in the inventory and Esc menu; pauses when the window is minimized or unfocused
- [ ] Sleeping dragon doesn't trigger boss music; an awake dragon fighting you does
- [ ] Music volume slider changes take effect immediately
- [ ] Works on a multiplayer server that doesn't have the mod

## Decisions (round 1, answered 2026-11-15)

| # | Question | Decision |
|---|---|---|
| 1 | Client-side scope | Works on servers without the mod, plus the singleplayer extra (built-in server data) |
| 2 | Names | Repo `rlcraft-terraria-music`, mod ID `terramusic` |
| 3 | Day pool | Overworld Day + Alternate Day, equal weight |
| 4 | Evil biomes | Defiled Lands and SRParasites both use a random mix of Corruption + Crimson (underground versions underground) |
| 5 | Gem caves | Quark crystal caves → Underground Hallow |
| 6 | Spider caves | Underground Jungle |
| 7 | Dragons | Boss music only while awake and fighting |
| 8 | Boss mapping | Draft table accepted |
| 9 | Leftover tracks | Aether → sky islands; Empress of Light → End MegaCity; Torch God → Nether cities; Queen Slime / Twins / Mechdusa → extra bosses as identified |
| 10 | Unmatched biomes (swamp, …) | Normal day/night |
| 11 | Pausing | Keep playing in all menus including Esc; pause when the window is minimized or unfocused (fallback: pause on Esc only) |
| 12 | Fade time | ~3 s, adjustable. Raised to 6 s default after in-game testing |
| 13 | Lycanites events | Map to invasion tracks |
| 14 | Old mods | Disable the MusicEvents jar, back up `musicevents.cfg` / `musify.cfg` |
| — | The End default | Graveyard |

## Decision log

- 2026-11-15: Write a new mod instead of forking Musify or MusicEvents (see Background research).
- 2026-12-31: 0.6.10: Quark's permafrost caves play Underground Ice (user's idea). They were ignored because only the biome name was checked, and Quark puts them under every cold biome, including plain taiga. Thresholds come from running the scan over real permafrost caves in the user's test world: the block count alone also matched ordinary caves next to one, so the floor and ceiling are checked as for Lycanites dungeons. Released through the players' updater from this version on, for everyone.
- 2026-12-13: 0.6.9: High Wind only plays by day, at the user's request; on high ground at night the normal Night music plays (F3 notes that High Wind is day-only). The user confirmed 0.6.8 fixed the crash.
- 2026-12-13: 0.6.8: crash fix. In the nether the game crashed on every join with NoClassDefFoundError elucent/albedo/lighting/Light: Lycanites' demon classes have a method that uses Albedo's Light class (an optional mod RLCraft doesn't ship), so Java can't list their methods, and BossDetector's getMethod only caught NoSuchMethodException. Now that falls back to looking the method up class by class up the hierarchy, skipping unreadable classes (Method.invoke still runs the mob's override). Each mob in boss detection is guarded (a misbehaving mob is skipped and logged once), and the client tick keeps the current music and logs if reading the game throws, so the music mod can't crash the game. The temporary bossBarFallback: false workaround in the user's config was undone.
- 2026-12-12: 0.6.7: floating-island detection (Aether) removed at the user's request: too many edge cases that weren't floating islands (ledges, towers, overhangs). The Aether track is now unused. High Wind lowered from Y 124 to 112, as the user asked for slightly lower.
- 2026-12-05: 0.6.6: an ordinary Chupacabra played Boss 1 whenever an altar-summoned Phosphorescent Chupacabra's bar was showing, because a mob matched any bar that contained its name. Lycanites syncs the variant and the "spawned as boss" bit to the client, so now a Lycanites mob only matches a bar if `isBoss()` or `isRareVariant()`; other mobs need the exact name unless `isNonBoss()` is false. (Altars set `forceBossHealthBar`, which isn't synced, but they also apply the rare variant, which is.)
- 2026-11-29: 0.6.5, from the unused-tracks and enhancement list:
  - The Hallow: a `hallow` biome group, defaulting to Flower Forest (the pack's rarest, most colourful biome; Traverse's meadow and lush hills are left as config options). Underground there plays Underground Hallow.
  - The Journey Begins plays once when you first join a world under 2 minutes old. The client world's age reads 0 until the server's first time update, so the title music holds for ~2 s after joining (up to 10 s; no intro if the age never arrives). It ends a crossfade before the track does, or when a boss takes over.
  - Journey's End – Credits plays on the End credits screen (above everything but `/terramusic force`).
  - Remembered dungeon zones are saved per world on the client (`config/terramusic/worlds/`), so they survive rejoining; the cap went from 128 to 1024. Feasible client-side because only the client's own detections are stored.
  - `structures` rules from the config now go ahead of the defaults instead of replacing them; exact duplicates are dropped. The readme at the top of an existing `terramusic.json` is refreshed to match the version.
  - User's in-game results: everything from 0.6.1–0.6.4 works, except "Lycanites music only inside" (not tested yet).
- 2026-11-29: 0.6.4: spider caves are detected by Quark cobbedstone instead of cobwebs (user's idea), so the music keeps playing after the webs are cleared. The mineshaft exclusion is gone, since mineshafts have no cobbedstone. Web-filled caves that aren't Quark nests no longer count.
- 2026-11-28: 0.6.3: a new `terramusic.json` holds only the user's changes, and old full-copy files are slimmed once (backup kept). The full copy had pinned the 0.6.0 `structures` list, hiding the 0.6.2 Nether-portal and crater rules.
- 2026-11-16: 0.6.2:
  - Dark Forest no longer plays Eerie (user: Eerie is for weird, dangerous places, not biomes). No biome is Eerie by default; the group stays available for `biomeGroups` overrides.
  - Researched the 202 Recurrent Complex structures by decoding their block data. The ruined Nether portals (RLCraft_NetherPortal1_Chiom, _2_Felix) and P_Crater stand out with 230-1250 netherrack/magma/nether grass/soul sand blocks on the overworld surface, against at most ~50 for anything else (fireplaces, forges).
  - They play Eerie, by name (singleplayer) and by block count (works on servers too).
- 2026-11-15: 0.6.1 after testing 0.5.1 and 0.6.0 (all passed):
  - Lihzahrd played from a cave next to a Lycanites dungeon, because the scan counts its walls through rock. Lycanites dungeons now need themed floor or ceiling around the player (3 of 10 probes: the first solid block below and above the player's column and the four next to it, passing through water for Stream Shrines). They're no longer remembered as zones.
  - Next to a Lycanites dungeon but outside it, its spawners no longer count towards Dungeon music either.
  - F3 shows a "why" line explaining the slot (boss, event, structure reason, underground numbers, biome, weather, altitude), including events that are active but don't apply here, and slots with no tracks.
- 2026-11-15: Phase 6 config built (0.6.0). Maps merge key by key so updates keep user edits. Defiled Lands moved from a hard-coded rule to the `defiledlands:*` biome override. Feature switches added for blood moon, mob events, structures and Recurrent Complex.
- 2026-11-15: 0.5.1 after phase 5 testing:
  - Dungeons need 3+ spawners, so the little one-spawner cobblestone rooms are ignored, and dungeons now rank above spider caves.
  - Spider caves need dense webs, and mineshafts (rails/fences/planks) are excluded.
  - The Boss 1 fallback now matches the boss bar to its mob by name and applies the same fight rules, instead of reacting to any bar.
  - Nether City → Lihzahrd (user's pick; The Torch God is now unused).
  - Eerie added: Forge "spooky" biomes, spooky/witch/cult structures, and the Lycanites Shadow and Ashen dungeons.
  - Startup writes `config/terramusic/biome-groups.txt` and logs the Eerie biomes.
- 2026-11-15: Phase 5 built. Lycanites themes other than Aberrant and Lush play Dungeon, and Vespid hives have no structure music (both easy to change in phase 6). Town music sits above biome music, as the plan's priority order says (Terraria arguably ranks some biomes above towns). Fixed while testing: the Nether/End defaults now come after structures, so Nether City and End MegaCity can play there.
- 2026-11-15: 0.4.2 after in-game feedback. Boss IDs verified from each mod's registration bytecode, and checked against the game registry at startup (also writes `config/terramusic/entity-ids.txt`). All bosses now need a fight (the Golem played from floors away). Fights survive distance while the boss can see you. Underground also needs depth below the surrounding ground (treehouse and floating tower played underground music). High Wind moved to cloud height. Space Day/Space added at Y ≥ 192, and Aether moved to real floating islands (Aether had replaced Space entirely).
- 2026-11-15: Phase 4 built. Bloodmoon and Lycanites are read through reflection from their client-side state, so neither is required. Boss bars are read from the vanilla overlay (works with the HUD hidden). Myrmex Queen → Queen Slime and Assimilated Ender Dragon → Mechdusa are proposals for the "extra bosses" answer.
- 2026-11-15: Phase 3 rules built. Underground detection uses sunlight + solid cover with hysteresis (requested after MusicEvents played underground music at the bottom of a moated ocean village). Biome groups come from Forge biome tags, plus overrides: all `defiledlands:*` and `srparasites:biome_parasite` → evil; `iceandfire:glacier` → snow. As in Terraria, weather only replaces plain day/night music.
- 2026-11-15: Phase 2 engine built. Voices are keyed by playlist, so slots that share the same tracks (e.g. spider cave and underground jungle) don't crossfade into each other, the way Terraria keys fades by track. Only 44.1 kHz files are accepted (all 74 are 44.1 kHz stereo). MusicEvents disabled in the claude instance for testing; old configs backed up to `config/terramusic-backup/`.
- 2026-11-15: Phase 1 scaffold done. Removed the template's CurseForge/Modrinth publishing plugins (unused, and the newest needs Java 25).
- 2026-11-15: Round 1 questions answered (see Decisions). Repo owner is `justinrissler` (no `jbrrissler` account exists on GitHub).
