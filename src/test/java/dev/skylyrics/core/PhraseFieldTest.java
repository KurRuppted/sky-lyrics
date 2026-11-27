package dev.skylyrics.core;

import static org.junit.jupiter.api.Assertions.*;

import dev.skylyrics.core.PhraseField.Phrase;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PhraseFieldTest {
	private static final double W = 3, H = 0.6;

	@Test
	void firstPhraseGoesAheadToTheLeftAndAboveEyeHeight() {
		PhraseField f = new PhraseField();
		// Facing south (+Z): ahead is +Z, the player's left is east (+X).
		Phrase p = f.show("t1#0", 0, 64, 0, 0f, W, H).orElseThrow();
		assertEquals(PhraseField.AHEAD, p.z(), 1e-6);
		assertEquals(PhraseField.SIDE, p.x(), 1e-6);
		assertEquals(64 + 3.5, p.y(), 1e-6, "about 3-4 blocks above eye height");
		assertTrue(p.left());
		assertEquals(-180f, p.yawDeg(), 1e-4, "faces back at the player");
	}

	@Test
	void phraseGoesTheChosenDistanceAhead() {
		PhraseField f = new PhraseField();
		Phrase p = f.show("t1#0", 0, 64, 0, 0f, W, H, 18).orElseThrow();
		assertEquals(18, p.z(), 1e-6);
		assertEquals(PhraseField.SIDE, p.x(), 1e-6);
	}

	@Test
	void sidesAlternate() {
		PhraseField f = new PhraseField();
		Phrase a = f.show("t1#0", 0, 64, 0, 0f, W, H).orElseThrow();
		Phrase b = f.show("t1#1", 0, 64, 100, 0f, W, H).orElseThrow();
		Phrase c = f.show("t1#2", 0, 64, 200, 0f, W, H).orElseThrow();
		assertTrue(a.left());
		assertFalse(b.left());
		assertEquals(-PhraseField.SIDE, b.x(), 1e-6);
		assertTrue(c.left());
	}

	@Test
	void sameLineIsShownOnce() {
		PhraseField f = new PhraseField();
		assertTrue(f.show("t1#0", 0, 64, 0, 0f, W, H).isPresent());
		assertEquals(Optional.empty(), f.show("t1#0", 0, 64, 3, 0f, W, H));
		assertEquals(1, f.phrases().size());
	}

	@Test
	void standingStillReplacesOnlyTheOverlappingPhrase() {
		PhraseField f = new PhraseField();
		Phrase first = f.show("t1#0", 0, 64, 0, 0f, W, H).orElseThrow();
		Phrase second = f.show("t1#1", 0, 64, 0, 0f, W, H).orElseThrow();
		assertEquals(2, f.phrases().size(), "left and right don't overlap");
		Phrase third = f.show("t1#2", 0, 64, 0, 0f, W, H).orElseThrow();
		assertEquals(2, f.phrases().size());
		assertFalse(f.phrases().contains(first), "the new left phrase replaced the old left one");
		assertTrue(f.phrases().contains(second));
		assertTrue(f.phrases().contains(third));
	}

	@Test
	void walkingKeepsOnlyTheTwoNewest() {
		PhraseField f = new PhraseField();
		for (int i = 0; i < 5; i++) {
			f.show("t1#" + i, 0, 64, i * 10, 0f, W, H);
		}
		assertEquals(2, f.phrases().size());
		assertEquals(List.of("t1#3", "t1#4"), f.phrases().stream().map(Phrase::key).toList());
	}

	@Test
	void phrasesFarAwayDisappear() {
		PhraseField f = new PhraseField();
		f.show("t1#0", 0, 64, 0, 0f, W, H);
		f.forgetFarFrom(0, 64, 60);
		assertEquals(1, f.phrases().size(), "about 50 blocks away is kept");
		f.forgetFarFrom(0, 64, 75);
		assertEquals(0, f.phrases().size(), "about 65 blocks away is removed");
	}

	@Test
	void atMostTwoPhrasesAreUp() {
		assertEquals(2, PhraseField.MAX);
	}

	@Test
	void latestAndClear() {
		PhraseField f = new PhraseField();
		f.show("t1#0", 0, 64, 0, 0f, W, H);
		Phrase b = f.show("t1#1", 0, 64, 10, 0f, W, H).orElseThrow();
		assertEquals(b, f.latest().orElseThrow());
		f.clear();
		assertTrue(f.phrases().isEmpty());
		assertTrue(f.latest().isEmpty());
		assertTrue(f.show("t1#1", 0, 64, 10, 0f, W, H).isPresent(), "after clearing, the same line can show again");
	}

	@Test
	void phraseTurnsToFaceTheViewer() {
		PhraseField f = new PhraseField();
		Phrase p = f.show("t1#0", 0, 64, 0, 0f, W, H).orElseThrow();
		// From where it was placed, it faces the player exactly as placed (within the side offset's small angle).
		float atSpawn = PhraseField.facingYaw(p, 0, 0);
		float diff = Math.abs(((atSpawn - p.yawDeg()) % 360 + 540) % 360 - 180);
		assertTrue(diff < 25f, "turned " + diff + " degrees away from its placed angle");
		// Walked past it to the south: it now faces south-ish (yaw near 0), toward the viewer.
		float passed = PhraseField.facingYaw(p, p.x(), p.z() + 10);
		assertEquals(0f, passed, 1e-3);
		// Viewer due east of it: faces east (yaw -90 in Minecraft's convention).
		assertEquals(-90f, PhraseField.facingYaw(p, p.x() + 10, p.z()), 1e-3);
	}
}
