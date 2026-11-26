package dev.skylyrics.core;

import static org.junit.jupiter.api.Assertions.*;

import dev.skylyrics.core.BridgeMessage.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BridgeMessagesTest {
	@Test
	void parsesHello() {
		assertEquals(Optional.of(new Hello("tunebox", "0.3.0", 1)),
				BridgeMessages.parse("{\"type\":\"hello\",\"app\":\"tunebox\",\"version\":\"0.3.0\",\"protocol\":1}"));
	}

	@Test
	void helloWithOtherProtocolIgnored() {
		assertTrue(BridgeMessages.parse("{\"type\":\"hello\",\"app\":\"tunebox\",\"version\":\"9\",\"protocol\":2}").isEmpty());
	}

	@Test
	void parsesTrackAndNullTrack() {
		BridgeMessage m = BridgeMessages.parse("{\"type\":\"track\",\"track\":{\"id\":\"t1\",\"title\":\"Song\",\"artists\":[\"A\"],\"album\":\"Al\",\"durationMs\":200000,\"artworkUrl\":\"x\"}}").orElseThrow();
		TrackInfo t = ((TrackChanged) m).track();
		assertEquals("t1", t.id());
		assertEquals(200000, t.durationMs());
		assertEquals(List.of("A"), t.artists());
		assertEquals(Optional.of(new TrackChanged(null)), BridgeMessages.parse("{\"type\":\"track\",\"track\":null}"));
	}

	@Test
	void parsesWordLyrics() {
		String json = "{\"type\":\"lyrics\",\"trackId\":\"t1\",\"state\":\"synced\",\"timing\":\"word\",\"lines\":[{\"startMs\":1000,\"endMs\":3000,\"text\":\"hello world\",\"words\":[{\"startMs\":1000,\"endMs\":1800,\"text\":\"hello\"},{\"startMs\":1800,\"endMs\":3000,\"text\":\"world\"}],\"romanized\":null,\"translated\":null}]}";
		Lyrics l = ((LyricsUpdate) BridgeMessages.parse(json).orElseThrow()).lyrics();
		assertEquals(Lyrics.State.SYNCED, l.state());
		assertEquals(Lyrics.Timing.WORD, l.timing());
		assertEquals(1, l.lines().size());
		assertEquals(2, l.lines().get(0).words().size());
		assertEquals(1800, l.lines().get(0).words().get(1).startMs());
		assertNull(l.lines().get(0).romanized());
	}

	@Test
	void lineLyricsWithoutWordsHaveEmptyWordList() {
		String json = "{\"type\":\"lyrics\",\"trackId\":\"t1\",\"state\":\"synced\",\"timing\":\"line\",\"lines\":[{\"startMs\":1000,\"endMs\":3000,\"text\":\"hi\",\"romanized\":\"hai\"}]}";
		Lyrics l = ((LyricsUpdate) BridgeMessages.parse(json).orElseThrow()).lyrics();
		assertEquals(List.of(), l.lines().get(0).words());
		assertEquals("hai", l.lines().get(0).romanized());
	}

	@Test
	void parsesPlayback() {
		assertEquals(Optional.of(new Playback("t1", true, 12345, 1764100000000L)),
				BridgeMessages.parse("{\"type\":\"playback\",\"trackId\":\"t1\",\"isPlaying\":true,\"positionMs\":12345,\"at\":1764100000000}"));
	}

	@Test
	void unknownTypeIgnored() {
		assertTrue(BridgeMessages.parse("{\"type\":\"volume\",\"value\":3}").isEmpty());
	}

	@Test
	void missingFieldsIgnored() {
		assertTrue(BridgeMessages.parse("{\"type\":\"playback\",\"trackId\":\"t1\",\"isPlaying\":true,\"at\":1}").isEmpty());
		assertTrue(BridgeMessages.parse("{\"type\":\"track\"}").isEmpty());
		assertTrue(BridgeMessages.parse("{\"trackId\":\"t1\"}").isEmpty());
	}

	@Test
	void notJsonIgnored() {
		assertTrue(BridgeMessages.parse("hello").isEmpty());
		assertTrue(BridgeMessages.parse("").isEmpty());
		assertTrue(BridgeMessages.parse(null).isEmpty());
		assertTrue(BridgeMessages.parse("[1,2]").isEmpty());
	}

	@Test
	void unknownStateIgnored() {
		assertTrue(BridgeMessages.parse("{\"type\":\"lyrics\",\"trackId\":\"t1\",\"state\":\"weird\",\"timing\":\"line\",\"lines\":[]}").isEmpty());
	}
}
