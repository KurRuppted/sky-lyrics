package dev.skylyrics.core;

import java.awt.Color;

/** Colors of the four glow layers around a sung word, from the tight bright core to the wide deep haze. */
public final class GlowPalette {
	public static final int DEFAULT_SUNG = 0xFFFFF3C4;
	private static final int[] GOLD = { 0xFFFFE08A, 0xFFFFC24D, 0xFFFFA52E, 0xFFFF9A1F };
	private static final float[] SATURATE = { 0.25f, 0.5f, 0.7f, 0.85f };
	private static final float[] DIM = { 1.0f, 0.97f, 0.94f, 0.9f };

	private GlowPalette() {
	}

	private static final int[] FESTIVE = { 0xFFFF4D5E, 0xFF5FE08A };

	/** Festive theme: sung words alternate red and green by word index. */
	public static int festive(int wordIndex) {
		return FESTIVE[Math.floorMod(wordIndex, FESTIVE.length)];
	}

	/** The approved gold glow for the default color; any other sung color keeps its hue and deepens outward. */
	public static int[] layers(int sungArgb) {
		if ((sungArgb | 0xFF000000) == DEFAULT_SUNG) {
			return GOLD.clone();
		}
		float[] hsb = Color.RGBtoHSB((sungArgb >> 16) & 255, (sungArgb >> 8) & 255, sungArgb & 255, null);
		int[] out = new int[4];
		for (int i = 0; i < 4; i++) {
			float s = hsb[1] + (1 - hsb[1]) * SATURATE[i] * (hsb[1] > 0.02f ? 1 : 0);
			float b = hsb[2] * DIM[i];
			out[i] = 0xFF000000 | (Color.HSBtoRGB(hsb[0], s, b) & 0xFFFFFF);
		}
		return out;
	}
}
