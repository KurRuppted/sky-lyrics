package dev.skylyrics.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class LineTest {
	@Test
	void displayWordsComeFromTimedWordsWhenPresent() {
		// Tunebox leaves background vocals out of the timed words but keeps them in the text.
		Line l = new Line(0, 1000, "I'm leaving (leaving)",
				List.of(new Word(0, 400, "I'm"), new Word(400, 1000, "leaving")), null, null);
		assertEquals(List.of("I'm", "leaving"), l.displayWords());
	}

	@Test
	void displayWordsSplitTextWhenNoTiming() {
		assertEquals(List.of("hello", "big", "world"), new Line(0, 1, "  hello  big world ", List.of(), null, null).displayWords());
	}

	@Test
	void blankLineHasNoWords() {
		assertEquals(List.of(), new Line(0, 1, "   ", List.of(), null, null).displayWords());
	}
}
