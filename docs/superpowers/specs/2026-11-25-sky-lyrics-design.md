# Sky Lyrics — Design

Date: 2026-11-25
Status: approved direction (owner said "update the design doc and start working on it")

## Intent

A Fabric mod for a group of friends playing together on the owner's own Fabric server. While they all listen to the same music, everyone sees that song's lyrics as giant text floating in one fixed spot in the sky, synced to what they are hearing, so it feels like a shared concert in the world.

**Tunebox plays the music. The mod shows the lyrics.** Tunebox is the owner's existing desktop music app (`C:\Users\solom\Documents\spotify-player-app`, Electron + React + TypeScript). It already:
- plays Spotify (Premium) and YouTube (official embedded player, on the `riff-engine` branch, which works per the owner)
- fetches word-timed lyrics from Better Lyrics (TTML), with lrclib as fallback and title clean-up (`src/main/lyrics.ts`, `lib/ttml.ts`, `lib/lrc.ts`)
- runs **group sessions**: a host invites friends, everyone follows the host's playback with drift correction, and guests' controls become commands the host carries out (Firebase)
- has a per-user lyrics offset

So the friends join a Tunebox group session to hear the same music. Each player's mod reads from **their own local Tunebox**, so the lyrics match exactly what that person hears. That solves the "friends hear it delayed" problem by design.

## Goals

