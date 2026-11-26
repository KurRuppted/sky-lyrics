package dev.skylyrics.core;

import java.util.Locale;
import java.util.Optional;

/** The look of the sky lyrics, chosen per player with {@code /lyrics theme}. */
public enum Theme {
	GLOW("/assets/skylyrics/fonts/Nunito-Black.ttf"),
	FESTIVE("/assets/skylyrics/fonts/PlayfairDisplay-BoldItalic.ttf");

	private final String fontResource;

	Theme(String fontResource) {
		this.fontResource = fontResource;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public String fontResource() {
		return fontResource;
	}

	public static Optional<Theme> byId(String id) {
		for (Theme t : values()) {
			if (t.id().equals(id)) {
				return Optional.of(t);
			}
		}
		return Optional.empty();
	}
}
