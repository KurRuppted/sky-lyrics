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
| `/lyrics mode walk\|sky` | each player | `walk` (default): phrases appear a few blocks ahead of you, left then right, and stay put so you walk past them. `sky`: lyrics appear at the shared stage in the sky |
| `/lyrics stage` | anyone (or ops only, see config) | Puts the sky stage high in the sky in front of you, facing you (for sky mode) |
| `/lyrics stage remove` | same | Removes the stage |
| `/lyrics hide` | each player | Hides or shows the sky lyrics for you only |
| `/lyrics size <0.25–4>` | each player | Text size for you (1 = normal) |
| `/lyrics distance <3–20>` | each player | How many blocks ahead walk-mode lyrics appear for you (default 10.5) |
| `/lyrics dj` / `/lyrics dj stop` | each player | Become the DJ for shared listening (or stop): everyone listening along hears what your TunedBox plays |
| `/lyrics listen` | each player | Listen along with the DJ (again to stop). Your TunedBox plays the DJ's song in time with them; needs "Let Minecraft control playback" on in TunedBox (Settings → Integrations) |
| `/lyrics color sung <color>` | each player | Color of words as they're sung |
| `/lyrics color unsung <color>` | each player | Color of words not sung yet |
| `/lyrics color reset` | each player | Back to the theme's colors |
| `/lyrics theme glow\|festive` | each player | `glow` (default): sung words gold. `festive`: sung words alternate red and green, with snow falling |

Colors are Minecraft's names (`gold`, `aqua`, `light_purple`… with tab completion) or hex codes like `#FF66CC`.
Personal settings are saved on your own PC and only change what you see.

In **walk mode**, each lyric line appears about 10 blocks ahead of you (change it with `/lyrics distance`) and 3–4 blocks up, a little to the left or right
(alternating). Its words type out letter by letter as they're sung: the word being sung is gold, words already sung turn
white, and older phrases are white. Phrases stay where they
appeared and turn to face you, so you can walk past or through them. At most two phrases are up at
once (a new one removes the oldest), and they disappear once you're 64 blocks away. A new phrase also
replaces an old one if they would overlap. Each player sees their own phrases. A phrase behind or inside blocks still shows through them, faded,
like player name tags (full brightness through everything with `alwaysVisible`).

In **sky mode**, the lyrics appear at the shared stage in the sky, with the current line in the middle,
the previous line above it and the next line below.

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
| `theme` | `glow` | `glow` or `festive` (set with `/lyrics theme`) |
| `mode` | `walk` | `walk` or `sky` (set with `/lyrics mode`) |
| `sungColor` / `unsungColor` | not set | Your own colors as ARGB numbers (set with `/lyrics color`); not set = the theme's colors |
| `showPrevious` / `showRomanized` | `true` | Fade the previous line out / show a romanized line under the current one |
| `showNext` | `true` | Only used by the pixel-font fallback, which shows the next line |
| `alwaysVisible` | `false` | Draw through blocks |
| `maxDrawDistance` | `512` | Don't draw when further than this many blocks |

`config/skylyrics-server.json` (server):

| Key | Default | Meaning |
|---|---|---|
| `opsOnly` | `false` | Only ops may place or remove the stage |
| `distance` | `70` | How far in front of you the stage goes |
| `heightAbove` | `40` | How far above you it goes (kept below the build limit) |

## Fonts

Lyrics are drawn in Minecraft's own pixel font. The project also contains an unused smooth-glow renderer
and two bundled fonts under the SIL Open Font License (`src/main/resources/assets/skylyrics/fonts/`), kept
so that look can come back as an option later.

## Developing

Building needs JDK 25. The Gradle wrapper downloads everything else.

```
./gradlew build          # jar in build/libs, runs the tests
./gradlew runClient      # dev game
./gradlew runServer      # dev server
```

To test without Tunebox, run the fake bridge in `tools/fake-bridge` (see its README).
The bridge protocol is described in `docs/superpowers/specs/2026-11-25-sky-lyrics-design.md`.
