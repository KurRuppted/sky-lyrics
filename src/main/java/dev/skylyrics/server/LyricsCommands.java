package dev.skylyrics.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.skylyrics.core.ServerConfig;
import dev.skylyrics.core.Stage;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;

/** {@code /lyrics stage} and {@code /lyrics stage remove}. */
public final class LyricsCommands {
	private LyricsCommands() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher, Supplier<ServerConfig> config) {
		dispatcher.register(Commands.literal("lyrics")
				.then(Commands.literal("stage")
						.requires(src -> !config.get().opsOnly() || src.permissions().hasPermission(Permissions.COMMANDS_MODERATOR))
						.executes(ctx -> place(ctx, config.get()))
						.then(Commands.literal("remove").executes(LyricsCommands::remove))));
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
