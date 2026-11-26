package dev.skylyrics.core.art;

/**
 * Where one word sits. {@code x, y, w, h} are in the base / lit-letters images (one text row tall);
 * {@code glowX..glowH} is the word's sprite in the glow atlas (atlas pixels, see {@link LineArt#glowScale()}).
 */
public record WordBox(int row, int x, int y, int w, int h, int glowX, int glowY, int glowW, int glowH) {
}
