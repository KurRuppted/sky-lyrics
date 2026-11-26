package dev.skylyrics.core.art;

import dev.skylyrics.core.Theme;
import java.util.List;

/**
 * Everything that decides how one line looks; equal specs give identical art, so it is the cache key.
 * {@code lit = false} builds the base layer only (side lines, romanized line).
 * {@code alternate} makes sung words alternate festive red and green instead of using {@code sungArgb}.
 */
public record LineSpec(List<String> words, float fontPx, int maxRowPx, Theme theme, int sungArgb, int unsungArgb, boolean lit,
		boolean alternate) {
	public LineSpec {
		words = List.copyOf(words);
	}

	public LineSpec(List<String> words, float fontPx, int maxRowPx, Theme theme, int sungArgb, int unsungArgb, boolean lit) {
		this(words, fontPx, maxRowPx, theme, sungArgb, unsungArgb, lit, false);
	}
}
