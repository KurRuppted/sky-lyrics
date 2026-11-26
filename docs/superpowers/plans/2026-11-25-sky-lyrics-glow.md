# Sky Lyrics Glow, Themes and Settings Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans (owner chose Native) to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the pixel-font sky lyrics with smooth Nunito Black text whose words light up with a strong golden glow. Add a festive theme, and per-player `/lyrics size|color|theme` commands.

**Architecture:**
- **Line art:** each lyric line is rendered off-thread with Java2D into three pieces (base image, lit-letters image, per-word glow atlas). Those are uploaded as `DynamicTexture`s and drawn as textured quads at the stage. The drawing uses a custom fog-free, depth-tested pipeline built on vanilla's `core/position_tex_color` shader, which has no fog code.
- **Settings commands:** they live on the server `/lyrics` tree and reach only the caller's game through a `SettingsPayload`.
- **Testable code:** pure logic (colors, themes, settings, line-art geometry, cache) lives in `dev.skylyrics.core` and is unit-tested.

**Tech Stack:** Java 25, Fabric Loom 1.19, Minecraft 26.3, Fabric API 0.166.2+26.3, Java2D (headless-safe), JUnit 5.

**Spec:** `docs/superpowers/specs/2026-11-25-sky-lyrics-glow-design.md` (builds on `2026-11-25-sky-lyrics-design.md`)

## Global Constraints

- **Fonts:** Nunito **Black** for glow, Playfair Display **Bold Italic** for festive. Both are static TTFs, committed under `src/main/resources/assets/skylyrics/fonts/` with `OFL.txt`. They're there (not in `src/client`) so core tests can load them.
- **Java2D:** only `BufferedImage`, `Graphics2D` and `Font.createFont`. Never `Toolkit` or windows.
- **Glow default:**
  - Sung text `#FFF3C4`.
  - Four blur layers with radii 13%, 35%, 74% and 130% of the font px, in colors `#FFE08A`, `#FFC24D`, `#FFA52E` and `#FF9A1F`.
  - A faint dark drop shadow under it.
  - Unsung text is white at 62% alpha with a soft dark shadow.
- **Festive:** sung words alternate red `#FF4D5E` and green `#5FE08A` (text and glow) by word index, unless a custom sung color is set. Snow particles fall around the stage.
- **Commands:**
  - `/lyrics size <0.25..4>`
  - `/lyrics color sung|unsung <name|#RRGGBB>`
  - `/lyrics color reset`
  - `/lyrics theme glow|festive`
  - They're not gated by `opsOnly`. Replies use exactly the spec's wording.
- **Layout:**
  - Wrapping stays at 60 blocks per row.
  - The current line's first row stays on the stage point (`SkyLayout.stack`).
  - Word lighting fades in over 150 ms. A new line fades in over 250 ms (`enterAlpha`).
- **Resolution:** 128 px font size per current-line row at textScale 1. Side lines are drawn at 0.6×, and romanized at 0.5×.
- **Fallback:** the vanilla `SkyLyricsRenderer` path is used if AWT is unavailable, or a line can't be shown by any font.
- **No in-game launches without the owner's go-ahead.** Owner said "lets start working on it", so in-game checks at the end of Tasks 4 and 6 use the already-open test client workflow: ask the owner to close or reopen, and read screenshots they send.

## Review Focus

1. **Long lines and odd text** (empty strings, lone emoji, CJK, "♪"): never throw on the art thread. Fallback font or vanilla path is used. Tested in Task 3 (`LineArtTest.cjkUsesFallbackFont`, `LineArtTest.emptyLineHasNoWords`).
2. **Settings changed mid-song:** the cache invalidates and lines rebuild with the new color, size or theme. Nothing old leaks (old textures released). Tested in Task 3 (`LineArtCacheTest.keyIncludesSettings`) and Task 4.
3. **Leaving the world or disconnecting:** all line textures are released, and the background executor stays idle. Tested in Task 3 (`LineArtCacheTest.clearReleasesAll`).
4. **Old config files** with `currentColor`/`dimColor`: they load without error and are rewritten with the new fields. Tested in Task 1 (`ClientConfigTest.migratesOldColorFields`).
5. **Invalid command input** (`#12345`, `purple`, `size 9`): clear error, and nothing is sent. Tested in Task 1 (`ColorNamesTest`) and Task 2 (`LyricsCommandsTest`).

---

### Task 1: Colors, themes and client settings (core)

