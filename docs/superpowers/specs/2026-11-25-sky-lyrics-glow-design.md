# Sky Lyrics: Glow Look, Themes and Personal Settings — Design

Date: 2026-11-25
Status: draft, awaiting approval
Builds on: `2026-11-25-sky-lyrics-design.md` (the mod as merged to `main`)

## Intent

The sky lyrics work, but they're drawn with Minecraft's pixel font and only change color. The owner wants them to look beautiful, "not pixels on a screen", so that when the whole server listens to Christmas music together the sky looks really nice.

Three parts:
1. **Soft glow look (the default):** smooth rounded letters, and each word warms up to a golden glow as it's sung. The owner picked this from browser mockups (option A, "Soft glow": Nunito Black, white unsung words, sung words cream-gold with a warm blurred glow and a subtle shadow).
2. **Festive theme (added after the glow):** elegant italic letters, sung words glowing red and green in turn, and snowflakes drifting around the lyrics (mockup option C).
3. **Personal settings commands:** each player can change their own size, colors and theme. They're saved on their own PC.

## Goals

- Letters look smooth at the sizes and distances players actually see, with no visible pixel stair-steps.
- A real soft glow around sung words, not a hard outline.
- Each word visibly lights up as it's sung, and lines change smoothly (cross-fade, not a pop).
- **Fog doesn't hide the lyrics.** They stay visible from far away, up to `maxDrawDistance`, and at low render distance. This fixes the open fog issue from the first review.
- Still hidden behind terrain by default (`alwaysVisible` still draws through blocks).
- No noticeable FPS cost: drawing a line's image happens off the render thread, at most once per lyric line.
- Commands:
  - `/lyrics size <0.25–4>`
  - `/lyrics color sung <color>`, `/lyrics color unsung <color>` (Minecraft color names with tab completion, or `#RRGGBB`)
  - `/lyrics color reset`
  - `/lyrics theme glow|festive`
  - All of them only affect the player who runs them, are saved in their client config, apply instantly, and confirm in chat.

## Non-goals

- No change to Tunebox, the bridge protocol, the stage, sync or timing logic.
- No per-word size bounce (that was mockup B).
- No server-wide forced theme. Each player picks their own.
- No custom fonts chosen by players. The two bundled fonts are enough.

## Anti-goals (would count as failure even if it technically works)

- Blurry, smeared or visibly low-resolution letters at normal viewing distance.
- Frame hitches when a new line appears.
- The glow looking like a hard sticker outline.
- Settings commands that only work for ops, or that change other players' view.

## Constraints

- Minecraft 26.3 + Fabric, as before. Java 25.
- **Fonts are bundled in the jar:** Nunito Black for glow and Playfair Display Bold Italic for festive. Both are SIL Open Font License, and their license text ships alongside them. They must be **static** font files at those exact weights, because Java2D can't select a weight from a variable font. The builder downloads them **once**, from each font's upstream repository (or instances them from the variable font with fonttools if no static file exists), and **commits** them under `src/client/resources/assets/skylyrics/fonts/` with the OFL text. There's no network fetch during builds.
- **Java2D (AWT) draws the line images.** It must run in headless-safe mode: only `BufferedImage`/`Graphics2D`/`Font.createFont`, never `Toolkit` or windows, so it can't clash with Minecraft's window on any OS. If AWT is unavailable, the mod falls back to today's vanilla-font renderer and logs a warning once.
- **Commands live on the server's `/lyrics` tree** and reach the player's game via a small S2C payload, the same pattern as `/lyrics hide`. A client-side `/lyrics` root would block `/lyrics stage` (proven in the first review).
- Players without the mod get "Sky Lyrics isn't installed on your game." for the personal commands.

## Approaches considered

| Approach | Trade-off | Verdict |
|---|---|---|
| **1. Draw each line to an image (Java2D: smooth font + real blur glow), hang it in the sky as textured quads** | Closest to the mockup. Light on performance (one image per line, made in the background). Slightly soft very close up, and depends on AWT. | **Chosen by owner** |
| 2. Smooth TTF through Minecraft's font system, glow faked by repeated faint copies | Least work, but Minecraft rasterizes TTF glyphs to small bitmaps (blurry or blocky when huge), and the fake glow reads as an outline. | Rejected |
| 3. Signed-distance-field text with a custom shader | Crisp at any size with a perfect glow, but by far the most work and risk on 26.3's new render system. | Rejected |

