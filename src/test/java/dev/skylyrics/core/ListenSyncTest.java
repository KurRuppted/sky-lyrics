package dev.skylyrics.core;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ListenSyncTest {
	private static final String SHARE = "{\"id\":\"abc\",\"title\":\"Song\",\"platform\":\"ytmusic\"}";

	private static SharedPlayback dj(String id, long pos, boolean playing) {
		return new SharedPlayback(id, "Song", SHARE, pos, playing);
	}

	private static SharedPlayback local(String id, long pos, boolean playing) {
		return new SharedPlayback(id, "Song", null, pos, playing);
	}

	private static JsonObject json(Optional<String> s) {
		return JsonParser.parseString(s.orElseThrow()).getAsJsonObject();
	}

	@Test
	void differentSongIsLoadedAtTheDjsPoint() {
		ListenSync s = new ListenSync();
		s.target(dj("abc", 30_000, true), 1_000);
		JsonObject c = json(s.next(local("other", 5_000, true), 1_500));
		assertEquals("control", c.get("type").getAsString());
		assertEquals("load", c.get("action").getAsString());
		assertEquals(30_500, c.get("positionMs").getAsLong(), "moves on while the DJ plays");
		assertTrue(c.get("isPlaying").getAsBoolean());
		assertEquals("abc", c.getAsJsonObject("share").get("id").getAsString());
	}

	@Test
	void loadIsNotRepeatedWhileTheSongLoads() {
		ListenSync s = new ListenSync();
		s.target(dj("abc", 0, true), 0);
		assertTrue(s.next(null, 0).isPresent());
		assertTrue(s.next(null, 5_000).isEmpty());
		assertTrue(s.next(null, ListenSync.LOAD_RETRY_MS + 1).isPresent(), "asks again if it never loaded");
	}

	@Test
	void inTimeMeansNothingToDo() {
		ListenSync s = new ListenSync();
		s.target(dj("abc", 10_000, true), 0);
		assertTrue(s.next(local("abc", 13_200, true), 3_000).isEmpty());
	}

	@Test
	void driftAndPauseAreCorrected() {
		ListenSync s = new ListenSync();
		s.target(dj("abc", 10_000, true), 0);
		JsonObject c = json(s.next(local("abc", 20_000, true), 3_000));
		assertEquals("sync", c.get("action").getAsString());
		assertEquals(13_000, c.get("positionMs").getAsLong());

		s.target(dj("abc", 40_000, false), 10_000);
		assertTrue(s.next(local("abc", 40_000, true), 4_000).isEmpty(), "waits between syncs");
		JsonObject p = json(s.next(local("abc", 40_000, true), 10_000));
		assertFalse(p.get("isPlaying").getAsBoolean());
		assertEquals(40_000, p.get("positionMs").getAsLong(), "paused: stays put");
	}

	@Test
	void songsThatCantBeSharedAreLeftAlone() {
		ListenSync s = new ListenSync();
		s.target(new SharedPlayback("abc", "Song", null, 0, true), 0);
		assertTrue(s.next(local("other", 0, true), 0).isEmpty());
		s.target(new SharedPlayback("abc", "Song", "not json {", 0, true), 0);
		assertTrue(s.next(local("other", 0, true), 0).isEmpty());
		s.clear();
		assertTrue(s.next(local("other", 0, true), 0).isEmpty());
	}

	@Test
	void bridgeTrackCarriesShareAndControlStatusParses() {
		BridgeMessage t = BridgeMessages.parse("{\"type\":\"track\",\"track\":{\"id\":\"abc\",\"title\":\"Song\",\"artists\":[\"A\"],"
				+ "\"album\":null,\"durationMs\":1000,\"artworkUrl\":null,\"share\":{\"id\":\"abc\"}}}").orElseThrow();
		assertEquals("{\"id\":\"abc\"}", ((BridgeMessage.TrackChanged) t).track().share());
		BridgeMessage n = BridgeMessages.parse("{\"type\":\"track\",\"track\":{\"id\":\"abc\",\"title\":\"Song\",\"artists\":[],"
				+ "\"album\":null,\"durationMs\":1000,\"share\":null}}").orElseThrow();
		assertNull(((BridgeMessage.TrackChanged) n).track().share());
		assertEquals(new BridgeMessage.ControlStatus(true), BridgeMessages.parse("{\"type\":\"control\",\"allowed\":true}").orElseThrow());
	}

	@Test
	void sessionReportsWhatIsPlayingAndWhetherControlIsAllowed() {
		SessionState st = new SessionState();
		st.accept(new BridgeMessage.Hello("tunedbox", "1", 1), 0);
		assertFalse(st.controlAllowed());
		st.accept(new BridgeMessage.ControlStatus(true), 0);
		assertTrue(st.controlAllowed());
		st.accept(new BridgeMessage.TrackChanged(new TrackInfo("abc", "Song", null, null, 200_000, SHARE)), 0);
		st.accept(new BridgeMessage.Playback("abc", true, 5_000, 1_000), 1_000);
		SharedPlayback p = st.playing(2_000).orElseThrow();
		assertEquals("abc", p.trackId());
		assertEquals(SHARE, p.share());
		assertTrue(p.playing());
		assertEquals(6_000, p.positionMs());
		st.disconnected();
		assertFalse(st.controlAllowed());
		assertTrue(st.playing(0).isEmpty());
	}
}
