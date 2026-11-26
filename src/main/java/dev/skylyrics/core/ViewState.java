package dev.skylyrics.core;

/**
 * What the sky shows at one moment. Lines are null when absent. {@code wordProgress}
 * has one 0..1 value per word of {@code current} in word mode, else it is empty.
 * {@code fallbackText} replaces the lines when there are no synced lyrics.
 */
public record ViewState(Line previous, Line current, Line next, float[] wordProgress, float enterAlpha,
		boolean instrumental, String fallbackText) {
	public static final ViewState EMPTY = new ViewState(null, null, null, new float[0], 0f, false, null);

	public boolean isEmpty() {
		return previous == null && current == null && next == null && !instrumental && fallbackText == null;
	}
}
