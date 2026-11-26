package dev.skylyrics.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ColorsTest {
	@Test
	void blendEnds() {
		assertEquals(0x99FFFFFF, Colors.blend(0x99FFFFFF, 0xFFFF0000, 0f));
		assertEquals(0xFFFF0000, Colors.blend(0x99FFFFFF, 0xFFFF0000, 1f));
	}

	@Test
	void blendHalfway() {
		assertEquals(0x80804020, Colors.blend(0x00000000, 0xFFFF8040, 0.5f) | 0);
	}

	@Test
	void blendClampsProgress() {
		assertEquals(0xFFFF0000, Colors.blend(0x99FFFFFF, 0xFFFF0000, 7f));
	}

	@Test
	void withAlphaScalesOnlyAlpha() {
		assertEquals(0x80123456, Colors.withAlpha(0xFF123456, 0.5f));
		assertEquals(0x00123456, Colors.withAlpha(0xFF123456, -1f));
		assertEquals(0x99123456, Colors.withAlpha(0x99123456, 1f));
	}
}