**Files:**
- Create: `src/main/java/dev/skylyrics/core/ColorNames.java`, `Theme.java`, `GlowPalette.java`
- Modify: `src/main/java/dev/skylyrics/core/ClientConfig.java`
- Test: `ColorNamesTest`, `GlowPaletteTest`, and the existing `ClientConfigTest` (updated)

**Interfaces:**
- Produces:
  - `ColorNames.parse(String) → OptionalInt` (opaque `0xFFRRGGBB`; accepts the 16 chat names case-insensitively and `#RRGGBB`)
  - `ColorNames.describe(int argb) → String` (the name if it matches one, else `#RRGGBB`)
  - `ColorNames.NAMES` (`List<String>`, for suggestions)
- Produces: `enum Theme { GLOW, FESTIVE }`, with `id()` (lowercase), `static Optional<Theme> byId(String)` and `String fontResource()` (`/assets/skylyrics/fonts/Nunito-Black.ttf`, `/assets/skylyrics/fonts/PlayfairDisplay-BoldItalic.ttf`).
- Produces: `GlowPalette.layers(int sungArgb) → int[4]` (tight to wide). Gold `0xFFFFF3C4` returns exactly the four spec colors. Any other color keeps its hue, with lightness going down and saturation going up across the layers.
- Produces: `ClientConfig(int bridgePort, float textScale, String theme, Integer sungColor, Integer unsungColor, boolean showPrevious, boolean showNext, boolean showRomanized, boolean alwaysVisible, double maxDrawDistance)`, plus:
  - `Theme themeOrDefault()`
  - `int sungArgb()` and `int unsungArgb()` (custom color, or the theme default: glow sung `0xFFFFF3C4`, unsung `0x9EFFFFFF`)
  - `ClientConfig withTextScale(float)`, `withSung(Integer)`, `withUnsung(Integer)`, `withTheme(Theme)`
  - `static void save(Path, ClientConfig)`
  - `load` drops unknown old fields (`currentColor`, `dimColor`) and rewrites the file when it finds them.

- [ ] **Step 1:** Write the failing tests:
  - `ColorNamesTest`: `parsesNames` (gold is `0xFFFFAA00`, case-insensitive), `parsesHex`, `rejectsBadInput` (`#12345`, `purple`, `""`, `null`), `describeRoundTrips`.
  - `GlowPaletteTest`: `goldGivesSpecLayers`, `otherColorKeepsHueAndDeepens` (red `0xFFFF5555`: every layer's hue is within 10° of the input, and lightness doesn't increase from layer to layer).
  - `ClientConfigTest`: update the defaults assertions to the new record, plus `migratesOldColorFields` (a file with `currentColor`/`dimColor` loads, and the rewritten file has `theme` and no `currentColor`), `saveRoundTrips`, and `defaultSungAndUnsungClearlyDifferent` (kept, using `sungArgb`/`unsungArgb`).
- [ ] **Step 2:** Run `./gradlew test`. Expected: compile FAIL.
- [ ] **Step 3:** Implement. Update callers of `currentColor()`/`dimColor()` in `SkyLyricsRenderer` to `sungArgb()`/`unsungArgb()`.
- [ ] **Step 4:** Run `./gradlew build`. Expected: all tests PASS.
- [ ] **Step 5:** Commit `feat(core): colors, themes and per-player settings`.

### Task 2: Settings commands and payload

**Files:**
- Create: `src/main/java/dev/skylyrics/net/SettingsPayload.java`
- Modify: `LyricsCommands.java`, `SkyLyrics.java` (register the payload), `SkyLyricsClient.java` (receive, apply, save, reply)
- Test: `LyricsCommandsTest` (extended), `SettingsPayloadTest`

**Interfaces:**
- Produces: `record SettingsPayload(Kind kind, float size, int color, String theme) implements CustomPacketPayload`, where `enum Kind { SIZE, SUNG, UNSUNG, RESET, THEME }`. It has `TYPE` (`skylyrics:settings`) and `CODEC`.
- Produces: `SkyLyricsClient.applySettings(SettingsPayload) → Component` (the chat reply). It updates `config`, saves it, and calls `LyricsArt.invalidate()` (a no-op until Task 4).
- Replies (client side):
  - `Lyrics size set to <n>.` (formatted with `%s` of the float, trailing `.0` trimmed)
  - `Sung lyrics color set to <describe>.`
  - `Unsung lyrics color set to <describe>.`
  - `Lyrics colors reset.`
  - `Lyrics theme set to <id>.`
