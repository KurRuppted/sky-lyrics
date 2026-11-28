package dev.skylyrics.core;

import java.util.List;

/**
 * The song Tunebox is playing. {@code share} is what another TunedBox needs to play the same song (raw
 * JSON, passed along untouched for shared listening), or null when the song can't be shared.
 */
public record TrackInfo(String id, String title, List<String> artists, String album, long durationMs, String share) {
	public TrackInfo {
		artists = artists == null ? List.of() : List.copyOf(artists);
	}

	public TrackInfo(String id, String title, List<String> artists, String album, long durationMs) {
		this(id, title, artists, album, durationMs, null);
	}
}
