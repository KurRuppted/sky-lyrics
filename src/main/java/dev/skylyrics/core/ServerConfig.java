package dev.skylyrics.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Server settings in {@code config/skylyrics-server.json}. */
public record ServerConfig(boolean opsOnly, double distance, double heightAbove) {
	public static final ServerConfig DEFAULTS = new ServerConfig(false, 70, 40);
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Reads the file, writing defaults if it is missing. A broken file gives defaults and is left untouched. */
	public static ServerConfig load(Path file) {
		try {
			if (!Files.exists(file)) {
				Files.createDirectories(file.toAbsolutePath().getParent());
				Files.writeString(file, GSON.toJson(DEFAULTS));
				return DEFAULTS;
			}
			ServerConfig c = GSON.fromJson(Files.readString(file), ServerConfig.class);
			if (c == null || !(c.distance() > 0) || !Double.isFinite(c.heightAbove())) {
				return DEFAULTS;
			}
			return c;
		} catch (IOException | RuntimeException e) {
			return DEFAULTS;
		}
	}
}
