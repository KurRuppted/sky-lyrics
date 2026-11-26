package dev.skylyrics.core;

import static org.junit.jupiter.api.Assertions.*;

import dev.skylyrics.core.BridgeMessage.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class SessionStateTest {
	private static final TrackInfo T1 = new TrackInfo("t1", "One", List.of("A"), "Al", 60_000);
	private static final TrackInfo T2 = new TrackInfo("t2", "Two", List.of("B"), "Al", 60_000);

	private static Lyrics lyrics(String id) {
		return new Lyrics(id, Lyrics.State.SYNCED, Lyrics.Timing.LINE, List.of(
				new Line(1_000, 3_000, id + " first", List.of(), null, null),
				new Line(3_200, 5_000, id + " second", List.of(), null, null)));
	}

	@Test
	void fullFlowShowsCurrentLine() {
		SessionState s = new SessionState();
		s.accept(new Hello("tunebox", "1", 1), 0);
		s.accept(new TrackChanged(T1), 0);
		s.accept(new LyricsUpdate(lyrics("t1")), 0);
		s.accept(new Playback("t1", true, 3_500, 0), 0);
		assertTrue(s.connected());
		assertEquals("t1 second", s.view(0).current().text());
		assertEquals("t1 second", s.view(500).current().text());
	}

	@Test
	void messagesBeforeValidHelloIgnored() {
		SessionState s = new SessionState();
		s.accept(new TrackChanged(T1), 0);
		s.accept(new LyricsUpdate(lyrics("t1")), 0);
		s.accept(new Playback("t1", true, 3_500, 0), 0);
		assertFalse(s.connected());
		assertTrue(s.view(0).isEmpty());
	}

	@Test
	void mismatchedLyricsNotShown() {
		SessionState s = new SessionState();
		s.accept(new Hello("tunebox", "1", 1), 0);
		s.accept(new TrackChanged(T2), 0);
		s.accept(new LyricsUpdate(lyrics("t1")), 0);
		s.accept(new Playback("t2", true, 3_500, 0), 0);
		ViewState v = s.view(0);
		assertNull(v.current());
		assertEquals("Two — B", v.fallbackText());
	}

	@Test
	void lyricsBeforeTrackDropped() {
		SessionState s = new SessionState();
		s.accept(new Hello("tunebox", "1", 1), 0);
		s.accept(new LyricsUpdate(lyrics("t1")), 0);
		s.accept(new TrackChanged(T1), 0);
		s.accept(new Playback("t1", true, 3_500, 0), 0);
		assertEquals("One — A", s.view(0).fallbackText());
	}

	@Test
	void playbackForOtherTrackIgnored() {
		SessionState s = new SessionState();
		s.accept(new Hello("tunebox", "1", 1), 0);
		s.accept(new TrackChanged(T1), 0);
		s.accept(new LyricsUpdate(lyrics("t1")), 0);
		s.accept(new Playback("t1", false, 1_500, 0), 0);
		s.accept(new Playback("t9", true, 4_000, 0), 0);
		assertEquals("t1 first", s.view(10_000).current().text());
	}

	@Test
	void trackChangeClearsOldLyrics() {
		SessionState s = new SessionState();
		s.accept(new Hello("tunebox", "1", 1), 0);
		s.accept(new TrackChanged(T1), 0);
		s.accept(new LyricsUpdate(lyrics("t1")), 0);
		s.accept(new Playback("t1", true, 3_500, 0), 0);
		s.accept(new TrackChanged(T2), 1_000);
		assertEquals("Two — B", s.view(1_000).fallbackText());
	}

	@Test
	void nothingPlayingDrawsNothing() {
		SessionState s = new SessionState();
		s.accept(new Hello("tunebox", "1", 1), 0);
		s.accept(new TrackChanged(T1), 0);
		s.accept(new TrackChanged(null), 0);
		assertTrue(s.view(0).isEmpty());
	}

	@Test
	void disconnectClearsTrack() {
		SessionState s = new SessionState();
		s.accept(new Hello("tunebox", "1", 1), 0);
		s.accept(new TrackChanged(T1), 0);
		s.accept(new LyricsUpdate(lyrics("t1")), 0);
		s.accept(new Playback("t1", true, 3_500, 0), 0);
		s.disconnected();
		assertFalse(s.connected());
		assertTrue(s.view(0).isEmpty());
	}
}
