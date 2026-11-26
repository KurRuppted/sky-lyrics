package dev.skylyrics.core.art;

import static org.junit.jupiter.api.Assertions.*;

import dev.skylyrics.core.GlowPalette;
import dev.skylyrics.core.Theme;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class LineArtTest {
	private static final float PX = 64f;

	private static LineSpec spec(List<String> words, int maxRowPx, boolean lit) {
		return new LineSpec(words, PX, maxRowPx, Theme.GLOW, GlowPalette.DEFAULT_SUNG, 0x9EFFFFFF, lit);
	}

	private static LineArt build(List<String> words, int maxRowPx, boolean lit) {
		return LineArtBuilder.build(spec(words, maxRowPx, lit), FontSet.load(Theme.GLOW)).orElseThrow();
	}

	@Test
	void layersSameSize() {
		LineArt a = build(List.of("and", "the", "whole", "town"), 4000, true);
		assertEquals(a.base().getWidth(), a.litLetters().getWidth());
		assertEquals(a.base().getHeight(), a.litLetters().getHeight());
		assertNotNull(a.glowAtlas());
	}

	@Test
	void wordBoxesCoverEachWordInOrder() {
		LineArt a = build(List.of("and", "the", "whole", "town"), 4000, true);
		assertEquals(4, a.words().size());
		assertEquals(1, a.rows());
		int lastX = -1;
		for (WordBox w : a.words()) {
			assertTrue(w.w() > 0 && w.h() > 0);
			assertTrue(w.x() > lastX, "boxes out of order");
			assertTrue(w.x() + w.w() <= a.base().getWidth());
			lastX = w.x();
		}
	}

	@Test
	void glowSpritePaddingFitsBlur() {
		LineArt a = build(List.of("glowing"), 4000, true);
		WordBox w = a.words().get(0);
		float spriteWidthInLinePx = w.glowW() / a.glowScale();
		assertTrue(spriteWidthInLinePx >= w.w() + 2 * 1.3f * PX - 4, "glow sprite too tight: " + spriteWidthInLinePx);
		assertTrue(w.glowY() + w.glowH() <= a.glowAtlas().getHeight());
	}

	@Test
	void wrapsLikeSkyLayout() {
		LineArt a = build(List.of("blocks", "of", "light", "across", "the", "sky"), 300, false);
		assertTrue(a.rows() > 1);
		assertTrue(a.words().stream().anyMatch(w -> w.row() == 1));
	}

	@Test
	void baseOnlyHasNoLitLayers() {
		LineArt a = build(List.of("next", "line"), 4000, false);
		assertNull(a.litLetters());
		assertNull(a.glowAtlas());
	}

	@Test
	void cjkUsesFallbackFont() {
		Optional<LineArt> a = assertDoesNotThrow(() -> LineArtBuilder.build(spec(List.of("夜空", "♪"), 4000, true), FontSet.load(Theme.GLOW)));
		a.ifPresent(art -> assertTrue(art.usedFallbackFont()));
	}

	@Test
	void emptyLineHasNoWords() {
		Optional<LineArt> a = LineArtBuilder.build(spec(List.of(), 4000, true), FontSet.load(Theme.GLOW));
		assertTrue(a.isEmpty() || a.get().words().isEmpty());
	}

	@Test
	void litPixelsAreGoldish() {
		LineArt a = build(List.of("gold"), 4000, true);
		long r = 0, b = 0, n = 0;
		BufferedImage img = a.glowAtlas();
		for (int y = 0; y < img.getHeight(); y++) {
			for (int x = 0; x < img.getWidth(); x++) {
				int p = img.getRGB(x, y);
				if ((p >>> 24) > 64) {
					r += (p >> 16) & 255;
					b += p & 255;
					n++;
				}
			}
		}
		assertTrue(n > 0, "no glow pixels");
		assertTrue(r > b, "glow is not warm");
	}

	@Test
	void festiveFontLoads() {
		assertTrue(LineArtBuilder.build(new LineSpec(List.of("snow"), PX, 4000, Theme.FESTIVE, GlowPalette.DEFAULT_SUNG, 0x9EFFFFFF, true),
				FontSet.load(Theme.FESTIVE)).isPresent());
		assertFalse(FontSet.load(Theme.FESTIVE).themeFontMissing());
		assertFalse(FontSet.load(Theme.GLOW).themeFontMissing());
	}

	@Test
	void festiveWordsAlternateColors() {
		LineSpec festive = new LineSpec(List.of("merry", "bright"), PX, 4000, Theme.FESTIVE, GlowPalette.DEFAULT_SUNG, 0x9EFFFFFF, true, true);
		LineArt a = LineArtBuilder.build(festive, FontSet.load(Theme.FESTIVE)).orElseThrow();
		int[] w0 = averageRgb(a.glowAtlas(), a.words().get(0));
		int[] w1 = averageRgb(a.glowAtlas(), a.words().get(1));
		assertTrue(w0[0] > w0[1], "first word should glow red");
		assertTrue(w1[1] > w1[0], "second word should glow green");
	}

	@Test
	void customSungColorBeatsFestiveAlternation() {
		LineSpec custom = new LineSpec(List.of("merry", "bright"), PX, 4000, Theme.FESTIVE, 0xFF5555FF, 0x9EFFFFFF, true, false);
		LineArt a = LineArtBuilder.build(custom, FontSet.load(Theme.FESTIVE)).orElseThrow();
		int[] w1 = averageRgb(a.glowAtlas(), a.words().get(1));
		assertTrue(w1[2] > w1[1], "custom blue should win over festive green");
	}

	private static int[] averageRgb(BufferedImage img, WordBox b) {
		long r = 0, g = 0, bl = 0, n = 0;
		for (int y = b.glowY(); y < b.glowY() + b.glowH(); y++) {
			for (int x = b.glowX(); x < b.glowX() + b.glowW(); x++) {
				int p = img.getRGB(x, y);
				if ((p >>> 24) > 64) {
					r += (p >> 16) & 255;
					g += (p >> 8) & 255;
					bl += p & 255;
					n++;
				}
			}
		}
		assertTrue(n > 0, "no glow pixels");
		return new int[] { (int) (r / n), (int) (g / n), (int) (bl / n) };
	}
}
