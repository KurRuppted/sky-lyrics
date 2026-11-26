# Sky Lyrics Mod Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the Sky Lyrics Fabric mod for Minecraft 26.3. It reads the song, playback and timed lyrics from a local Tunebox bridge, and draws them as giant text at a server-shared "stage" in the sky.

**Architecture:** There's one mod jar with Loom's split source sets. `src/main` holds the server side (the stage: placement, saving, commands, an S2C payload) and a **pure-Java `core` package** (lyrics model, bridge message parsing, song clock, view logic) with no Minecraft imports, so it can be unit-tested without starting the game. `src/client` holds the bridge WebSocket client, the session state, config, the hide toggle and the world renderer. A Node script stands in for Tunebox until the real bridge exists.

**Tech Stack:** Java 25, Fabric Loom (`net.fabricmc.fabric-loom`), Minecraft 26.3 (unobfuscated, no mappings line), Fabric Loader, Fabric API, Gson (bundled with Minecraft), `java.net.http.WebSocket`, JUnit 5, Node 24 for the fake bridge.

**Spec:** `docs/superpowers/specs/2026-11-25-sky-lyrics-design.md`

**Out of scope for this plan:** the Tunebox-side bridge (design "Order of work" step 4). It gets its own plan once the owner's uncommitted `riff-engine` work is committed or stashed. This plan's fake bridge speaks the exact protocol the real one must speak.

## Global Constraints

- Minecraft `26.3`, Java `25` (`options.release = 25`). Fabric's 26.3 template is the source of truth: `loader_version=0.20.1`, `fabric_api_version=0.166.2+26.3`, `loom_version=1.19-SNAPSHOT`, Gradle wrapper `9.8.2`. If any of these fail to resolve, take the current values from `https://github.com/FabricMC/fabric-example-mod/tree/26.3` and say so in the commit.
- Mod id `skylyrics`. Java package `dev.skylyrics`. There's one jar, `"environment": "*"`, with `depends` `"minecraft": "~26.3"`, `"java": ">=25"`, `"fabric-api": "*"`.
- Dependencies use `implementation` (not `modImplementation`). There's no `mappings` line.
- Bridge: `ws://127.0.0.1:5544` by default (configurable). The mod only reads from it. It never sends anything but the WebSocket handshake.
- Bridge protocol 1 messages, exactly as the spec defines them: `hello`, `track`, `lyrics`, `playback` (shapes in Task 2).
- `lyrics` times already include the user's Tunebox offset. The mod adds no offset of its own.
- `playback.at` is epoch ms on the same machine. The song clock compares it with `System.currentTimeMillis()`.
- Stage default: 70 blocks in front along horizontal facing, Y = player Y + 40, clamped to `≤ level max build height − 10`. The stage faces back toward the placer.
- Rendering: depth-tested by default, `alwaysVisible` config draws through blocks. Max draw distance defaults to 512 blocks. Full brightness.
- `core` package classes must not import `net.minecraft.*` or `net.fabricmc.*`.
- Client config is `config/skylyrics-client.json`, and server config is `config/skylyrics-server.json`.

## Review Focus

1. **Tunebox not running, or closed mid-song.** The game must not freeze, crash or spam chat. The client shows one hint per world join, the lyrics fade out, and the bridge reconnects with backoff (1 s → 2 s → 5 s → 10 s cap). Tested in Task 6 (`SessionStateTest.disconnectClearsTrack`), and manually in Task 6 Step 7.
2. **Malformed or unexpected bridge JSON** (unknown `type`, missing fields, `protocol` ≠ 1, non-JSON text). These are ignored, never thrown into the render thread. Tested in Task 2 (`BridgeMessagesTest.*Ignored`).
3. **Lyrics and playback for different tracks** (a `playback` for the new track arrives before its `lyrics`, or stale lyrics arrive late). The mod never draws one song's lyrics against another's clock. Tested in Task 6 (`SessionStateTest.mismatchedLyricsNotShown`).
4. **Player in another dimension, no stage, or stage beyond the draw cap.** Nothing is drawn and nothing errors. Tested in Task 4 (`StageTest.visibleOnlyInSameDimensionWithinCap`).
5. **Seek back, pause, song end, empty lyrics.** The clock freezes on pause, never goes below 0 or past `durationMs`, and an empty `lines` list shows title and artist. Tested in Task 3 and Task 5.