- Lyrics appear in the 3D world, high in the sky, anchored to one fixed spot that does not follow players.
- Each player's lyrics are synced to their own audio. Since everyone is in one Tunebox session, everyone sees the same line at the same moment, within Tunebox's drift correction.
- Pause, seek and skip carry over immediately, because the mod just follows the local Tunebox.
- Word-by-word highlighting when Tunebox has word timing (Better Lyrics, or Tunebox's estimated word timing for line-only lyrics). Line-by-line otherwise.
- Friends install two things: Tunebox and the mod. No Spotify developer setup is needed for the mod itself.

## Non-goals

- Playing or streaming audio inside Minecraft.
- The mod talking to Spotify, YouTube, Better Lyrics or lrclib directly. Tunebox owns all of that.
- Working on servers the owner doesn't control, or on vanilla, Paper or Realms servers.
- Showing lyrics to players without the mod.
- Any change to how Tunebox fetches lyrics or runs sessions.

## Anti-goals (would count as failure even if it technically works)

- Lyrics visibly out of sync with what the player hears, or jumping around.
- Choppy or flickering text.
- Breaking or destabilizing Tunebox: the bridge must be off by default or harmless, and must never block playback.
- Exposing anything beyond the local machine. The bridge listens on 127.0.0.1 only.

## Constraints

- **Minecraft 26.3, Fabric.** The owner's server already runs Fabric. One mod jar goes on the server and on every client. The builder verifies the exact Loom, Loader, Fabric API and Java versions for 26.3, and which mappings that toolchain uses.
- **Java is not installed** on the owner's PC yet. A JDK matching 26.3's requirement is needed to build. The Gradle wrapper handles Gradle itself.
- **Tunebox repo state:** branch `riff-engine` has a large amount of uncommitted work. Bridge changes to Tunebox must not mix with or disturb that. The owner commits or stashes first, and the bridge goes on its own branch off `riff-engine`.
- Tunebox's Better Lyrics usage follows its API's request to keep documents as sent. The bridge sends the mod *parsed timing* (lines, words, times) for display, never re-hosts the document anywhere off the machine.

## Approaches considered

| Approach | Trade-off | Verdict |
|---|---|---|
| **Tunebox plays audio, each mod reads its local Tunebox** | Reuses Tunebox's playback, lyrics and sessions. Lyrics match each person's own audio. Small mod. Needs Tunebox on every PC, plus a small bridge added to Tunebox. | **Chosen** |
| Mod reads DJ's Spotify, server relays lyrics; friends listen via Jam/Discord | No Tunebox needed, but friends' audio lags behind the lyrics, and the mod reimplements Spotify auth and lyrics fetching. | Superseded |
| SoundCloud streamed through the server | Perfect sync, but needs Artist Pro, a spotty catalog and strict terms. | Rejected |
| Stream DJ's system audio into Minecraft | Breaks Spotify's terms, big build, worse audio. | Rejected |
| YouTube audio ripping | Breaks YouTube's terms, constantly blocked. | Rejected |
| Rendering via server-spawned vanilla text display entities | Choppy word highlight, limited effects. | Rejected (custom client rendering chosen) |

## Design

### Two pieces

1. **Tunebox bridge** (small addition to Tunebox): a read-only local WebSocket server in Tunebox's main process.
2. **Sky Lyrics mod** (new Fabric mod, client + server in one jar).

### 1. Tunebox bridge

- Listens on `ws://127.0.0.1:<port>`, default port **5544** (next to Tunebox's sign-in callback on 5543), configurable. Localhost only.
- There's a setting "Minecraft lyrics bridge", **on by default** (it's harmless and read-only). The builder may make it off by default if that fits Tunebox's settings conventions better.
- Read-only: the mod can't control playback.
- On connect, and on every change, it sends JSON messages:
  - `hello { app: "tunebox", version, protocol: 1 }`
  - `track { id, title, artists, album, durationMs, artworkUrl? }`, sent when the song changes, or as `track null` when nothing is playing
  - `lyrics { trackId, state: "loading"|"synced"|"plain"|"instrumental"|"none", timing: "word"|"line"|"none", lines: [{ startMs, endMs, text, words?: [{ startMs, endMs, text }], romanized?, translated? }] }`. Times already include the user's Tunebox lyrics offset and speed setting, so the mod shows exactly what Tunebox's own lyrics view would. Word timing includes Tunebox's estimated timing for line-only lyrics.
  - `playback { trackId, isPlaying, positionMs, at }`, where `at` is the Tunebox-side epoch ms of the reading. It's sent on play, pause, seek and track change, plus a heartbeat every ~1 s while playing.
- The data comes from the renderer's existing `usePlayer()` / `positionOf()` and `useLyrics()` state, forwarded to the main process over IPC.

### 2. Sky Lyrics mod

**Client**
- Connects to the local Tunebox bridge when in a world, and reconnects with backoff. If Tunebox isn't running, it shows a one-time hint in chat ("Open Tunebox to see lyrics") and nothing else.
- Keeps a local song clock: `position = playback.positionMs + (now − at)` while playing. It eases small corrections and snaps on jumps over ~1 s.
- Renders the lyrics at the server-shared **stage anchor** if one exists in the player's dimension. If there's no stage, nothing is drawn.
- `/lyrics hide` and a keybind toggle the display locally.

**Server**
- Owns the **stage**: anchor position, dimension and facing, saved with the world so it survives restarts.
- `/lyrics stage` places the stage about 60–80 blocks in front of the player along their horizontal facing, at about player Y + 40 (clamped below build height), facing back toward them. `/lyrics stage remove` removes it. Server config chooses who may place it: anyone (default) or ops only.
- It sends the stage to every player on join and whenever it changes (Fabric custom S2C payload). It never handles songs or lyrics.

So the Minecraft server only shares *where* the lyrics hang. *What* and *when* come from each player's Tunebox, and everyone matches because they're in the same Tunebox session.

### Rendering

- Drawn in the world render pass at the anchor as a large flat panel facing its set direction, scaled to read from 100+ blocks away.
- It shows the current line big and bright, the next line smaller and faded below, and the previous line fading out above.
- Lines cross-fade. In word mode, words brighten in a sweep as they're sung.
- It renders at full brightness regardless of world light and fog.
- **Blocked by terrain like a real object** (depth-tested): you go outside or get line of sight to see it. *Claude's call; the owner can flip it. A config option `alwaysVisible` draws it through blocks.*
- It draws even beyond render distance, up to a configurable cap (default 512 blocks).
- If the bridge supplies a romanized line, it's shown small under the current line (config toggle, default on). *Claude's call: it's cheap to support since the protocol carries it.*
- Instrumental gaps show "♪". "No lyrics" shows the title and artist only.
- Colors and scale come from client config. Following Tunebox's lyric colors is a later nice-to-have.

### Config

- Client `config/skylyrics-client.json`: bridge port, text scale, colors, show previous/next line, show romanized, `alwaysVisible`, max draw distance.
- Server `config/skylyrics-server.json`: who may place the stage, anchor distance and height.

## Decided by the owner

- Fabric, everyone installs the mod, on the owner's Fabric 26.3 server.
- Better Lyrics is the more accurate source, with LRCLIB as fallback (both already in Tunebox).
- Lyrics float in the sky at one fixed spot.
- Everyone sees the same synced lyrics, and everyone hears the same audio.
- Tunebox plays the music, including YouTube (works on `riff-engine`). The mod shows the lyrics.

## Claude's calls (owner can correct)

- Commands `/lyrics stage`, `/lyrics stage remove`, `/lyrics hide`.
- Lyrics are blocked by terrain by default.
- Romanized line shown when available.
- Bridge on port 5544, read-only, localhost only.
- Times are sent with Tunebox's offset already applied.

## Order of work

1. Install a JDK, scaffold the mod, and get it building against 26.3.
2. The mod against a **fake bridge** (a tiny script that replays a song with timed lyrics), so the mod can be built and tested without touching Tunebox.
3. Rendering in-game. Stage commands and server sync.
4. The Tunebox bridge, on its own branch once the owner's `riff-engine` work is committed or stashed.
5. End-to-end with two players in a Tunebox session.

## Left to the builder

- Exact Fabric toolchain versions for 26.3 and the 26.3 rendering API specifics.
- WebSocket client library for the mod (Java's built-in `java.net.http.WebSocket` is fine), and the JSON library.
- Easing constants, fade timings, font and scale.
- Where exactly in Tunebox the renderer→main IPC hooks in.
- Tests: unit tests for the song clock and message parsing. Manual in-game testing on a dev server with two clients.
