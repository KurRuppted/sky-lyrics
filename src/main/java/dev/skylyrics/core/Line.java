package dev.skylyrics.core;

import java.util.List;

/**
 * One lyric line. {@code words} is empty when the source has no word timing.
 * {@code romanized} and {@code translated} are null when not available.
 */
public record Line(long startMs, long endMs, String text, List<Word> words, String romanized, String translated) {
	public Line {
		words = words == null ? List.of() : List.copyOf(words);
	}
}
