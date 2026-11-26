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

	/**
	 * The words to lay out, one per entry of word progress: the timed words when there are any
	 * (their text can differ from {@code text}, e.g. without background vocals), else {@code text} split on spaces.
	 */
	public List<String> displayWords() {
		if (!words.isEmpty()) {
			return words.stream().map(Word::text).toList();
		}
		return splitWords(text);
	}

	/** Splits text on whitespace, ignoring leading, trailing and repeated spaces. */
	public static List<String> splitWords(String text) {
		String t = text == null ? "" : text.trim();
		return t.isEmpty() ? List.of() : List.of(t.split("\\s+"));
	}
}