---

### Task 1: Project scaffold that builds and launches

**Files:**
- Create: `settings.gradle`, `build.gradle`, `gradle.properties`, `gradlew`, `gradlew.bat`, `gradle/wrapper/*` (copied from the template's `26.3` branch), `.gitignore`
- Create: `src/main/resources/fabric.mod.json`
- Create: `src/main/java/dev/skylyrics/SkyLyrics.java` (`ModInitializer`, logs `"Sky Lyrics loaded"`)
- Create: `src/client/java/dev/skylyrics/client/SkyLyricsClient.java` (`ClientModInitializer`, empty `onInitializeClient`)
- Create: `src/test/java/dev/skylyrics/core/SmokeTest.java`

**Interfaces:**
- Produces: `SkyLyrics.MOD_ID = "skylyrics"`, `SkyLyrics.id(String path) → Identifier`, and `SkyLyrics.LOGGER`.

- [ ] **Step 1:** `git init`, then shallow-clone `https://github.com/FabricMC/fabric-example-mod` branch `26.3` into the scratchpad. Copy over the wrapper, `build.gradle`, `settings.gradle` and `gradle.properties`. Replace `modid`/`com.example` with `skylyrics`/`dev.skylyrics`, set `archives_base_name=skylyrics`, and drop the template's mixin json files for now. Add to `build.gradle`: `testImplementation "org.junit.jupiter:junit-jupiter:5.11.4"`, `testRuntimeOnly "org.junit.platform:junit-platform-launcher"`, `test { useJUnitPlatform() }`.
- [ ] **Step 2:** Write `SmokeTest.coreRuns()` asserting `1 + 1 == 2`, just to prove JUnit is wired.
- [ ] **Step 3:** Run `.\gradlew.bat build` with `JAVA_HOME=C:\Program Files\Microsoft\jdk-25.0.5.102-hotspot`. Expected: `BUILD SUCCESSFUL`, `build/libs/skylyrics-1.0.0.jar` exists, and 1 test passed.
- [ ] **Step 4:** Run `.\gradlew.bat runClient` in the background. Expected: the log contains `Sky Lyrics loaded` and the title screen appears. Then close it.
- [ ] **Step 5:** Commit `chore: scaffold Sky Lyrics Fabric mod for 26.3`.

### Task 2: Lyrics model and bridge message parsing (core)

**Files:**
- Create: `src/main/java/dev/skylyrics/core/Lyrics.java`
- Create: `src/main/java/dev/skylyrics/core/BridgeMessage.java`
- Create: `src/main/java/dev/skylyrics/core/BridgeMessages.java`
- Test: `src/test/java/dev/skylyrics/core/BridgeMessagesTest.java`

**Interfaces:**
- Produces:
  - `record Word(long startMs, long endMs, String text)`
  - `record Line(long startMs, long endMs, String text, List<Word> words /* empty if none */, String romanized /* nullable */, String translated /* nullable */)`
  - `enum LyricsState { LOADING, SYNCED, PLAIN, INSTRUMENTAL, NONE }`, `enum Timing { WORD, LINE, NONE }`
  - `record Lyrics(String trackId, LyricsState state, Timing timing, List<Line> lines)`, all nested in `Lyrics.java` or as top-level files (builder's choice; names fixed)
  - `record TrackInfo(String id, String title, List<String> artists, String album, long durationMs)`
  - `sealed interface BridgeMessage permits Hello, TrackChanged, LyricsUpdate, Playback`, with records `Hello(String app, String version, int protocol)`, `TrackChanged(TrackInfo track /* null = nothing playing */)`, `LyricsUpdate(Lyrics lyrics)`, `Playback(String trackId, boolean isPlaying, long positionMs, long at)`
  - `static Optional<BridgeMessage> BridgeMessages.parse(String json)`. It returns empty for anything it can't use, and never throws.

Wire format (JSON object with `"type"`; field names exactly as written):
```json
{"type":"hello","app":"tunebox","version":"0.3.0","protocol":1}
{"type":"track","track":{"id":"t1","title":"Song","artists":["A"],"album":"Al","durationMs":200000,"artworkUrl":"…"}}
{"type":"track","track":null}
{"type":"lyrics","trackId":"t1","state":"synced","timing":"word","lines":[{"startMs":1000,"endMs":3000,"text":"hello world","words":[{"startMs":1000,"endMs":1800,"text":"hello"},{"startMs":1800,"endMs":3000,"text":"world"}],"romanized":null,"translated":null}]}
{"type":"playback","trackId":"t1","isPlaying":true,"positionMs":12345,"at":1764100000000}
```

- [ ] **Step 1: Write the failing tests** in `BridgeMessagesTest`:
  - `parsesHello()`: protocol 1 gives `Hello("tunebox","0.3.0",1)`.
  - `helloWithOtherProtocolIgnored()`: `"protocol":2` gives empty.
  - `parsesTrackAndNullTrack()`: the example gives `TrackChanged` with `durationMs == 200000` and `artists == List.of("A")`, and `"track":null` gives `TrackChanged(null)`.
  - `parsesWordLyrics()`: the example gives 1 line, 2 words, `words.get(1).startMs() == 1800`, `timing == WORD`, `state == SYNCED`.
  - `lineLyricsWithoutWordsHaveEmptyWordList()`
  - `parsesPlayback()`
  - `unknownTypeIgnored()`, `missingFieldsIgnored()` (for example `playback` without `positionMs`), `notJsonIgnored()` (`"hello"`), `unknownStateIgnored()`: each gives `Optional.empty()`.
- [ ] **Step 2:** Run `.\gradlew.bat test --tests dev.skylyrics.core.BridgeMessagesTest`. Expected: FAIL (classes missing).
- [ ] **Step 3:** Implement the records and `BridgeMessages.parse` with Gson's `JsonParser`. Catch every exception and return empty. Enum values parse case-insensitively from the lowercase wire strings.
- [ ] **Step 4:** Run the tests. Expected: all PASS.
- [ ] **Step 5:** Commit `feat(core): lyrics model and bridge message parsing`.

### Task 3: Song clock (core)

**Files:**
- Create: `src/main/java/dev/skylyrics/core/SongClock.java`
- Test: `src/test/java/dev/skylyrics/core/SongClockTest.java`

**Interfaces:**
- Produces: `final class SongClock`, with
  - `void sync(String trackId, boolean isPlaying, long positionMs, long atMs, long durationMs, long nowMs)`
  - `long positionMs(long nowMs)`
  - `boolean isPlaying()`, `String trackId()`
  - `void reset()`, after which `trackId()` is null

Behavior:
- target(now) = `positionMs + (now − atMs)` if playing, else `positionMs`. It's clamped to `[0, durationMs]` (use `Long.MAX_VALUE` when `durationMs ≤ 0`).
- The clock **snaps** to the target when it has no track yet, the trackId changed, the play state changed, or |displayed − target| ≥ 1000 ms.
- Otherwise it **eases**: the error at sync time is removed linearly over the next 500 ms, so the displayed position always moves forward smoothly while playing.

- [ ] **Step 1: Write the failing tests:**
  - `playingAdvancesWithWallClock()`: sync(pos 10000, at 0, now 0), then `positionMs(2500) == 12500`.
  - `pausedFreezes()`: sync paused at 10000, then `positionMs(99999) == 10000`.
  - `accountsForMessageAge()`: sync(pos 10000, at 0, now 300), then `positionMs(300) == 10300`.
  - `seekSnaps()`: playing at 10000, then sync pos 60000 at now 1000, gives `positionMs(1000) == 60000`.
  - `smallDriftEasesOver500ms()`: playing from 0; at now 1000 sync says pos 1100. `positionMs(1000) == 1000`, `positionMs(1250) == 1300` (halfway: 1250 + 50), `positionMs(1500) == 1600`.
  - `trackChangeSnaps()`
  - `neverNegativeNeverPastDuration()`: duration 5000, sync pos 4900 playing, gives `positionMs(+10000) == 5000`. A negative position gives 0.
- [ ] **Step 2:** Run `.\gradlew.bat test --tests dev.skylyrics.core.SongClockTest`. Expected: FAIL.
- [ ] **Step 3:** Implement. Store the base sync plus a `correctionMs` and `correctionStartMs`. The displayed value is target − `correctionMs × max(0, 1 − (now − correctionStartMs)/500)`.
- [ ] **Step 4:** Run the tests. Expected: PASS.
- [ ] **Step 5:** Commit `feat(core): song clock with snap and ease`.

### Task 4: Stage placement, saving and visibility (core + server config)

**Files:**
- Create: `src/main/java/dev/skylyrics/core/Stage.java`
- Create: `src/main/java/dev/skylyrics/core/StageStore.java`
- Create: `src/main/java/dev/skylyrics/core/ServerConfig.java`
- Test: `src/test/java/dev/skylyrics/core/StageTest.java`

**Interfaces:**
- Produces:
  - `record Stage(String dimension /* e.g. "minecraft:overworld" */, double x, double y, double z, float yawDeg /* direction the text faces */)`
  - `static Stage Stage.place(String dimension, double px, double py, double pz, float playerYawDeg, int maxBuildY, double distance, double heightAbove)`. It uses Minecraft's yaw convention (0 = +Z/south, 90 = −X/west): `x = px − sin(yaw)·d`, `z = pz + cos(yaw)·d`, `y = min(py + heightAbove, maxBuildY − 10)`, `yawDeg = playerYawDeg + 180` normalized to [−180, 180).
  - `boolean Stage.visibleFrom(String dimension, double x, double y, double z, double maxDistance)`
  - `StageStore`: `static Optional<Stage> load(Path file)` (empty on missing or corrupt file) and `static void save(Path file, Optional<Stage> stage)` (deletes the file when empty). JSON via Gson.
  - `record ServerConfig(boolean opsOnly, double distance, double heightAbove)`, defaults `(false, 70, 40)`, with `static ServerConfig load(Path file)`, which writes defaults if the file is missing.

- [ ] **Step 1: Write the failing tests:**
  - `placesInFrontFacingSouth()`: yaw 0 from (0,64,0) gives z ≈ 70, x ≈ 0, y = 104, yawDeg = −180.
  - `placesInFrontFacingWest()`: yaw 90 gives x ≈ −70.
  - `clampsBelowBuildLimit()`: py 300, maxBuildY 320 gives y = 310.
  - `visibleOnlyInSameDimensionWithinCap()`: same dimension at 100 blocks with cap 512 is true. The nether is false. 600 blocks away is false.
  - `storeRoundTripsAndHandlesMissingAndCorrupt()` (use `@TempDir`)
  - `serverConfigWritesDefaults()`
- [ ] **Step 2:** Run `.\gradlew.bat test --tests dev.skylyrics.core.StageTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the tests. Expected: PASS.
- [ ] **Step 5:** Commit `feat(core): stage placement, storage and server config`.

### Task 5: Lyrics view: what to show at a given moment (core)

**Files:**
- Create: `src/main/java/dev/skylyrics/core/LyricsView.java`
- Test: `src/test/java/dev/skylyrics/core/LyricsViewTest.java`

**Interfaces:**
- Consumes: `Lyrics`, `Line`, `TrackInfo` (Task 2).
- Produces:
  - `record ViewState(Line previous, Line current, Line next /* each nullable */, float[] wordProgress /* one 0..1 per word of current, or empty */, float enterAlpha /* 0..1 fade-in of current */, boolean instrumental, String fallbackText /* nullable: shown instead of lines */)`
  - `static ViewState LyricsView.at(TrackInfo track, Lyrics lyrics /* nullable */, long positionMs)`

Rules:
- If `track` is null, every field is null or empty, `fallbackText` is null, and nothing is drawn.
- If `lyrics` is null or LOADING, `fallbackText` = `"<title> — <artists joined by ", ">"`.
- If PLAIN, NONE or the `lines` list is empty, the fallback text is the same.
- If INSTRUMENTAL, `instrumental = true`.
- For SYNCED: `current` = the last line with `startMs ≤ pos`, `previous` = the line before that, and `next` = the line after.
  - If `pos` is before the first line, `current` = null and `next` = the first line.
  - If there's a gap where `pos ≥ current.endMs` and the next line starts more than 3000 ms after `pos` (or there is no next line), then `current` = null, `previous` = that line, and `instrumental = true`. Before the first line, the same 3000 ms rule applies.
- `enterAlpha` = clamp((pos − current.startMs) / 250, 0, 1).
- `wordProgress`: for WORD timing, each word gets clamp((pos − w.startMs) / max(1, w.endMs − w.startMs), 0, 1). For LINE timing, it's an empty array (the renderer draws the whole line lit).

- [ ] **Step 1: Write the failing tests**, using a 3-line fixture (L1 1000–3000 with words, L2 3200–5000, L3 12000–14000):
  - `beforeFirstLineShowsNext()`: pos 500 gives current null, next = L1, instrumental false.
  - `longIntroIsInstrumental()`: shift the fixture by +10 s, pos 500 gives instrumental.
  - `currentPreviousNext()`: pos 3500 gives previous L1, current L2, next L3.
  - `wordProgressMidWord()`: pos 1400 gives `wordProgress[0] == 0.5f`, `[1] == 0f`.
  - `gapBecomesInstrumental()`: pos 6000 gives current null, previous L2, instrumental true.
  - `enterAlphaFadesIn()`: pos 3325 gives 0.5f.
  - `emptyLinesFallsBackToTitle()`: gives `"Song — A, B"`.
  - `instrumentalState()`, `nullTrackDrawsNothing()`
- [ ] **Step 2:** Run `.\gradlew.bat test --tests dev.skylyrics.core.LyricsViewTest`. Expected: FAIL.
- [ ] **Step 3:** Implement, using a binary search over `startMs`.
- [ ] **Step 4:** Run the tests. Expected: PASS.
- [ ] **Step 5:** Commit `feat(core): lyrics view state`.

### Task 6: Client session state and the bridge connection, with the fake bridge

**Files:**
- Create: `src/main/java/dev/skylyrics/core/SessionState.java` (pure, so it's testable)
- Create: `src/client/java/dev/skylyrics/client/BridgeClient.java`
- Create: `src/client/java/dev/skylyrics/client/ClientConfig.java`
- Modify: `src/client/java/dev/skylyrics/client/SkyLyricsClient.java`
- Create: `tools/fake-bridge/fake-bridge.mjs`, `tools/fake-bridge/README.md`
- Test: `src/test/java/dev/skylyrics/core/SessionStateTest.java`

**Interfaces:**
- Consumes: `BridgeMessage`/`BridgeMessages.parse` (Task 2), `SongClock` (Task 3), `LyricsView` (Task 5).
- Produces:
  - `final class SessionState` (thread-safe: `synchronized` methods). It has:
    - `void accept(BridgeMessage m, long nowMs)`
    - `void disconnected()`
    - `ViewState view(long nowMs)`
    - `boolean connected()`
  - `record ClientConfig(int bridgePort, float textScale, int currentColor, int dimColor, boolean showPrevious, boolean showNext, boolean showRomanized, boolean alwaysVisible, double maxDrawDistance)`, defaults `(5544, 1.0f, 0xFFFFFFFF, 0x99FFFFFF, true, true, true, false, 512)`, with `static ClientConfig load(Path)`, which writes defaults if missing.
  - `final class BridgeClient`: `BridgeClient(int port, SessionState state)`, `void start()`, `void stop()`. It runs a daemon thread with `java.net.http.HttpClient.newWebSocketClient`, sends every received text frame through `BridgeMessages.parse` into `state.accept`, and calls `state.disconnected()` on close or error. It reconnects with backoff 1 s, 2 s, 5 s, 10 s (cap) and resets the backoff after a successful `hello`.
  - `SkyLyricsClient.session()` returns `SessionState` for the renderer.

SessionState rules:
- `TrackChanged` sets the track and clears lyrics unless `lyrics.trackId` equals the new track id.
- `LyricsUpdate` is stored only if its `trackId` equals the current track id.
- `Playback` is applied to the clock only if its `trackId` equals the current track id.
- `disconnected()` clears the track, lyrics and clock.

- [ ] **Step 1: Write the failing tests:**
  - `mismatchedLyricsNotShown()`: track t2 is current and lyrics for t1 arrive, so `view(...).current() == null` and the fallback is t2's title.
  - `lyricsBeforeTrackDropped()`
  - `playbackForOtherTrackIgnored()`
  - `fullFlowShowsCurrentLine()`: track, then lyrics, then playback at 3500 gives current L2.
  - `disconnectClearsTrack()`: after `disconnected()`, `view` has a null track (nothing drawn).
- [ ] **Step 2:** Run `.\gradlew.bat test --tests dev.skylyrics.core.SessionStateTest`. Expected: FAIL.
- [ ] **Step 3:** Implement `SessionState`, then `ClientConfig`, then `BridgeClient`.
- [ ] **Step 4:** Run `.\gradlew.bat test`. Expected: all PASS.
- [ ] **Step 5:** Write `tools/fake-bridge/fake-bridge.mjs` (Node 24, no dependencies; use the built-in `WebSocketServer`, or a minimal RFC 6455 text-frame server with `node:http` + `node:crypto` if Node 24 has none). It takes `--port` (default 5544). On connect, it sends `hello`, `track`, then `lyrics` for a made-up 60-second song with 12 word-timed lines of original placeholder text (no real lyrics), then `playback` every 1 s. stdin keys: `p` pause/resume, `s` seek +10 s, `n` next track (a second made-up song with line timing only), `q` quit. The README documents the usage.
- [ ] **Step 6:** In `SkyLyricsClient.onInitializeClient`, load config, create the `SessionState`, and start a `BridgeClient` on world join (`ClientPlayConnectionEvents.JOIN`). Stop it on `DISCONNECT`. On join, if the bridge isn't connected within 3 s, send one chat message: `"Sky Lyrics: open Tunebox to see lyrics."` Temporary debug: show `view(now).current().text()` on the action bar every second.
- [ ] **Step 7: Manual check:** run `node tools/fake-bridge/fake-bridge.mjs`, then `.\gradlew.bat runClient` and open a singleplayer world. Expected: the action bar shows the current fake line changing in time. `p` freezes it, `s` jumps it, and killing the fake bridge gives no crash, with lyrics stopping. Restarting the fake bridge reconnects within 10 s. Then remove the action-bar debug.
- [ ] **Step 8:** Commit `feat(client): bridge client, session state and fake bridge`.

### Task 7: Server stage: commands, saving and sync to players

**Files:**
- Create: `src/main/java/dev/skylyrics/net/StagePayload.java`
- Create: `src/main/java/dev/skylyrics/server/StageManager.java`
- Create: `src/main/java/dev/skylyrics/server/LyricsCommands.java`
- Modify: `src/main/java/dev/skylyrics/SkyLyrics.java`
- Modify: `src/client/java/dev/skylyrics/client/SkyLyricsClient.java`

**Interfaces:**
- Consumes: `Stage`, `StageStore`, `ServerConfig` (Task 4).
- Produces:
  - `record StagePayload(Optional<Stage> stage) implements CustomPacketPayload`, with `TYPE = new CustomPacketPayload.Type<>(SkyLyrics.id("stage"))` and a `StreamCodec<RegistryFriendlyByteBuf, StagePayload>` (a presence boolean, then dimension string, x, y, z doubles and yaw float). It's registered with `PayloadTypeRegistry.clientboundPlay()`.
  - `StageManager`: `static Optional<Stage> current()`, `static void set(MinecraftServer, Optional<Stage>)` (saves to `<world save dir>/skylyrics_stage.json` and sends to all players), and `static void sendTo(ServerPlayer)`.
  - The client receives it with `ClientPlayNetworking.registerGlobalReceiver(StagePayload.TYPE, …)`, which stores it in `SkyLyricsClient.stage()` → `Optional<Stage>`. It's cleared on disconnect.

Commands (`CommandRegistrationCallback`):
- `/lyrics stage` places a stage with `Stage.place` from the player's position and yaw, the level's max build height and the config. It replies with `"Lyrics stage placed."`. If `opsOnly` is set, it requires `Permissions.COMMANDS_MODERATOR`.
- `/lyrics stage remove` replies with `"Lyrics stage removed."`, or `"There is no lyrics stage."` if there isn't one.

- [ ] **Step 1:** Implement the payload, `StageManager` (load on `ServerLifecycleEvents.SERVER_STARTED`, send on `ServerPlayConnectionEvents.JOIN`) and the commands. Confirm the exact 26.3 names (`Identifier`, `CustomPacketPayload`, `StreamCodec`, `Permissions`, the level's max build height accessor) against the Fabric API and Minecraft sources from `.\gradlew.bat genSources` before writing them.
- [ ] **Step 2:** Run `.\gradlew.bat build`. Expected: `BUILD SUCCESSFUL`, and all tests pass.
- [ ] **Step 3: Manual check:** run `.\gradlew.bat runServer` (accept the EULA in `run/eula.txt` only after telling the owner, and set `online-mode=false` in the dev `run/server.properties`), then `runClient` and connect to `localhost`. `/lyrics stage` shows the reply, and a temporary client log line prints the received stage. After a server restart and rejoin, the client still receives the same stage. `/lyrics stage remove` clears it.
- [ ] **Step 4:** Commit `feat(server): lyrics stage commands, saving and sync`.

### Task 8: Sky renderer, hide toggle and keybind

**Files:**
- Create: `src/client/java/dev/skylyrics/client/render/SkyLyricsRenderer.java`
- Create: `src/client/java/dev/skylyrics/client/mixin/…` plus `src/client/resources/skylyrics.client.mixins.json` (only if the 26.3 docs' approach requires a mixin; see Step 1)
- Create: `src/client/resources/assets/skylyrics/lang/en_us.json`
- Modify: `src/client/java/dev/skylyrics/client/SkyLyricsClient.java`, `src/main/resources/fabric.mod.json`

**Interfaces:**
- Consumes: `SkyLyricsClient.session().view(now)` (Task 6), `SkyLyricsClient.stage()` (Task 7), `ClientConfig` (Task 6), `Stage.visibleFrom` (Task 4).
- Produces: `SkyLyricsRenderer.register()`, plus the hidden flag `SkyLyricsClient.hidden()`.

What it draws (at the stage, rotated to `yawDeg`, upright, unlit and full-bright):
- **Size:** current-line glyph height is about 8 blocks × `textScale`, the next line is 0.6× and the previous line 0.6×.
- **Layout:** previous line above (at `dimColor`, fading out over 250 ms), current in the middle, next below at `dimColor`. If `showRomanized` is set and the line has one, the romanized line shows under the current line at 0.5×.
- **Word mode:** each word goes from `dimColor` to `currentColor` by its `wordProgress` (per-word color blend is enough. A sub-word sweep is optional polish). In line mode, the whole current line is at `currentColor`.
- **Fade-in:** the current line's alpha is multiplied by `enterAlpha`.
- **Special states:** `instrumental` shows a centered "♪" at `currentColor`. `fallbackText` is drawn as the current line.
- **Wrapping:** lines wider than 60 blocks wrap to two rows.
- **Depth:** depth-tested normally. With `alwaysVisible`, it uses the font's see-through display mode.
- **When it skips drawing:** when `hidden`, when there's no stage, or when `!stage.visibleFrom(player dimension, camera pos, maxDrawDistance)`.

- [ ] **Step 1:** Read the 26.3 world-rendering docs (`https://docs.fabricmc.net/develop/rendering/world`) and the genSources for `LevelRenderEvents`, `LevelExtractionEvents` and `Font#drawInBatch` in 26.3. Pick the hook that lets you draw text with a `MultiBufferSource` after terrain. Write down the chosen hook in a comment at the top of `SkyLyricsRenderer`.
- [ ] **Step 2:** Implement the renderer, the `/lyrics hide` client command (`ClientCommandRegistrationCallback`, which toggles and replies `"Sky lyrics hidden."` / `"Sky lyrics shown."`), and a keybind `key.skylyrics.toggle` (default unbound, category `skylyrics`) via `KeyMappingHelper`.
- [ ] **Step 3:** Run `.\gradlew.bat build`. Expected: SUCCESS.
- [ ] **Step 4: Manual check** (fake bridge + `runServer` + `runClient`), with screenshots for the owner: lyrics are legible from the placement spot, words light up in time, they're hidden when standing in a covered tunnel, visible through blocks with `alwaysVisible=true`, not drawn in the Nether, `/lyrics hide` toggles them, and there's no visible FPS drop (F3) compared with hidden.
- [ ] **Step 5:** Commit `feat(client): draw lyrics in the sky`.

### Task 9: Two-player end-to-end check and release jar

**Files:**
- Create: `README.md` (install: put the jar in `mods/` on the server and clients, with Fabric API. Usage: `/lyrics stage`, `/lyrics hide`, the config keys, and that Tunebox must be running)

- [ ] **Step 1:** Run two fake bridges (`--port 5544` and `--port 5545`), `runServer`, and two clients (the second with `bridgePort=5545` in its config and a different username). Both see the stage at the same spot, and each follows its own bridge's timing.
- [ ] **Step 2:** Run `.\gradlew.bat build`. Expected: SUCCESS, and every test passes. The jar is at `build/libs/skylyrics-1.0.0.jar`.
- [ ] **Step 3:** Commit `docs: README and release build`.
