package dev.skylyrics.core;

import java.util.List;

/** The song Tunebox is playing. */
public record TrackInfo(String id, String title, List<String> artists, String album, long durationMs) {
	public TrackInfo {
		artists = artists == null ? List.of() : List.copyOf(artists);
	}
}
