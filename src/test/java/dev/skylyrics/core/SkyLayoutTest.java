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

	@Test
	void currentLineStaysPutWhateverWrapsAroundIt() {
		// rowHeight 9: the current line's first row is always centred on the stage point.
		SkyLayout.Stack oneRow = SkyLayout.stack(0, 9, 0, 0, 9, 4);
		SkyLayout.Stack threeRows = SkyLayout.stack(10.8f, 27, 4.5f, 5.4f, 9, 4);
		assertEquals(-4.5f, oneRow.mainTop(), 1e-6);
		assertEquals(-4.5f, threeRows.mainTop(), 1e-6);
	}

	@Test
	void previousGrowsUpNextGrowsDown() {
		SkyLayout.Stack s = SkyLayout.stack(10.8f, 27, 4.5f, 5.4f, 9, 4);
		assertEquals(-4.5f - 4 - 10.8f, s.previousTop(), 1e-5);
		assertEquals(-4.5f + 27 + 4, s.romanizedTop(), 1e-5);
		assertEquals(-4.5f + 27 + 4 + 4.5f + 4, s.nextTop(), 1e-5);
	}

	@Test
	void missingPiecesTakeNoSpace() {
		SkyLayout.Stack s = SkyLayout.stack(0, 0, 0, 5.4f, 9, 4);
		assertEquals(-4.5f, s.mainTop(), 1e-6);
		assertEquals(-4.5f, s.nextTop(), 1e-6);
	}

	@Test
	void consecutiveLinesGetDifferentSlots() {
		for (int i = 0; i < 12; i++) {
			assertFalse(java.util.Arrays.equals(SkyLayout.slot(i), SkyLayout.slot(i + 1)), "line " + i);
		}
	}

	@Test
	void slotsRepeatEverySixLinesAndStayNearTheStage() {
		assertArrayEquals(SkyLayout.slot(0), SkyLayout.slot(6));
		assertArrayEquals(new float[] { 0, 8 }, SkyLayout.slot(0));
		assertArrayEquals(SkyLayout.slot(0), SkyLayout.slot(-1), "no current line uses the top slot");
		for (int i = 0; i < 6; i++) {
			float[] s = SkyLayout.slot(i);
			assertTrue(Math.abs(s[0]) <= 22 && Math.abs(s[1]) <= 12);
		}
	}
}
