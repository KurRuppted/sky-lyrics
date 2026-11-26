package dev.skylyrics.client.render;

import dev.skylyrics.client.SkyLyricsClient;
import dev.skylyrics.core.ClientConfig;
import dev.skylyrics.core.Mode;
import dev.skylyrics.core.SnowField;
import dev.skylyrics.core.Stage;
import dev.skylyrics.core.Theme;
import java.util.Optional;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;

/** Festive theme: snowflakes drift around the lyrics stage, plus a light flurry around the player, while lyrics show. */
public final class SnowEffect {
	private static final SnowField FIELD = new SnowField();
	private static final Random RANDOM = new Random();

	private SnowEffect() {
	}

	/** Called every client tick. */
	public static void tick(Minecraft mc) {
		ClientConfig cfg = SkyLyricsClient.config();
		Optional<Stage> maybeStage = SkyLyricsClient.stage();
		Player player = mc.player;
		if (cfg.themeOrDefault() != Theme.FESTIVE || SkyLyricsClient.hidden() || player == null || mc.level == null || mc.isPaused()
				|| SkyLyricsClient.session().view(System.currentTimeMillis()).isEmpty()) {
			return;
		}
		if (cfg.modeOrDefault() == Mode.WALK) {
			// Walk mode: the lyrics are around the player, so is the snow (a little heavier than the sky-mode flurry).
			for (int i = FIELD.flakesThisTick() + 1; i > 0; i--) {
				double[] v = SnowField.aroundViewer(RANDOM, player.getX(), player.getY(), player.getZ());
				mc.level.addParticle(ParticleTypes.SNOWFLAKE, v[0], v[1], v[2], 0, -0.04, 0);
			}
			return;
		}
		if (maybeStage.isEmpty()) {
			return;
		}
		Stage stage = maybeStage.get();
		if (!stage.visibleFrom(mc.level.dimension().identifier().toString(), player.getX(), player.getY(), player.getZ(), cfg.maxDrawDistance())
				|| SkyLyricsClient.session().view(System.currentTimeMillis()).isEmpty()) {
			return;
		}
		for (int i = FIELD.flakesThisTick(); i > 0; i--) {
			double[] p = SnowField.aroundStage(RANDOM, stage.x(), stage.y(), stage.z(), cfg.textScale());
			mc.level.addAlwaysVisibleParticle(ParticleTypes.SNOWFLAKE, true, p[0], p[1], p[2], 0, -0.05, 0);
		}
		double[] v = SnowField.aroundViewer(RANDOM, player.getX(), player.getY(), player.getZ());
		mc.level.addParticle(ParticleTypes.SNOWFLAKE, v[0], v[1], v[2], 0, -0.04, 0);
	}
}