## Design

### Line images

For each lyric line (and the fallback title, "♪", next/previous lines), a **LineImage** is built off the render thread:
- Text is laid out into rows with the existing `SkyLayout.wrap`, using Java2D font widths, and the same `MAX_ROW_BLOCKS = 60` rule converted to image pixels. **Wrapping stays as it is (owner: "wrapping is fine").**
- **Resolution:** about 128 px of font size per current-line row (8 blocks tall at size 1, so 16 px per block). Previous/next lines use their own smaller images.
- **Three pieces per line:**
  - **base** (one image per line): the line in the unsung color (glow theme default: white at about 60% opacity), with a soft dark shadow (blurred, about 25% black, offset slightly down) so it reads against bright sky.
  - **lit letters** (one image per line, same size and positions as base): the line in the sung color (glow default `#FFF3C4` cream-gold), with no glow. Each word is lit by drawing only its own box from this image. Letters never overlap the neighbouring word, so a tight crop is clean.
  - **glow sprites** (one per word, packed into an atlas with each word's own padding): that word drawn in the glow color, as **four stacked blurs** matching the approved "Soft glow, closer up" mockup (`glow-v2`). Blur radii are about 13%, 35%, 74% and 130% of the font size, in colors `#FFE08A`, `#FFC24D`, `#FFA52E` and `#FF9A1F` (tight and bright to wide and deep). Add a faint dark drop shadow underneath so it holds up on a bright day sky. *(Owner: the first, subtler glow was hard to see; this stronger one "looks good".)* Each sprite has enough padding for its whole blur, so the glow fades to nothing at its own edges and spills softly over the spaces and neighbours without cutting their letters. *(Builder check: a glow cropped to the word box would end in a hard edge, the "sticker" anti-goal, so the glow is separate per word.)*
- **Word boxes:** for every word, its box in the base/lit images and its sprite's rect in the glow atlas, so the renderer can light words individually. Word boundaries come from `Line.displayWords()` (Tunebox's timed words when present).
- **Missing characters:** text is laid out in runs. Each run uses the theme font when it has every glyph, else Java's logical `SansSerif` font (which on Windows maps to system fonts covering Japanese, Chinese, Korean, symbols and "♪"). If neither can show a character, that line is drawn with the existing vanilla-font renderer (which falls back to unifont), and a warning is logged once per line. No large CJK font is bundled. *(Claude's call: keeps the jar small; non-Latin songs keep working.)*
- **Romanized line:** gets its own small LineImage, base layer only (no word lighting, since the protocol has no word timing for it), at 0.5× the current line's size, in the same font and look.
- **Cache:** keyed by text, scale tier, theme and colors. It holds the previous, current and next lines plus a few recent ones (LRU, about 8 entries). Textures are released when evicted, when leaving the world, and when settings change. The **next line is prepared ahead** as soon as it's known, so a line change never waits.

### Drawing in the world

- Each line is drawn as textured quads at the stage, using the existing placement, facing, `SkyLayout.stack` vertical anchoring and `pullInFactor`. The current line's first row stays on the stage point.
- **Word lighting:** the base layer is drawn as one quad per row. For each word, its glow sprite (behind) and its lit-letters box (in front) sit on top of the base, with alpha `wordGlow`:
  - It fades in over about 150 ms from the word's start (from `wordProgress`), and then stays lit.
  - In line-timing mode, the whole current line fades to lit together.
- **Line changes:** the new current line fades in over 250 ms (the existing `enterAlpha`), and the previous line fades out and drifts up slightly as it goes.
- **Render setup:** full-bright, alpha-blended, **no fog**, depth-tested (or see-through when `alwaysVisible`), drawn after translucent terrain so water and glass don't cut it out. The builder finds the 26.3 way to get a fog-free, depth-tested translucent textured pipeline, and spikes this first (see "Order of work").
- **Upload:** pixels go from `BufferedImage` to `NativeImage` to `DynamicTexture`, registered under `skylyrics:line/<n>`, on the render thread only.

### Themes

- **`glow` (default):**
  - Font: Nunito Black.
  - Unsung text: white at 60%, with a soft shadow.
  - Sung text: `#FFF3C4`, with the four-layer gold glow (`#FFE08A`, `#FFC24D`, `#FFA52E`, `#FF9A1F`).
