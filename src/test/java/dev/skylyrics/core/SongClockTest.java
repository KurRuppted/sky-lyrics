package dev.skylyrics.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SongClockTest {
	private static final long DUR = 300_000;

	@Test
	void playingAdvancesWithWallClock() {
		SongClock c = new SongClock();
		c.sync("t1", true, 10_000, 0, DUR, 0);
		assertEquals(12_500, c.positionMs(2_500));
	}

	@Test
	void pausedFreezes() {
		SongClock c = new SongClock();
		c.sync("t1", false, 10_000, 0, DUR, 0);
		assertEquals(10_000, c.positionMs(99_999));
		assertFalse(c.isPlaying());
	}

	@Test
	void accountsForMessageAge() {
		SongClock c = new SongClock();
		c.sync("t1", true, 10_000, 0, DUR, 300);
		assertEquals(10_300, c.positionMs(300));
	}

	@Test
	void seekSnaps() {
		SongClock c = new SongClock();
		c.sync("t1", true, 10_000, 0, DUR, 0);
		c.sync("t1", true, 60_000, 1_000, DUR, 1_000);
		assertEquals(60_000, c.positionMs(1_000));
	}

	@Test
	void smallDriftEasesOver500ms() {
		SongClock c = new SongClock();
		c.sync("t1", true, 0, 0, DUR, 0);
		c.sync("t1", true, 1_100, 1_000, DUR, 1_000);
		assertEquals(1_000, c.positionMs(1_000));
		assertEquals(1_300, c.positionMs(1_250));
		assertEquals(1_600, c.positionMs(1_500));
		assertEquals(2_100, c.positionMs(2_000));
	}

	@Test
	void trackChangeSnaps() {
		SongClock c = new SongClock();
		c.sync("t1", true, 50_000, 0, DUR, 0);
		c.sync("t2", true, 200, 1_000, DUR, 1_000);
		assertEquals("t2", c.trackId());
		assertEquals(200, c.positionMs(1_000));
	}

	@Test
	void playStateChangeSnaps() {
		SongClock c = new SongClock();
		c.sync("t1", true, 0, 0, DUR, 0);
		c.sync("t1", false, 1_100, 1_000, DUR, 1_000);
		assertEquals(1_100, c.positionMs(1_000));
		assertEquals(1_100, c.positionMs(5_000));
	}

	@Test
	void neverNegativeNeverPastDuration() {
		SongClock c = new SongClock();
		c.sync("t1", true, 4_900, 0, 5_000, 0);
		assertEquals(5_000, c.positionMs(10_000));
		c.sync("t2", true, -300, 0, 5_000, 0);
		assertEquals(0, c.positionMs(0));
	}

	@Test
	void unknownDurationIsUnbounded() {
		SongClock c = new SongClock();
		c.sync("t1", true, 4_900, 0, 0, 0);
		assertEquals(14_900, c.positionMs(10_000));
	}

	@Test
	void resetClearsTrack() {
		SongClock c = new SongClock();
		c.sync("t1", true, 0, 0, DUR, 0);
		c.reset();
		assertNull(c.trackId());
		assertFalse(c.isPlaying());
	}
}
