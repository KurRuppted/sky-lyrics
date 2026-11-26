package dev.skylyrics.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class SkyLayoutTest {
	@Test
	void shortLineStaysOneRow() {
		assertEquals(List.of(new SkyLayout.Row(0, 3)), SkyLayout.wrap(new int[] { 10, 10, 10 }, 2, 100));
	}

	@Test
	void longLineWrapsIntoBalancedRows() {
		// 6 words of 20 px with 4 px spaces = 140 px total, max 100 px: two rows of 3.
		assertEquals(List.of(new SkyLayout.Row(0, 3), new SkyLayout.Row(3, 6)),
				SkyLayout.wrap(new int[] { 20, 20, 20, 20, 20, 20 }, 4, 100));
	}

	@Test
	void singleHugeWordGetsItsOwnRow() {
		assertEquals(List.of(new SkyLayout.Row(0, 1), new SkyLayout.Row(1, 2)), SkyLayout.wrap(new int[] { 500, 10 }, 4, 100));
	}

	@Test
	void emptyLineHasNoRows() {
		assertEquals(List.of(), SkyLayout.wrap(new int[0], 4, 100));
	}

	@Test
	void rowWidthIncludesSpaces() {
		assertEquals(64, SkyLayout.rowWidth(new int[] { 20, 20, 20 }, 2, new SkyLayout.Row(0, 3)));
	}

	@Test
	void nearStageIsNotPulledIn() {
		assertEquals(1.0, SkyLayout.pullInFactor(100, 400), 1e-9);
	}

	@Test
	void farStageIsPulledInsideTheFarPlane() {
		// 600 blocks away with a 400-block far plane: drawn at 0.8 * 400 = 320 blocks, scaled to match.
		assertEquals(320.0 / 600.0, SkyLayout.pullInFactor(600, 400), 1e-9);
	}

	@Test
	void unknownFarPlaneNeverPullsIn() {
		assertEquals(1.0, SkyLayout.pullInFactor(600, 0), 1e-9);
	}
}
