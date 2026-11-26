package dev.skylyrics.core;

/** ARGB color helpers for the sky text. */
public final class Colors {
	private Colors() {
	}

	/** Blends every channel, alpha included, from {@code from} to {@code to} by {@code t} (clamped to 0..1). */
	public static int blend(int from, int to, float t) {
		float c = Math.max(0f, Math.min(1f, t));
		int a = lerp(from >>> 24, to >>> 24, c);
		int r = lerp((from >> 16) & 255, (to >> 16) & 255, c);
		int g = lerp((from >> 8) & 255, (to >> 8) & 255, c);
		int b = lerp(from & 255, to & 255, c);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	/** Multiplies only the alpha channel by {@code factor} (clamped to 0..1). */
	public static int withAlpha(int argb, float factor) {
		int a = Math.round((argb >>> 24) * Math.max(0f, Math.min(1f, factor)));
		return (a << 24) | (argb & 0xFFFFFF);
	}

	private static int lerp(int a, int b, float t) {
		return Math.round(a + (b - a) * t);
	}
}
