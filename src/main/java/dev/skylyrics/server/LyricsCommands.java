package dev.skylyrics.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.skylyrics.core.ColorNames;
import dev.skylyrics.core.Mode;
import dev.skylyrics.core.PhraseField;
import dev.skylyrics.core.ServerConfig;
import dev.skylyrics.core.Stage;
import dev.skylyrics.core.Theme;
import dev.skylyrics.net.SettingsPayload;
import dev.skylyrics.net.ShareRolePayload;
import dev.skylyrics.net.ToggleHiddenPayload;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Function;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;

/**
 * Every {@code /lyrics} subcommand. They all live on the server tree (a client-side /lyrics root would
 * swallow /lyrics stage); personal ones are forwarded to the caller's game as a payload.
 */
public final class LyricsCommands {
	static final float MIN_SIZE = 0.25f;
	static final float MAX_SIZE = 4f;
	private static final String BAD_COLOR = "Use a color name like gold, or a hex code like #FF66CC.";
	private static final SuggestionProvider<CommandSourceStack> COLOR_SUGGESTIONS = (ctx, builder) -> {
		String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
		for (String name : ColorNames.NAMES) {
			if (name.startsWith(typed)) {
				builder.suggest(name);
			}
		}
		return builder.buildFuture();
	};

	private LyricsCommands() {
	}

	private static LiteralArgumentBuilder<CommandSourceStack> literal(String name) {
		return LiteralArgumentBuilder.literal(name);
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher, Supplier<ServerConfig> config) {
		LiteralArgumentBuilder<CommandSourceStack> theme = literal("theme");
		for (Theme t : Theme.values()) {
			theme.then(literal(t.id()).executes(ctx -> send(ctx, SettingsPayload.theme(t.id()))));
		}
		LiteralArgumentBuilder<CommandSourceStack> mode = literal("mode");
		for (Mode m : Mode.values()) {
			mode.then(literal(m.id()).executes(ctx -> send(ctx, SettingsPayload.mode(m.id()))));
		}
		dispatcher.register(literal("lyrics")
				.then(literal("stage")
						.requires(src -> !config.get().opsOnly() || src.permissions().hasPermission(Permissions.COMMANDS_MODERATOR))
						.executes(ctx -> place(ctx, config.get()))
						.then(literal("remove").executes(LyricsCommands::remove)))
				.then(literal("hide").executes(ctx -> send(ctx, new ToggleHiddenPayload())))
				.then(literal("size").then(RequiredArgumentBuilder.<CommandSourceStack, Float>argument("size", FloatArgumentType.floatArg(MIN_SIZE, MAX_SIZE))
						.executes(ctx -> send(ctx, SettingsPayload.size(FloatArgumentType.getFloat(ctx, "size"))))))
				.then(literal("distance").then(RequiredArgumentBuilder.<CommandSourceStack, Float>argument("blocks",
								FloatArgumentType.floatArg((float) PhraseField.MIN_AHEAD, (float) PhraseField.MAX_AHEAD))
						.executes(ctx -> send(ctx, SettingsPayload.distance(FloatArgumentType.getFloat(ctx, "blocks"))))))
				.then(literal("color")
						.then(literal("sung").then(colorArgument(SettingsPayload::sung)))
						.then(literal("unsung").then(colorArgument(SettingsPayload::unsung)))
						.then(literal("reset").executes(ctx -> send(ctx, SettingsPayload.reset()))))
				.then(literal("dj")
						.executes(LyricsCommands::dj)
						.then(literal("stop").executes(LyricsCommands::djStop)))
				.then(literal("listen").executes(LyricsCommands::listen))
				.then(theme)
				.then(mode));
	}

	private static RequiredArgumentBuilder<CommandSourceStack, String> colorArgument(Function<Integer, SettingsPayload> make) {
		return RequiredArgumentBuilder.<CommandSourceStack, String>argument("color", StringArgumentType.greedyString())
				.suggests(COLOR_SUGGESTIONS)
				.executes(ctx -> {
					OptionalInt c = ColorNames.parse(StringArgumentType.getString(ctx, "color"));
					if (c.isEmpty()) {
						ctx.getSource().sendFailure(Component.literal(BAD_COLOR));
						return 0;
					}
					return send(ctx, make.apply(c.getAsInt()));
				});
	}

	/** Sends a personal-setting payload to the caller's game; the game applies it and replies in chat. */
	private static int send(CommandContext<CommandSourceStack> ctx, CustomPacketPayload payload) throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		if (!ServerPlayNetworking.canSend(player, payload.type())) {
			ctx.getSource().sendFailure(Component.literal("Sky Lyrics isn't installed on your game."));
			return 0;
		}
		ServerPlayNetworking.send(player, payload);
		return 1;
	}

	private static boolean hasMod(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, ShareRolePayload.TYPE)) {
			return true;
		}
		ctx.getSource().sendFailure(Component.literal("Sky Lyrics isn't installed on your game."));
		return false;
	}

	private static int dj(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		if (!hasMod(ctx, player)) {
			return 0;
		}
		ShareManager.becomeDj(ctx.getSource().getServer(), player);
		return 1;
	}

	private static int djStop(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		if (!ShareManager.isDj(player)) {
			ctx.getSource().sendFailure(Component.literal("You aren't the DJ."));
			return 0;
		}
		ShareManager.stopDj(ctx.getSource().getServer());
		return 1;
	}

	private static int listen(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		if (!hasMod(ctx, player)) {
			return 0;
		}
		if (ShareManager.isDj(player)) {
			ctx.getSource().sendFailure(Component.literal("You're the DJ. Type /lyrics dj stop first to listen to someone else."));
			return 0;
		}
		boolean on = ShareManager.toggleListen(player);
		String text = !on ? "You stopped listening along."
				: ShareManager.hasDj() ? "Listening along with " + ShareManager.djName() + ". Type /lyrics listen again to stop."
				: "Listening along. Nobody is the DJ yet: someone types /lyrics dj.";
		ctx.getSource().sendSuccess(() -> Component.literal(text), false);
		return 1;
	}

	private static int place(CommandContext<CommandSourceStack> ctx, ServerConfig config) throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		ServerLevel level = player.level();
		Stage stage = Stage.place(level.dimension().identifier().toString(), player.getX(), player.getY(), player.getZ(),
				player.getYRot(), level.getMaxY(), config.distance(), config.heightAbove());
		StageManager.set(ctx.getSource().getServer(), Optional.of(stage));
		ctx.getSource().sendSuccess(() -> Component.literal("Lyrics stage placed."), false);
		return 1;
	}

	private static int remove(CommandContext<CommandSourceStack> ctx) {
		if (StageManager.current().isEmpty()) {
			ctx.getSource().sendFailure(Component.literal("There is no lyrics stage."));
			return 0;
		}
		StageManager.set(ctx.getSource().getServer(), Optional.empty());
		ctx.getSource().sendSuccess(() -> Component.literal("Lyrics stage removed."), false);
		return 1;
	}
}
