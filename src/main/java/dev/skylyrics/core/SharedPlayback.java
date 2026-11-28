package dev.skylyrics.core;

/**
 * Shared listening: a song and where it is. {@code share} is the raw JSON another TunedBox needs to play
 * it, or null when the song can't be shared (say, a file only the DJ has).
 */
public record SharedPlayback(String trackId, String title, String share, long positionMs, boolean playing) {
}
