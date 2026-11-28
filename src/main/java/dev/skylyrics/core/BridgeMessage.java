package dev.skylyrics.core;

/** A message received from the Tunebox bridge (protocol 1). */
public sealed interface BridgeMessage {
	record Hello(String app, String version, int protocol) implements BridgeMessage {
	}

	/** {@code track} is null when nothing is playing. */
	record TrackChanged(TrackInfo track) implements BridgeMessage {
	}

	record LyricsUpdate(Lyrics lyrics) implements BridgeMessage {
	}

	/** Whether Tunebox lets this game control playback (its "Let Minecraft control playback" setting). */
	record ControlStatus(boolean allowed) implements BridgeMessage {
	}

	/** {@code at} is the epoch millisecond on the Tunebox side when {@code positionMs} was read. */
	record Playback(String trackId, boolean isPlaying, long positionMs, long at) implements BridgeMessage {
	}
}
