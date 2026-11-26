package dev.skylyrics.core;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/** Saves the stage as JSON next to the world. A missing or broken file means "no stage". */
public final class StageStore {
	private static final Gson GSON = new Gson();

	private StageStore() {
	}

	public static Optional<Stage> load(Path file) {
		try {
			if (!Files.exists(file)) {
				return Optional.empty();
			}
			Stage s = GSON.fromJson(Files.readString(file), Stage.class);
			if (s == null || s.dimension() == null || !Double.isFinite(s.x()) || !Double.isFinite(s.y())
					|| !Double.isFinite(s.z()) || (s.x() == 0 && s.y() == 0 && s.z() == 0)) {
				return Optional.empty();
			}
			return Optional.of(s);
		} catch (IOException | RuntimeException e) {
			return Optional.empty();
		}
	}

	public static void save(Path file, Optional<Stage> stage) {
		try {
			if (stage.isEmpty()) {
				Files.deleteIfExists(file);
				return;
			}
			Files.createDirectories(file.toAbsolutePath().getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, GSON.toJson(stage.get()));
			Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
