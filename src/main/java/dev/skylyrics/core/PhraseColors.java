package dev.skylyrics.core;

/**
 * Walk-mode word colors: the word being sung right now is in the sung color (gold by default, or
 * festive red/green), words already sung turn white, and older phrases are all white.
 */
public final class PhraseColors {
	public static final int PAST = 0xFFFFFFFF;

	private PhraseColors() {
	}

	/**
	 * @param wordProgress per-word 0..1 progress of the live phrase (empty for line-timed lines); ignored when not live
	 * @param live whether this is the phrase being sung now
	 */
	public static int[] colors(int count, float[] wordProgress, boolean live, int sungArgb, boolean festive) {
		int[] c = new int[count];
		java.util.Arrays.fill(c, PAST);
		if (!live) {
			return c;
		}
		if (wordProgress == null || wordProgress.length != count) {
			for (int i = 0; i < count; i++) {
				c[i] = festive ? GlowPalette.festive(i) : sungArgb;
			}
			return c;
		}
		int current = -1;
		for (int i = 0; i < count; i++) {
			if (wordProgress[i] > 0f) {
				current = i;
			}
		}
		for (int i = current; i < count && i >= 0; i++) {
			c[i] = festive ? GlowPalette.festive(i) : sungArgb;
		}
		return c;
	}
}
