package dev.skylyrics.core.art;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

class BlurTest {
	@Test
	void spreadsAlphaAndKeepsSize() {
		BufferedImage img = new BufferedImage(21, 21, BufferedImage.TYPE_INT_ARGB);
		img.setRGB(10, 10, 0xFFFFFFFF);
		BufferedImage out = Blur.gaussianAlpha(img, 4f, 0xFFAA00);
		assertEquals(21, out.getWidth());
		assertEquals(21, out.getHeight());
		int center = out.getRGB(10, 10) >>> 24;
		int near = out.getRGB(12, 10) >>> 24;
		assertTrue(center < 255, "center not spread");
		assertTrue(near > 0, "neighbour got nothing");
		assertTrue(center >= near, "falloff wrong");
		assertEquals(0xFFAA00, out.getRGB(12, 10) & 0xFFFFFF);
	}

	@Test
	void zeroRadiusRecolorsOnly() {
		BufferedImage img = new BufferedImage(3, 3, BufferedImage.TYPE_INT_ARGB);
		img.setRGB(1, 1, 0x80FFFFFF);
		BufferedImage out = Blur.gaussianAlpha(img, 0f, 0x123456);
		assertEquals(0x80123456, out.getRGB(1, 1));
	}
}
