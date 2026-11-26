package dev.skylyrics.core;

import java.util.List;

/** Lyrics for one track, as Tunebox reports them over the bridge. */
public record Lyrics(String trackId, State state, Timing timing, List<Line> lines) {
	public enum State { LOADING, SYNCED, PLAIN, INSTRUMENTAL, NONE }

	public enum Timing { WORD, LINE, NONE }

	public Lyrics {
		lines = lines == null ? List.of() : List.copyOf(lines);
	}
}
