package dev.skylyrics.core;

/**
 * Local estimate of where the song is, fed by bridge playback messages.
 * Jumps (seek, skip, play/pause, drift of 1 s or more) snap; smaller drift is
 * eased out over {@link #EASE_MS} so the lyrics never stutter.
 */
public final class SongClock {
	static final long SNAP_MS = 1_000;
	static final long EASE_MS = 500;

	private String trackId;
	private boolean playing;
	private long basePositionMs;
	private long baseAtMs;
	private long durationMs;
	private long correctionMs;
	private long correctionStartMs;

	public void sync(String trackId, boolean isPlaying, long positionMs, long atMs, long durationMs, long nowMs) {
		boolean hadTrack = this.trackId != null;
		boolean sameTrack = hadTrack && this.trackId.equals(trackId);
		boolean sameState = this.playing == isPlaying;
		long before = hadTrack ? positionMs(nowMs) : 0;

		this.trackId = trackId;
		this.playing = isPlaying;
		this.basePositionMs = positionMs;
		this.baseAtMs = atMs;
		this.durationMs = durationMs;
		this.correctionMs = 0;

		long target = positionMs(nowMs);
		if (sameTrack && sameState && Math.abs(target - before) < SNAP_MS) {
			this.correctionMs = target - before;
			this.correctionStartMs = nowMs;
		}
	}

	public long positionMs(long nowMs) {
		if (trackId == null) {
			return 0;
		}
		double target = playing ? basePositionMs + (nowMs - baseAtMs) : basePositionMs;
		if (correctionMs != 0) {
			double remaining = Math.max(0, 1 - (nowMs - correctionStartMs) / (double) EASE_MS);
			target -= correctionMs * remaining;
		}
		long max = durationMs > 0 ? durationMs : Long.MAX_VALUE;
		return Math.max(0, Math.min(max, Math.round(target)));
	}

	public boolean isPlaying() {
		return trackId != null && playing;
	}

	public String trackId() {
		return trackId;
	}

	public void reset() {
		trackId = null;
		playing = false;
		basePositionMs = 0;
		baseAtMs = 0;
		durationMs = 0;
		correctionMs = 0;
	}
}
