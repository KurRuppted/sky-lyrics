package dev.skylyrics.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class ColorNamesTest {
	@Test
	void parsesNames() {
		assertEquals(OptionalInt.of(0xFFFFAA00), ColorNames.parse("gold"));
		assertEquals(OptionalInt.of(0xFFFFAA00), ColorNames.parse("GOLD"));
		assertEquals(OptionalInt.of(0xFFFF55FF), ColorNames.parse("light_purple"));
		assertEquals(16, ColorNames.NAMES.size());
	}

	@Test
	void parsesHex() {
		assertEquals(OptionalInt.of(0xFFFF66CC), ColorNames.parse("#FF66CC"));
		assertEquals(OptionalInt.of(0xFFFF66CC), ColorNames.parse("#ff66cc"));
	}

	@Test
	void rejectsBadInput() {
		for (String bad : new String[] { "#12345", "purple", "", "  ", "FF66CC", "#GG0000", null }) {
			assertTrue(ColorNames.parse(bad).isEmpty(), String.valueOf(bad));
		}
	}

	@Test
	void describeRoundTrips() {
		assertEquals("gold", ColorNames.describe(0xFFFFAA00));
		assertEquals("#FF66CC", ColorNames.describe(0xFFFF66CC));
	}
}
