package dev.skylyrics.core.art;

import java.awt.image.BufferedImage;
import java.util.List;

/**
 * The pictures for one lyric line.
 * <ul>
 * <li>{@code base}: the whole line unsung, with a soft shadow.</li>
 * <li>{@code litLetters}: the same layout in the sung color (null for base-only lines).</li>
 * <li>{@code glowAtlas}: one blurred glow sprite per word, stored at {@code glowScale} resolution (null for base-only lines).</li>
 * </ul>
 * {@code padPx} is the margin around the text in base/lit; the text's first row starts at {@code padPx}.
 */
public record LineArt(BufferedImage base, BufferedImage litLetters, BufferedImage glowAtlas, float glowScale,
		List<WordBox> words, int rows, float rowHeightPx, float padPx, boolean usedFallbackFont) {
	public LineArt {
		words = List.copyOf(words);
	}
}
