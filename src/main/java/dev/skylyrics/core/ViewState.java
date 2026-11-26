package dev.skylyrics.core;

/**
 * What the sky shows at one moment. Lines are null when absent. {@code wordProgress}
 * has one 0..1 value per word of {@code current} in word mode, else it is empty.
 * {@code fallbackText} replaces the lines when there are no synced lyrics.
 * {@code currentIndex} is the current line's position in the song, or -1 when there is no current line.
 */
public record ViewState(Line previous, Line current, Line next, float[] wordProgress, float enterAlpha,
		boolean instrumental, String fallbackText, int currentIndex) {
	public static final ViewState EMPTY = new ViewState(null, null, null, new float[0], 0f, false, null, -1);

	public boolean isEmpty() {
		return previous == null && current == null && next == null && !instrumental && fallbackText == null;
	}
}
