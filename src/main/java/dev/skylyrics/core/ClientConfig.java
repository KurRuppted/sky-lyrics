package dev.skylyrics.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Client settings in {@code config/skylyrics-client.json}. {@code sungColor} and {@code unsungColor}
 * are ARGB overrides; null means "use the theme's colors". {@code walkDistance} is how many blocks ahead
 * walk-mode lyrics appear; 0 (a file from before the setting existed) means the default.
 */
public record ClientConfig(int bridgePort, float textScale, String theme, String mode, Integer sungColor, Integer unsungColor,
		boolean showPrevious, boolean showNext, boolean showRomanized, boolean alwaysVisible, double maxDrawDistance, double walkDistance) {
	public static final ClientConfig DEFAULTS = new ClientConfig(5544, 1.0f, Theme.GLOW.id(), Mode.WALK.id(), null, null, true, true, true, false, 512, PhraseField.AHEAD);
	/** Plain pixel text: sung words gold, unsung light gray (no glow, so the colors themselves must differ). */
	static final int DEFAULT_SUNG = 0xFFFFC83D;
	static final int DEFAULT_UNSUNG = 0xFFB4B4B4;
	/** Festive unsung text: warm light gray. */
	static final int FESTIVE_UNSUNG = 0xFFE8DCC8;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public Theme themeOrDefault() {
		return Theme.byId(theme).orElse(Theme.GLOW);
	}

	public int sungArgb() {
		return sungColor != null ? sungColor : DEFAULT_SUNG;
	}

	public int unsungArgb() {
		if (unsungColor != null) {
			return unsungColor;
		}
		return themeOrDefault() == Theme.FESTIVE ? FESTIVE_UNSUNG : DEFAULT_UNSUNG;
	}

	/** Festive sung words alternate red and green, unless the player picked their own sung color. */
	public boolean festiveAlternate() {
		return themeOrDefault() == Theme.FESTIVE && sungColor == null;
	}

	public ClientConfig withTextScale(float scale) {
		return new ClientConfig(bridgePort, scale, theme, mode, sungColor, unsungColor, showPrevious, showNext, showRomanized, alwaysVisible, maxDrawDistance, walkDistance);
	}

	public ClientConfig withWalkDistance(double blocks) {
		return new ClientConfig(bridgePort, textScale, theme, mode, sungColor, unsungColor, showPrevious, showNext, showRomanized, alwaysVisible, maxDrawDistance, blocks);
	}

	/** How far ahead walk-mode lyrics appear, kept within {@link PhraseField#MIN_AHEAD} to {@link PhraseField#MAX_AHEAD}. */
	public double walkDistanceOrDefault() {
		if (!(walkDistance > 0) || !Double.isFinite(walkDistance)) {
			return PhraseField.AHEAD;
		}
		return Math.max(PhraseField.MIN_AHEAD, Math.min(PhraseField.MAX_AHEAD, walkDistance));
	}

	public ClientConfig withSung(Integer argb) {
		return new ClientConfig(bridgePort, textScale, theme, mode, argb, unsungColor, showPrevious, showNext, showRomanized, alwaysVisible, maxDrawDistance, walkDistance);
	}

	public ClientConfig withUnsung(Integer argb) {
		return new ClientConfig(bridgePort, textScale, theme, mode, sungColor, argb, showPrevious, showNext, showRomanized, alwaysVisible, maxDrawDistance, walkDistance);
	}

	public ClientConfig withMode(Mode m) {
		return new ClientConfig(bridgePort, textScale, theme, m.id(), sungColor, unsungColor, showPrevious, showNext, showRomanized, alwaysVisible, maxDrawDistance, walkDistance);
	}

	public Mode modeOrDefault() {
		return Mode.byId(mode).orElse(Mode.WALK);
	}

	public ClientConfig withTheme(Theme t) {
		return new ClientConfig(bridgePort, textScale, t.id(), mode, sungColor, unsungColor, showPrevious, showNext, showRomanized, alwaysVisible, maxDrawDistance, walkDistance);
	}

	/** Reads the file, writing defaults if missing and rewriting it when it uses old field names. A broken file gives defaults and is left as is. */
	public static ClientConfig load(Path file) {
		try {
			if (!Files.exists(file)) {
				save(file, DEFAULTS);
				return DEFAULTS;
			}
			String json = Files.readString(file);
			ClientConfig c = GSON.fromJson(json, ClientConfig.class);
			if (c == null || c.bridgePort() < 1 || c.bridgePort() > 65535 || !(c.textScale() > 0) || !(c.maxDrawDistance() > 0)) {
				return DEFAULTS;
			}
			if (c.theme() == null) {
				c = c.withTheme(Theme.GLOW);
			}
			if (c.mode() == null) {
				c = c.withMode(Mode.WALK);
			}
			if (json.contains("\"currentColor\"") || json.contains("\"dimColor\"") || !json.contains("\"theme\"") || !json.contains("\"mode\"")) {
				save(file, c);
			}
			return c;
		} catch (IOException | RuntimeException e) {
			return DEFAULTS;
		}
	}

	public static void save(Path file, ClientConfig config) {
		try {
			Files.createDirectories(file.toAbsolutePath().getParent());
			Files.writeString(file, GSON.toJson(config));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
