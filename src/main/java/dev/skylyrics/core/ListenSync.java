package dev.skylyrics.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Optional;

/**
 * Shared listening, on a listener's game: compares what the DJ is playing with what this player's
 * Tunebox is playing and decides what to ask Tunebox to do, at most one command at a time. A different
 * song is loaded (and the DJ's point is applied once it has loaded); the same song is nudged with a
 * sync when it is paused or playing when it shouldn't be, or more than {@link #DRIFT_MS} off.
 */
public final class ListenSync {
	/** How long to wait for a requested song to load before asking again. */
	static final long LOAD_RETRY_MS = 10_000;
	/** Gap between syncs, so Tunebox has time to act on one before the next. */
	static final long SYNC_GAP_MS = 2_500;
	/** How far off a listener may drift before being moved back in time. */
	static final long DRIFT_MS = 1_000;

	private SharedPlayback target;
	private long targetAtMs;
	private String requested;
	private long requestedAtMs;
	private long syncedAtMs;

	/** The DJ's latest state, received at {@code nowMs} (this computer's clock). */
	public void target(SharedPlayback dj, long nowMs) {
		target = dj;
		targetAtMs = nowMs;
	}

	public void clear() {
		target = null;
		requested = null;
	}

	public Optional<SharedPlayback> target() {
		return Optional.ofNullable(target);
	}

	/** Where the DJ is now, from their last update. */
	long targetPositionMs(long nowMs) {
		return target.positionMs() + (target.playing() ? Math.max(0, nowMs - targetAtMs) : 0);
	}

	/** The command to send to Tunebox now, if any. {@code local} is what this player's Tunebox plays (null for nothing). */
	public Optional<String> next(SharedPlayback local, long nowMs) {
		if (target == null || target.trackId() == null || target.trackId().isEmpty() || target.share() == null) {
			return Optional.empty();
		}
		long position = targetPositionMs(nowMs);
		if (local == null || !target.trackId().equals(local.trackId())) {
			if (target.trackId().equals(requested) && nowMs - requestedAtMs < LOAD_RETRY_MS) {
				return Optional.empty();
			}
			JsonElement share;
			try {
				share = JsonParser.parseString(target.share());
			} catch (RuntimeException e) {
				return Optional.empty();
			}
			if (!share.isJsonObject()) {
				return Optional.empty();
			}
			requested = target.trackId();
			requestedAtMs = nowMs;
			syncedAtMs = nowMs;
			JsonObject o = command("load", position, target.playing());
			o.add("share", share);
			return Optional.of(o.toString());
		}
		if (nowMs - syncedAtMs < SYNC_GAP_MS) {
			return Optional.empty();
		}
		if (local.playing() == target.playing() && Math.abs(local.positionMs() - position) <= DRIFT_MS) {
			return Optional.empty();
		}
		syncedAtMs = nowMs;
		return Optional.of(command("sync", position, target.playing()).toString());
	}

	private static JsonObject command(String action, long positionMs, boolean playing) {
		JsonObject o = new JsonObject();
		o.addProperty("type", "control");
		o.addProperty("action", action);
		o.addProperty("positionMs", Math.max(0, positionMs));
		o.addProperty("isPlaying", playing);
		return o;
	}
}