- **`festive`:**
  - Font: Playfair Display Bold Italic.
  - Unsung text: warm white at 60%.
  - Sung words alternate between **red** (`#FF4D5E` glow and text) and **green** (`#5FE08A` glow and text), by word index.
  - **Snow:** client-side particles drift down in a box around the stage, about 2× the text's width, from slightly above the text to 30 blocks below it. Spawn rate is modest (about 8 per second near the stage). It only runs while lyrics are showing and the player is within draw distance. It uses Minecraft's snowflake particle if 26.3 has a suitable one, else a tiny white particle.
- **Custom colors override theme colors:**
  - `sung` sets the sung text color, and the four glow layers are derived from it (the same hue, going from lighter on the tight layer to deeper and more saturated on the wide one, like the gold defaults).
  - `unsung` sets the unsung text color.
  - In festive, a custom `sung` color replaces the red/green alternation.

### Commands and settings

| Command | Effect | Chat reply |
|---|---|---|
| `/lyrics size <number>` | `textScale`, clamped to 0.25–4 (Brigadier float argument with those bounds) | `Lyrics size set to 1.5.` |
| `/lyrics color sung <color>` | Sung color | `Sung lyrics color set to gold.` |
| `/lyrics color unsung <color>` | Unsung color | `Unsung lyrics color set to #FF66CC.` |
| `/lyrics color reset` | Clears custom colors (theme colors apply again) | `Lyrics colors reset.` |
| `/lyrics theme glow\|festive` | Theme | `Lyrics theme set to festive.` |

- `<color>` is one of Minecraft's 16 chat color names (with tab suggestions) or `#RRGGBB`. Anything else gets the error "Use a color name like gold, or a hex code like #FF66CC."
- The server validates arguments, then sends a `SettingsPayload` (a single change: size, sung, unsung, reset or theme) to that player only. The client applies it, saves the config, and replies in chat.
- **Client config changes:**
  - New `theme` (default `"glow"`).
  - `currentColor` and `dimColor` become nullable `sungColor` and `unsungColor` overrides, where null means "use the theme".
  - Old configs are read gracefully: their `currentColor` and `dimColor` are ignored, and the file is rewritten with the new fields.
- These commands are **not** gated by `opsOnly`.

### Addendum: scattered lines (owner picked mockup A after seeing the stacked layout in game)

The owner doesn't want a stacked "paragraph". Lines should appear "a bit randomly yet organized":
- **Only the current line is shown, each at its own spot around the stage.**
  - There are six fixed slots, in blocks from the stage point at textScale 1 (x right, y up): (0, 8), (−22, −4), (20, −1), (−12, −12), (14, 12), (0, −7).
  - All offsets scale with `/lyrics size`.
  - Line *n* of the song uses slot *n mod 6*, so consecutive lines never share a spot, and the same line always lands in the same place.
- The current line's first row is centred on its slot, and extra rows grow downward. Its romanized line sits just under it.
- The **previous line fades out at its own slot**, drifting up a little over 250 ms as the new one fades in at its slot.
- The **next line is no longer shown**, since it would clutter the scattered look. `showNext` stays in the config but is ignored by the glow renderer.
- The title fallback and "♪" use slot 0 (above the stage point).
- The pixel-font fallback renderer keeps the stacked layout.
- `ViewState` gains the current line's index in the song (−1 when there's no current line), so the renderer can pick slots.

### Addendum 2: walk mode (lyrics around each player)

