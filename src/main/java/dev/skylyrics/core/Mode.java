package dev.skylyrics.core;

import java.util.Locale;
import java.util.Optional;

/** Where a player sees the lyrics, chosen per player with {@code /lyrics mode}. */
public enum Mode {
	/** Phrases appear in the world around the player, who walks past them. */
	WALK,
	/** Lines appear at the shared stage in the sky. */
	SKY;

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public static Optional<Mode> byId(String id) {
		for (Mode m : values()) {
			if (m.id().equals(id)) {
				return Optional.of(m);
			}
		}
		return Optional.empty();
	}
}
