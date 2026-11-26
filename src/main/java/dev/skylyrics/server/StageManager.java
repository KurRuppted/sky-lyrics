package dev.skylyrics.server;

import dev.skylyrics.SkyLyrics;
import dev.skylyrics.core.Stage;
import dev.skylyrics.core.StageStore;
import dev.skylyrics.net.StagePayload;
import java.nio.file.Path;
import java.util.Optional;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/** Owns the one lyrics stage for the running world: saved with the world, sent to every player. */
public final class StageManager {
	private static volatile Optional<Stage> current = Optional.empty();

	private StageManager() {
	}

	public static Optional<Stage> current() {
		return current;
	}

	public static void load(MinecraftServer server) {
		current = StageStore.load(file(server));
	}

	public static void clear() {
		current = Optional.empty();
	}

	public static void set(MinecraftServer server, Optional<Stage> stage) {
		current = stage;
		try {
			StageStore.save(file(server), stage);
		} catch (RuntimeException e) {
			SkyLyrics.LOGGER.error("Sky Lyrics: could not save the lyrics stage", e);
		}
		for (ServerPlayer player : PlayerLookup.all(server)) {
			sendTo(player);
		}
	}

	/** Players without the mod can't receive the payload, so they are skipped. */
	public static void sendTo(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, StagePayload.TYPE)) {
			ServerPlayNetworking.send(player, new StagePayload(current));
		}
	}

	private static Path file(MinecraftServer server) {
		return server.getWorldPath(LevelResource.ROOT).resolve("skylyrics_stage.json");
	}
}
