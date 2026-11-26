package dev.skylyrics.client;

import dev.skylyrics.core.ClientConfig;
import dev.skylyrics.core.SessionState;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;

public class SkyLyricsClient implements ClientModInitializer {
	/** Ticks after joining before telling the player Tunebox isn't reachable (3 s). */
	private static final int HINT_DELAY_TICKS = 60;

	private static final SessionState SESSION = new SessionState();
	private static ClientConfig config = ClientConfig.DEFAULTS;
	private static BridgeClient bridge;
	private static int ticksSinceJoin = -1;

	public static SessionState session() {
		return SESSION;
	}

	public static ClientConfig config() {
		return config;
	}

	@Override
	public void onInitializeClient() {
		config = ClientConfig.load(FabricLoader.getInstance().getConfigDir().resolve("skylyrics-client.json"));

		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			if (bridge == null) {
				bridge = new BridgeClient(config.bridgePort(), SESSION);
			}
			bridge.start();
			ticksSinceJoin = 0;
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			if (bridge != null) {
				bridge.stop();
				bridge = null;
			}
			ticksSinceJoin = -1;
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (ticksSinceJoin < 0 || ++ticksSinceJoin < HINT_DELAY_TICKS) {
				return;
			}
			ticksSinceJoin = -1;
			if (!SESSION.connected() && client.player != null) {
				client.player.sendSystemMessage(Component.literal("Sky Lyrics: open Tunebox to see lyrics."));
			}
		});
	}
}
