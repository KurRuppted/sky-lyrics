package dev.skylyrics.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class TypingTest {
	@Test
	void notStartedShowsNothing() {
		assertEquals(0, Typing.visibleChars("glowing", 0f));
	}

	@Test
	void typesLetterByLetterAsTheWordIsSung() {
		assertEquals(1, Typing.visibleChars("glowing", 0.01f), "the first letter appears as soon as the word starts");
		int a = Typing.visibleChars("glowing", 0.2f), b = Typing.visibleChars("glowing", 0.4f);
		assertTrue(a > 1 && b > a && b < 7, a + " then " + b);
	}

	@Test
	void finishedBeforeTheWordEnds() {
		assertEquals(7, Typing.visibleChars("glowing", Typing.TYPED_BY));
		assertEquals(7, Typing.visibleChars("glowing", 1f));
	}

	@Test
	void handlesEmptyAndSurrogatePairs() {
		assertEquals(0, Typing.visibleChars("", 0.5f));
		String note = "a🎵b"; // a, emoji (2 chars), b
		int n = Typing.visibleChars(note, 0.5f);
		assertFalse(Character.isHighSurrogate(note.charAt(n - 1)), "never cuts an emoji in half");
	}
}
