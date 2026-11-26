package dev.skylyrics.core.art;

import dev.skylyrics.core.Theme;
import java.util.List;

/**
 * Everything that decides how one line looks; equal specs give identical art, so it is the cache key.
 * {@code lit = false} builds the base layer only (side lines, romanized line, title, music note).
 */
public record LineSpec(List<String> words, float fontPx, int maxRowPx, Theme theme, int sungArgb, int unsungArgb, boolean lit) {
	public LineSpec {
		words = List.copyOf(words);
	}
}
