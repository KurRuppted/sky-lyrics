package dev.skylyrics.core;

import dev.skylyrics.core.BridgeMessage.ControlStatus;
import dev.skylyrics.core.BridgeMessage.Hello;
import java.util.Optional;
import dev.skylyrics.core.BridgeMessage.LyricsUpdate;
import dev.skylyrics.core.BridgeMessage.Playback;
import dev.skylyrics.core.BridgeMessage.TrackChanged;

/**
 * Everything the client knows from its local Tunebox. Written by the bridge thread,
 * read by the render thread, so every method is synchronized. Lyrics and playback are
 * only accepted for the current track, so one song's lyrics never run on another's clock.
 */
public final class SessionState {
	private boolean connected;
	private boolean controlAllowed;
	private TrackInfo track;
	private Lyrics lyrics;
	private final SongClock clock = new SongClock();

	public synchronized void accept(BridgeMessage message, long nowMs) {
		// Until a protocol-1 hello arrives we can't trust what the other messages mean.
		if (!connected && !(message instanceof Hello)) {
			return;
		}
		switch (message) {
			case Hello h -> connected = true;
			case ControlStatus c -> controlAllowed = c.allowed();
			case TrackChanged t -> {
				TrackInfo next = t.track();
				if (next == null || track == null || !next.id().equals(track.id())) {
					lyrics = null;
					clock.reset();
				}
				track = next;
			}
			case LyricsUpdate l -> {
				if (track != null && track.id().equals(l.lyrics().trackId())) {
					lyrics = l.lyrics();
				}
			}
			case Playback p -> {
				if (track != null && track.id().equals(p.trackId())) {
					clock.sync(p.trackId(), p.isPlaying(), p.positionMs(), p.at(), track.durationMs(), nowMs);
				}
			}
		}
	}

	public synchronized void disconnected() {
		connected = false;
		controlAllowed = false;
		track = null;
		lyrics = null;
		clock.reset();
	}

	public synchronized boolean connected() {
		return connected;
	}

	/** True when Tunebox lets this game control playback (shared listening). */
	public synchronized boolean controlAllowed() {
		return connected && controlAllowed;
	}

	/** What Tunebox is playing right now and where, or empty when nothing is. */
	public synchronized Optional<SharedPlayback> playing(long nowMs) {
		if (!connected || track == null) {
			return Optional.empty();
		}
		boolean known = track.id().equals(clock.trackId());
		return Optional.of(new SharedPlayback(track.id(), track.title(), track.share(),
				known ? clock.positionMs(nowMs) : 0, known && clock.isPlaying()));
	}

	public synchronized ViewState view(long nowMs) {
		long pos = track != null && track.id().equals(clock.trackId()) ? clock.positionMs(nowMs) : 0;
		return LyricsView.at(track, lyrics, pos);
	}
}
