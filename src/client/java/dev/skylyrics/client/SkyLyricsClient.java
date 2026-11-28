package dev.skylyrics.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.skylyrics.SkyLyrics;

import dev.skylyrics.client.render.SkyLyricsRenderer;
import dev.skylyrics.client.render.SnowEffect;
import dev.skylyrics.client.render.WalkRenderer;
import dev.skylyrics.core.ClientConfig;
import dev.skylyrics.core.SessionState;
import dev.skylyrics.core.Stage;
import dev.skylyrics.core.ColorNames;
import dev.skylyrics.core.Mode;
import dev.skylyrics.core.Theme;
import dev.skylyrics.net.SettingsPayload;
import dev.skylyrics.net.ShareRolePayload;
import dev.skylyrics.net.ShareStatePayload;
import dev.skylyrics.net.StagePayload;
import dev.skylyrics.net.ToggleHiddenPayload;
import java.util.Optional;
import net.fabricmc.api.ClientModInitializer;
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
	private static final ShareClient SHARE = new ShareClient(SESSION, text -> {
		BridgeClient b = bridge;
		if (b != null) {
			b.send(text);
		}
	});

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

	private static java.nio.file.Path configFile() {
		return FabricLoader.getInstance().getConfigDir().resolve("skylyrics-client.json");
	}

	/** Called whenever settings change, so cached line art is rebuilt with the new look. */
	private static Runnable onSettingsChanged = () -> { };

	public static void setOnSettingsChanged(Runnable hook) {
		onSettingsChanged = hook;
	}

	/** Applies a /lyrics size|distance|color|theme change for this player, saves it, and returns the chat reply. */
	static Component applySettings(SettingsPayload p) {
		String reply;
		switch (p.kind()) {
			case SIZE -> {
				float size = Math.max(0.25f, Math.min(4f, p.size()));
				config = config.withTextScale(size);
				reply = "Lyrics size set to " + trimFloat(size) + ".";
			}
			case DISTANCE -> {
				config = config.withWalkDistance(p.size());
				double blocks = config.walkDistanceOrDefault();
				config = config.withWalkDistance(blocks);
				reply = "Walk-mode lyrics will appear " + trimFloat((float) blocks) + " blocks ahead.";
			}
			case SUNG -> {
				config = config.withSung(p.color());
				reply = "Sung lyrics color set to " + ColorNames.describe(p.color()) + ".";
			}
			case UNSUNG -> {
				config = config.withUnsung(p.color());
				reply = "Unsung lyrics color set to " + ColorNames.describe(p.color()) + ".";
			}
			case RESET -> {
				config = config.withSung(null).withUnsung(null);
				reply = "Lyrics colors reset.";
			}
			case THEME -> {
				Theme t = Theme.byId(p.name()).orElse(Theme.GLOW);
				config = config.withTheme(t);
				reply = "Lyrics theme set to " + t.id() + ".";
			}
			case MODE -> {
				Mode m = Mode.byId(p.name()).orElse(Mode.WALK);
				config = config.withMode(m);
				reply = m == Mode.WALK ? "Lyrics mode set to walk: lyrics appear around you." : "Lyrics mode set to sky: lyrics appear at the stage.";
			}
			default -> reply = "";
		}
		try {
			ClientConfig.save(configFile(), config);
		} catch (RuntimeException e) {
			SkyLyrics.LOGGER.warn("Sky Lyrics: could not save settings", e);
		}
		onSettingsChanged.run();
		return Component.literal(reply);
	}

	private static String trimFloat(float f) {
		String s = Float.toString(f);
		return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
	}

	@Override
	public void onInitializeClient() {
		config = ClientConfig.load(configFile());

		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			if (bridge == null) {
				bridge = new BridgeClient(config.bridgePort(), SESSION);
			}
			bridge.start();
			ticksSinceJoin = 0;
		});
		setOnSettingsChanged(() -> {
			WalkRenderer.clear();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			WalkRenderer.clear();
			if (bridge != null) {
				bridge.stop();
				bridge = null;
			}
			ticksSinceJoin = -1;
			stage = Optional.empty();
			SHARE.reset();
		});
		ClientPlayNetworking.registerGlobalReceiver(ShareRolePayload.TYPE, (payload, context) -> SHARE.onRole(payload, context.client()));
		ClientPlayNetworking.registerGlobalReceiver(ShareStatePayload.TYPE, (payload, context) -> SHARE.onState(payload));
		ClientPlayNetworking.registerGlobalReceiver(StagePayload.TYPE, (payload, context) -> stage = payload.stage());
		ClientPlayNetworking.registerGlobalReceiver(SettingsPayload.TYPE, (payload, context) -> {
			Component reply = applySettings(payload);
			if (context.player() != null) {
				context.player().sendSystemMessage(reply);
			}
		});
		KeyMapping.Category category = KeyMapping.Category.register(SkyLyrics.id("main"));
		toggleKey = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.skylyrics.toggle", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category));
		// /lyrics hide is a server command (see ToggleHiddenPayload): a client /lyrics root would block /lyrics stage.
		ClientPlayNetworking.registerGlobalReceiver(ToggleHiddenPayload.TYPE, (payload, context) -> {
			if (context.player() != null) {
				context.player().sendSystemMessage(toggleHidden());
			}
		});
		SkyLyricsRenderer.register();

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			SnowEffect.tick(client);
			SHARE.tick(client);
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
