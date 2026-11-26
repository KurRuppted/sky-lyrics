package dev.skylyrics.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Client settings in {@code config/skylyrics-client.json}. Colors are ARGB. */
public record ClientConfig(int bridgePort, float textScale, int currentColor, int dimColor, boolean showPrevious,
		boolean showNext, boolean showRomanized, boolean alwaysVisible, double maxDrawDistance) {
	/** Sung words gold, unsung and side lines light gray (like Tunebox's default white/gold). */
	public static final ClientConfig DEFAULTS = new ClientConfig(5544, 1.0f, 0xFFFFC83D, 0xFFB4B4B4, true, true, true, false, 512);
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Reads the file, writing defaults if it is missing. A broken or out-of-range file gives defaults and is left as is. */
	public static ClientConfig load(Path file) {
		try {
			if (!Files.exists(file)) {
				Files.createDirectories(file.toAbsolutePath().getParent());
				Files.writeString(file, GSON.toJson(DEFAULTS));
				return DEFAULTS;
			}
			ClientConfig c = GSON.fromJson(Files.readString(file), ClientConfig.class);
			if (c == null || c.bridgePort() < 1 || c.bridgePort() > 65535 || !(c.textScale() > 0) || !(c.maxDrawDistance() > 0)) {
				return DEFAULTS;
			}
			return c;
		} catch (IOException | RuntimeException e) {
			return DEFAULTS;
		}
	}
}
