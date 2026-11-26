package dev.skylyrics.core;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Color;
import org.junit.jupiter.api.Test;

class GlowPaletteTest {
	@Test
	void goldGivesSpecLayers() {
		assertArrayEquals(new int[] { 0xFFFFE08A, 0xFFFFC24D, 0xFFFFA52E, 0xFFFF9A1F }, GlowPalette.layers(0xFFFFF3C4));
	}

	@Test
	void otherColorKeepsHueAndDeepens() {
		int[] layers = GlowPalette.layers(0xFFFF5555);
		assertEquals(4, layers.length);
		float inHue = hsb(0xFFFF5555)[0];
		float lastBrightnessTimesWhiteness = Float.MAX_VALUE;
		for (int c : layers) {
			float[] h = hsb(c);
			float d = Math.abs(h[0] - inHue);
			assertTrue(Math.min(d, 1 - d) * 360 <= 10, "hue drift");
			float lightness = h[2] * (1 - h[1] / 2);
			assertTrue(lightness <= lastBrightnessTimesWhiteness + 1e-4, "lightness must not increase");
			lastBrightnessTimesWhiteness = lightness;
			assertEquals(0xFF, c >>> 24);
		}
	}

	private static float[] hsb(int argb) {
		return Color.RGBtoHSB((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, null);
	}

	@Test
	void festiveAlternates() {
		assertEquals(0xFFFF4D5E, GlowPalette.festive(0));
		assertEquals(0xFF5FE08A, GlowPalette.festive(1));
		assertEquals(0xFFFF4D5E, GlowPalette.festive(2));
	}
}
