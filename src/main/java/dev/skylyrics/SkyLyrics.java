package dev.skylyrics;

import dev.skylyrics.core.ServerConfig;
import dev.skylyrics.net.SettingsPayload;
import dev.skylyrics.net.ShareRolePayload;
import dev.skylyrics.net.ShareStatePayload;
import dev.skylyrics.net.StagePayload;
import dev.skylyrics.net.ToggleHiddenPayload;
import dev.skylyrics.server.LyricsCommands;
import dev.skylyrics.server.ShareManager;
import dev.skylyrics.server.StageManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SkyLyrics implements ModInitializer {
	public static final String MOD_ID = "skylyrics";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static volatile ServerConfig serverConfig = ServerConfig.DEFAULTS;

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.clientboundPlay().register(StagePayload.TYPE, StagePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ToggleHiddenPayload.TYPE, ToggleHiddenPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SettingsPayload.TYPE, SettingsPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ShareRolePayload.TYPE, ShareRolePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ShareStatePayload.TYPE, ShareStatePayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ShareStatePayload.TYPE, ShareStatePayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(ShareStatePayload.TYPE,
				(payload, context) -> ShareManager.onState(context.server(), context.player(), payload));

		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			serverConfig = ServerConfig.load(FabricLoader.getInstance().getConfigDir().resolve("skylyrics-server.json"));
			StageManager.load(server);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			StageManager.clear();
			ShareManager.clear();
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ShareManager.onLeave(server, handler.getPlayer()));
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> StageManager.sendTo(handler.getPlayer()));
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				LyricsCommands.register(dispatcher, () -> serverConfig));

		LOGGER.info("Sky Lyrics loaded");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
