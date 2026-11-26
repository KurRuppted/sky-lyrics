package dev.skylyrics.server;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import dev.skylyrics.core.ServerConfig;
import net.minecraft.commands.CommandSourceStack;
import org.junit.jupiter.api.Test;

/**
 * Every /lyrics subcommand must live on the server's tree: Fabric runs a client-side
 * /lyrics root first and does not forward unknown subcommands, so a client root would
 * swallow /lyrics stage.
 */
class LyricsCommandsTest {
	private static ParseResults<CommandSourceStack> parse(String input) {
		CommandDispatcher<CommandSourceStack> d = new CommandDispatcher<>();
		LyricsCommands.register(d, () -> ServerConfig.DEFAULTS);
		return d.parse(input, null);
	}

	@Test
	void allSubcommandsParseOnTheServerTree() {
		for (String cmd : new String[] { "lyrics stage", "lyrics stage remove", "lyrics hide" }) {
			ParseResults<CommandSourceStack> r = parse(cmd);
			assertTrue(r.getExceptions().isEmpty(), cmd + " -> " + r.getExceptions());
			assertFalse(r.getReader().canRead(), cmd + " left unparsed input");
			assertNotNull(r.getContext().getCommand(), cmd + " has no command");
		}
	}
}
