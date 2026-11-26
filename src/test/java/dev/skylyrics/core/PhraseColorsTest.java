package dev.skylyrics.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PhraseColorsTest {
	private static final int GOLD = 0xFFFFC83D, WHITE = PhraseColors.PAST;

	@Test
	void currentWordGoldEarlierWordsWhite() {
		int[] c = PhraseColors.colors(4, new float[] { 1f, 1f, 0.5f, 0f }, true, GOLD, false);
		assertEquals(WHITE, c[0]);
		assertEquals(WHITE, c[1]);
		assertEquals(GOLD, c[2]);
	}

	@Test
	void lastStartedWordStaysGoldUntilTheNextStarts() {
		int[] c = PhraseColors.colors(3, new float[] { 1f, 1f, 0f }, true, GOLD, false);
		assertEquals(WHITE, c[0]);
		assertEquals(GOLD, c[1]);
	}

	@Test
	void olderPhrasesAreAllWhite() {
		assertArrayEquals(new int[] { WHITE, WHITE, WHITE }, PhraseColors.colors(3, null, false, GOLD, false));
	}

	@Test
	void lineTimedPhraseIsGoldWhileSung() {
		assertArrayEquals(new int[] { GOLD, GOLD }, PhraseColors.colors(2, new float[0], true, GOLD, false));
	}

	@Test
	void festiveCurrentWordAlternatesRedAndGreen() {
		int[] c = PhraseColors.colors(3, new float[] { 1f, 0.3f, 0f }, true, GOLD, true);
		assertEquals(WHITE, c[0]);
		assertEquals(GlowPalette.festive(1), c[1]);
	}
}
