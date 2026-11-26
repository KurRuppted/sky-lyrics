# Sky Lyrics

A Fabric mod for Minecraft 26.3. While you listen to music in **Tunebox**, the song's
lyrics float as giant synced text in the sky above your world. Everyone on the server
sees them in the same spot.

Tunebox plays the music and Sky Lyrics shows the lyrics. Join the same Tunebox group
session as your friends so you all hear the same song at the same time. Each player's
lyrics follow their own Tunebox, so the lyrics always match what they hear.

## Install

1. Install **Fabric Loader** 0.20.1 or newer and **Fabric API** for Minecraft 26.3.
2. Put `skylyrics-1.0.0.jar` in the `mods/` folder **on the server and on every player's game**.
3. Each player runs **Tunebox** with its Minecraft lyrics bridge turned on.

Players without the mod can still join. They just won't see the lyrics.

## Use

| Command | Who | What it does |
|---|---|---|
| `/lyrics stage` | anyone (or ops only, see config) | Puts the lyrics stage high in the sky in front of you, facing you |
| `/lyrics stage remove` | same | Removes the stage |
| `/lyrics hide` | each player | Hides or shows the sky lyrics for you only |

There's also a **Show or hide sky lyrics** key in Controls, under Sky Lyrics. It's unbound by default.

The stage is saved with the world. Lyrics only show in the dimension where the stage is,
and they're hidden behind terrain like any real object, unless you turn on `alwaysVisible`.

If Tunebox isn't running when you join, you'll see one chat message:
"Sky Lyrics: open Tunebox to see lyrics."

## Config

`config/skylyrics-client.json` (each player):

| Key | Default | Meaning |
|---|---|---|
| `bridgePort` | `5544` | Port of the Tunebox bridge on this PC |
| `textScale` | `1.0` | Text size (1.0 = 8-block-tall letters) |
| `currentColor` / `dimColor` | gold / light gray | Sung words / unsung words and side lines (ARGB numbers) |
| `showPrevious` / `showNext` / `showRomanized` | `true` | Extra lines around the current one |
| `alwaysVisible` | `false` | Draw through blocks |
| `maxDrawDistance` | `512` | Don't draw when further than this many blocks |

`config/skylyrics-server.json` (server):

| Key | Default | Meaning |
|---|---|---|
| `opsOnly` | `false` | Only ops may place or remove the stage |
| `distance` | `70` | How far in front of you the stage goes |
| `heightAbove` | `40` | How far above you it goes (kept below the build limit) |

## Developing

Building needs JDK 25. The Gradle wrapper downloads everything else.

```
./gradlew build          # jar in build/libs, runs the tests
./gradlew runClient      # dev game
./gradlew runServer      # dev server
```

To test without Tunebox, run the fake bridge in `tools/fake-bridge` (see its README).
The bridge protocol is described in `docs/superpowers/specs/2026-11-25-sky-lyrics-design.md`.
