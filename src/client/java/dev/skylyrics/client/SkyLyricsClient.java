package dev.skylyrics.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.skylyrics.SkyLyrics;
import dev.skylyrics.client.render.SkyLyricsRenderer;
import dev.skylyrics.core.ClientConfig;
import dev.skylyrics.core.SessionState;
import dev.skylyrics.core.Stage;
import dev.skylyrics.net.StagePayload;
import java.util.Optional;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;

public class SkyLyricsClient implements ClientModInitializer {
	/** Ticks after joining before telling the player Tunebox isn't reachable (3 s). */
	private static final int HINT_DELAY_TICKS = 60;

	private static final SessionState SESSION = new SessionState();
	private static ClientConfig config = ClientConfig.DEFAULTS;
	private static BridgeClient bridge;
	private static int ticksSinceJoin = -1;
	private static volatile Optional<Stage> stage = Optional.empty();
	private static volatile boolean hidden;
	private static KeyMapping toggleKey;

	public static SessionState session() {
		return SESSION;
	}

	/** The stage the server last told us about; empty when there is none or we are not connected. */
	public static Optional<Stage> stage() {
		return stage;
	}

	/** True when this player turned the sky lyrics off with /lyrics hide or the key. */
	public static boolean hidden() {
		return hidden;
	}

	private static Component toggleHidden() {
		hidden = !hidden;
		return Component.literal(hidden ? "Sky lyrics hidden." : "Sky lyrics shown.");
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
			stage = Optional.empty();
		});
		ClientPlayNetworking.registerGlobalReceiver(StagePayload.TYPE, (payload, context) -> stage = payload.stage());
		KeyMapping.Category category = KeyMapping.Category.register(SkyLyrics.id("main"));
		toggleKey = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.skylyrics.toggle", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category));
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
				ClientCommands.literal("lyrics").then(ClientCommands.literal("hide").executes(ctx -> {
					ctx.getSource().sendFeedback(toggleHidden());
					return 1;
				}))));
		SkyLyricsRenderer.register();

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (toggleKey.consumeClick()) {
				if (client.player != null) {
					client.player.sendOverlayMessage(toggleHidden());
				}
			}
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
