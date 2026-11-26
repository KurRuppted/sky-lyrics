package dev.skylyrics.core;

/** Typewriter reveal for walk mode: a word types out letter by letter while it's sung. */
public final class Typing {
	/** Fraction of a word's sung time by which it is fully typed (so long held notes don't type slowly). */
	public static final float TYPED_BY = 0.6f;

	private Typing() {
	}

	/** How many chars of {@code word} to show at word progress {@code p} (0..1); never splits a surrogate pair. */
	public static int visibleChars(String word, float p) {
		int len = word.length();
		if (len == 0 || p <= 0f) {
			return 0;
		}
		int n = (int) Math.ceil(Math.min(1f, p / TYPED_BY) * len);
		n = Math.max(1, Math.min(len, n));
		if (n < len && Character.isHighSurrogate(word.charAt(n - 1))) {
			n++;
		}
		return n;
	}
}