The owner wants the lyrics close to the players, so they can walk past them:
- **Two modes, switched per player:** `/lyrics mode walk` (the new default) and `/lyrics mode sky` (the stage in the sky, as built). This uses the same personal-settings path as `/lyrics theme` (a new `SettingsPayload` kind, saved as `mode` in the client config). `/lyrics stage` still places the shared sky stage, for players in sky mode.
- **Where a phrase appears:** each time a new lyric line starts, it's placed in the world about **5 blocks ahead** of the player's eyes along their horizontal look direction. It's shifted **about 2 blocks to the side**, alternating, and isn't random: if the last phrase went left, this one goes right, and vice versa. It sits about 3.5 blocks above eye height (owner, after trying it at eye height), facing the player. *(Owner)*
- **Words appear one at a time:** a phrase starts empty, and each word pops in (a quick fade and grow, about 150 ms) as it's sung, with the glow. The words keep their place in the phrase, so it builds up into the full line. Songs with line timing only show the whole phrase at once. *(Owner: "words should show up individually, but be part of a phrase")*
- **Phrases stay put, with no fade:** once shown, a phrase stays where it is so players can walk past or through it. The current phrase glows. When the next line starts, the older phrase settles to plain fully visible text in the sung color, with no glow. *(Owner: no fade-out; settling the glow is Claude's call, so a trail of phrases isn't all glowing at once.)*
- **Disappearing:** a phrase is removed once the player is **more than 64 blocks** from it. *(Owner)*
- **Overlap:** a new phrase **replaces** an existing phrase only if it would overlap it (their boxes intersect). Otherwise every phrase stays. Standing still, the left and right phrases take turns being replaced. *(Owner)*
- **Size:** at `/lyrics size 1`, one row is about **0.6 blocks** tall and rows wrap at about **4.5 blocks** wide. `/lyrics size` scales both. The art is drawn at 64 px font size (half of sky mode), which is plenty at this distance and keeps memory low.
- **Limits:**
  - At most **2 phrases** are up per player (owner, after trying it): a new phrase removes the oldest.
  - Phrases are cleared on leaving the world, on changing dimension, and when switching mode.
  - Instrumental breaks ("♪") show nothing in walk mode.
  - Songs without synced lyrics show the title once, as a phrase, when the song starts.
- **Per player:** this is entirely client-side. Each player sees phrases placed around themselves from their own Tunebox (everyone hears the same song through the Tunebox group session), and players don't see each other's phrases. The server isn't involved beyond forwarding the `/lyrics mode` command.
- **Same look:** it uses the same art (glow or festive theme, `/lyrics color`), the fog-free depth-tested pipeline, and snow around the player in festive.

## Decided by the owner

- The soft glow look first, and festive as an option after.
- The glow strength from the `glow-v2` mockup. The font is Nunito Black (owner compared six fonts and kept it).
- Approach 1: per-line images with a real glow.
- Commands to change size and lyric colors. The current default letter size is fine.
- Wrapping is fine as it is.

## Claude's calls (owner can correct)

- **Fonts:** Nunito for glow, Playfair Display Italic for festive (both OFL, bundled).
- **Theme switching:** `/lyrics theme` switches themes per player, and glow is the default.
- **Color names:** Minecraft's 16 color names plus hex.
- **Glow color:** derived from the sung color instead of its own command.
- **Fog fix:** included in this work.
- **Fallback:** the vanilla-font renderer is kept if AWT is unavailable, and for lines with characters no available font can show.
- **Glow drawing:** the glow is a separate blurred sprite per word, so it never ends in a hard edge.
- **Missing characters:** text the theme font can't show uses Windows' system fonts (Japanese, Korean, symbols, "♪") instead of bundling a big font.
- **Romanized line:** it gets the smooth look but doesn't light up word by word.
- **Font files:** committed to the repo, so builds never need the internet.

## Order of work

1. **Personal settings commands** (size, color, theme) on today's renderer. Small, independently useful, and testable now.
2. **Render spike:** one fog-free, depth-tested textured quad in the sky from a `DynamicTexture`, checked in game. This settles the hardest unknown before building on it.
3. **LineImage builder** (pure Java2D, unit-testable for size, padding, word boxes and both layers) plus the cache and background preparation.
4. **Glow renderer:** base + per-word lit quads, fades, and replaces the vanilla text path (which is kept as the fallback).
5. **Festive theme:** font, red/green alternation, snow particles.
6. In-game check with the fake Tunebox and screenshots for the owner, including from far away and at low render distance.

## Left to the builder

- The exact 26.3 render pipeline or render type for fog-free translucent textured quads, and whether a mixin is needed.
- Exact blur implementation (a separable Gaussian on the alpha channel is fine), padding, and image size caps for very long lines.
- Particle type and spawn details for snow.
- Brigadier argument types and suggestion providers.
- Tests:
  - unit tests for color parsing, settings payload round-trip, config migration, LineImage geometry (word boxes cover each word, base and lit-letters images are the same size, each glow sprite's padding fits its blur, glyph fallback picks a font that can show the text), and the cache's eviction and ahead-of-time behavior
  - in-game screenshots for the look.
