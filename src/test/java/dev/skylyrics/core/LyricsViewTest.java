package dev.skylyrics.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class LyricsViewTest {
	private static final TrackInfo TRACK = new TrackInfo("t1", "Song", List.of("A", "B"), "Al", 60_000);

	private static Line l1(long shift) {
		return new Line(1_000 + shift, 3_000 + shift, "hello world",
				List.of(new Word(1_000 + shift, 1_800 + shift, "hello"), new Word(1_800 + shift, 3_000 + shift, "world")), null, null);
	}

	private static Lyrics fixture(long shift) {
		return new Lyrics("t1", Lyrics.State.SYNCED, Lyrics.Timing.WORD, List.of(
				l1(shift),
				new Line(3_200 + shift, 5_000 + shift, "second line", List.of(), null, null),
				new Line(12_000 + shift, 14_000 + shift, "third line", List.of(), null, null)));
	}

	@Test
	void beforeFirstLineShowsNext() {
		ViewState v = LyricsView.at(TRACK, fixture(0), 500);
		assertNull(v.current());
		assertEquals("hello world", v.next().text());
		assertFalse(v.instrumental());
		assertNull(v.fallbackText());
	}

	@Test
	void longIntroIsInstrumental() {
		ViewState v = LyricsView.at(TRACK, fixture(10_000), 500);
		assertNull(v.current());
		assertTrue(v.instrumental());
	}

	@Test
	void currentPreviousNext() {
		ViewState v = LyricsView.at(TRACK, fixture(0), 3_500);
		assertEquals("hello world", v.previous().text());
		assertEquals("second line", v.current().text());
		assertEquals("third line", v.next().text());
	}

	@Test
	void wordProgressMidWord() {
		ViewState v = LyricsView.at(TRACK, fixture(0), 1_400);
		assertEquals(2, v.wordProgress().length);
		assertEquals(0.5f, v.wordProgress()[0], 1e-6);
		assertEquals(0f, v.wordProgress()[1], 1e-6);
	}

	@Test
	void lineTimingHasNoWordProgress() {
		Lyrics lineOnly = new Lyrics("t1", Lyrics.State.SYNCED, Lyrics.Timing.LINE, fixture(0).lines());
		assertEquals(0, LyricsView.at(TRACK, lineOnly, 1_400).wordProgress().length);
	}

	@Test
	void gapBecomesInstrumental() {
		ViewState v = LyricsView.at(TRACK, fixture(0), 6_000);
		assertNull(v.current());
		assertEquals("second line", v.previous().text());
		assertEquals("third line", v.next().text());
		assertTrue(v.instrumental());
	}

	@Test
	void shortGapKeepsLine() {
		ViewState tiny = LyricsView.at(TRACK, fixture(0), 3_100);
		assertFalse(tiny.instrumental());
		assertEquals("hello world", tiny.current().text());
		ViewState nearNext = LyricsView.at(TRACK, fixture(0), 9_500);
		assertFalse(nearNext.instrumental());
		assertEquals("second line", nearNext.current().text());
		assertEquals("third line", nearNext.next().text());
	}

	@Test
	void afterLastLineIsInstrumental() {
		ViewState v = LyricsView.at(TRACK, fixture(0), 20_000);
		assertNull(v.current());
		assertEquals("third line", v.previous().text());
		assertNull(v.next());
		assertTrue(v.instrumental());
	}

	@Test
	void enterAlphaFadesIn() {
		assertEquals(0.5f, LyricsView.at(TRACK, fixture(0), 3_325).enterAlpha(), 1e-6);
		assertEquals(1f, LyricsView.at(TRACK, fixture(0), 4_000).enterAlpha(), 1e-6);
	}

	@Test
	void emptyLinesFallsBackToTitle() {
		ViewState v = LyricsView.at(TRACK, new Lyrics("t1", Lyrics.State.SYNCED, Lyrics.Timing.LINE, List.of()), 1_000);
		assertEquals("Song — A, B", v.fallbackText());
		assertNull(v.current());
	}

	@Test
	void plainNoneLoadingAndNullLyricsFallBackToTitle() {
		for (Lyrics.State s : new Lyrics.State[] { Lyrics.State.PLAIN, Lyrics.State.NONE, Lyrics.State.LOADING }) {
			assertEquals("Song — A, B", LyricsView.at(TRACK, new Lyrics("t1", s, Lyrics.Timing.NONE, fixture(0).lines()), 1_500).fallbackText());
		}
		assertEquals("Song — A, B", LyricsView.at(TRACK, null, 0).fallbackText());
	}

	@Test
	void instrumentalState() {
		ViewState v = LyricsView.at(TRACK, new Lyrics("t1", Lyrics.State.INSTRUMENTAL, Lyrics.Timing.NONE, List.of()), 1_000);
		assertTrue(v.instrumental());
		assertNull(v.fallbackText());
	}

	@Test
	void nullTrackDrawsNothing() {
		ViewState v = LyricsView.at(null, fixture(0), 1_500);
		assertTrue(v.isEmpty());
		assertNull(v.current());
		assertNull(v.fallbackText());
		assertFalse(v.instrumental());
	}

	@Test
	void reportsCurrentLineIndex() {
		assertEquals(1, LyricsView.at(TRACK, fixture(0), 3_500).currentIndex());
		assertEquals(0, LyricsView.at(TRACK, fixture(0), 1_400).currentIndex());
		assertEquals(-1, LyricsView.at(TRACK, fixture(0), 500).currentIndex());
		assertEquals(-1, LyricsView.at(TRACK, fixture(0), 6_000).currentIndex());
		assertEquals(-1, LyricsView.at(null, fixture(0), 1_500).currentIndex());
	}
}
