package dev.skylyrics.core;

/** One sung word with its timing, in song milliseconds. */
public record Word(long startMs, long endMs, String text) {
}