- Server errors:
  - a bad color gives `Use a color name like gold, or a hex code like #FF66CC.`
  - no mod on the player's game gives `Sky Lyrics isn't installed on your game.`

- [ ] **Step 1:** Write the failing tests:
  - `LyricsCommandsTest.settingsSubcommandsParse`: `lyrics size 1.5`, `lyrics color sung gold`, `lyrics color unsung #FF66CC`, `lyrics color reset`, `lyrics theme festive` all parse fully.
  - `LyricsCommandsTest.sizeOutOfRangeRejected`: `lyrics size 9` has parse exceptions, or an unparsed remainder.
  - `SettingsPayloadTest.roundTripsEveryKind`
- [ ] **Step 2:** Run `./gradlew test`. Expected: FAIL.
- [ ] **Step 3:** Implement. Color uses a greedy string argument parsed with `ColorNames.parse` in the executor, with suggestions from `ColorNames.NAMES`. Theme uses literals `glow` and `festive`. Size uses `FloatArgumentType.floatArg(0.25f, 4f)`.
- [ ] **Step 4:** Run `./gradlew build`. Expected: PASS.
- [ ] **Step 5:** Commit `feat: /lyrics size, color and theme commands`.

### Task 3: Line art (Java2D) and cache (core)

**Files:**
- Create: `src/main/resources/assets/skylyrics/fonts/Nunito-Black.ttf`, `PlayfairDisplay-BoldItalic.ttf` and `OFL.txt` (downloaded once from upstream static builds, which needs the owner's OK for the download)
- Create: `src/main/java/dev/skylyrics/core/art/LineSpec.java`, `LineArt.java`, `LineArtBuilder.java`, `Blur.java`, `FontSet.java`, `LineArtCache.java`
- Test: `LineArtTest`, `BlurTest`, `LineArtCacheTest`

**Interfaces:**
- `record LineSpec(List<String> words, float fontPx, int maxRowPx, Theme theme, int sungArgb, int unsungArgb, boolean lit /* false = base only (side lines, romanized) */)`
- `record WordBox(int row, int x, int y, int w, int h, int glowX, int glowY, int glowW, int glowH)`. The first box is in the base/lit image, and the glow rect is in the atlas.
- `record LineArt(BufferedImage base, BufferedImage litLetters /* null if !lit */, BufferedImage glowAtlas /* null if !lit */, List<WordBox> words, int rows, float rowHeightPx, float padPx, boolean usedFallbackFont)`
- `LineArtBuilder.build(LineSpec, FontSet) → Optional<LineArt>`. It's empty when no available font can show the text.
- `FontSet.load(Theme) → FontSet`, with `Font fontFor(String text, float px)` (the theme font if `canDisplayUpTo(text) == -1`, else `SansSerif` bold if that can, else null).
- `Blur.gaussianAlpha(BufferedImage, float radius) → BufferedImage` (separable, alpha only).
- `LineArtCache(int capacity, Executor, Function<LineSpec, Optional<LineArt>>, Consumer<LineArt> onEvict)`. It has:
  - `Optional<LineArt> get(LineSpec)` (requests a build if missing, and never blocks)
  - `void prefetch(LineSpec)`
  - `void clear()` (evicts all)

- [ ] **Step 1:** Write the failing tests:
  - `LineArtTest`:
    - `layersSameSize`
    - `wordBoxesCoverEachWordInOrder` (x is non-decreasing within a row, and widths are > 0)
    - `glowSpritePaddingFitsBlur` (glowW ≥ w + 2 × 1.3 × fontPx)
    - `wrapsLikeSkyLayout` (6 long words with a small maxRowPx give > 1 row)
    - `baseOnlyHasNoLitLayers`
    - `cjkUsesFallbackFont`: `List.of("夜空")` builds with `usedFallbackFont` true, or is empty if the OS has no CJK font. Assert it doesn't throw.
    - `emptyLineHasNoWords`
    - `litPixelsAreGoldish` (the average color of opaque lit pixels has R > B)
  - `BlurTest.spreadsAlphaAndKeepsSize`
  - `LineArtCacheTest`:
    - `buildsOffThreadAndReturnsWhenReady` (with a direct executor)
    - `evictsLeastRecentlyUsed` (capacity 2, onEvict called)
    - `keyIncludesSettings` (the same words with a different sung color are a different entry)
    - `clearReleasesAll`
- [ ] **Step 2:** Run `./gradlew test`. Expected: FAIL.
- [ ] **Step 3:** Download the fonts (owner OK), then implement. Set `System.setProperty("java.awt.headless","true")` in `FontSet` static init only if the property is unset.
- [ ] **Step 4:** Run `./gradlew build`. Expected: PASS. Write a sample PNG of the base + lit + glow composite to the scratchpad from a throwaway main, and look at it.
- [ ] **Step 5:** Commit `feat(core): glowing line art with Java2D`.

### Task 4: Fog-free textured pipeline and glow renderer

**Files:**
- Create: `src/client/java/dev/skylyrics/client/render/GlowPipeline.java`, `LineTextures.java`, `GlowRenderer.java`
- Modify: `SkyLyricsRenderer.java` (becomes the fallback; its `register` dispatches), `SkyLyricsClient.java` (clear textures on disconnect)

**Interfaces:**
- `GlowPipeline.renderType(Identifier texture, boolean seeThrough) → RenderType`. It uses a `RenderPipeline` with `core/position_tex_color` (no fog), the `POSITION_TEX_COLOR` QUADS format, translucent blend, no depth write, and depth test on (off when seeThrough). It's built via `RenderType.create`/`RenderSetup.builder` (check the exact 26.3 builder names in genSources first).
- `LineTextures.texture(LineArt, Layer layer) → Identifier`, where `enum Layer { BASE, LIT, GLOW }`. It uploads lazily on the render thread, and `release(LineArt)` frees the textures (wired as the cache's `onEvict`, called on the render thread).
- `GlowRenderer.render(LevelRenderContext)`, which draws through `submitCustomGeometry`:
  - base quads per row
  - per word: the glow sprite quad, then the lit-letters quad, each with alpha `clamp((pos − word.startMs)/150)` (in line mode, the whole line uses `enterAlpha`)
  - previous line fading out over 250 ms and drifting up 0.3 rows
  - while art isn't ready yet, draw nothing for that line (never block)

- [ ] **Step 1:** Implement the pipeline. Spike check: run the build, then ask the owner to relaunch the test client, place a stage, and send a screenshot. **Expected:** smooth glowing text in the sky, and no fog fading at render distance 4.
- [ ] **Step 2:** Implement `LineTextures` and `GlowRenderer`, and route `SkyLyricsRenderer.register()` to `GlowRenderer` when `FontSet` loaded, else the old path.
- [ ] **Step 3:** Run `./gradlew build`. Expected: PASS (all unit tests).
- [ ] **Step 4:** In-game check with the owner, from screenshots:
  - words glow in turn
  - lines cross-fade
  - `/lyrics color sung aqua` changes the glow
  - `/lyrics size 2` doubles the size
  - it's hidden in a tunnel
  - it's visible at render distance 4
- [ ] **Step 5:** Commit `feat(client): smooth glowing sky lyrics`.

### Task 5: Festive theme

**Files:** modify `LineArtBuilder` (per-word alternate colors when `theme == FESTIVE` and there's no custom sung color), and create `src/client/java/dev/skylyrics/client/render/SnowEffect.java`.

**Interfaces:** `GlowPalette.festive(int wordIndex) → int` (red or green). `SnowEffect.tick(Minecraft, Stage, float textWidthBlocks)` spawns about 8 particles per second in a box 2× the text width, from 4 blocks above the text to 30 below, while lyrics are showing and the player is within draw distance.

- [ ] **Step 1:** Write the failing tests: `GlowPaletteTest.festiveAlternates` and `LineArtTest.festiveWordsAlternateColors` (word 0's lit pixels are mostly red, and word 1's are mostly green).
- [ ] **Step 2:** Run the tests. Expected: FAIL.
- [ ] **Step 3:** Implement. For the particle, use a vanilla snow particle (check `ParticleTypes` in 26.3, e.g. `SNOWFLAKE`, and fall back to `END_ROD` tinted is not possible, so use `WHITE_ASH`).
- [ ] **Step 4:** Run `./gradlew build`. Expected: PASS. Then an in-game screenshot with `/lyrics theme festive`.
- [ ] **Step 5:** Commit `feat: festive theme with snow`.

### Task 6: README and final check

- [ ] **Step 1:** Update the README: the commands table (size, color, theme), the config keys (`theme`, `sungColor`, `unsungColor`) and the fonts' license note.
- [ ] **Step 2:** Run `./gradlew clean build`. Expected: SUCCESS, all tests pass.
- [ ] **Step 3:** Commit `docs: glow, themes and settings`.
