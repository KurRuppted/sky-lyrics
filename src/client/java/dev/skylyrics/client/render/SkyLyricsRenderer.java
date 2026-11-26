package dev.skylyrics.client.render;

// Hook: LevelRenderEvents.COLLECT_SUBMITS (Fabric API 0.166 for 26.3). Text is submitted with
// SubmitNodeCollector#submitText, the same path vanilla name tags use, so it is batched with the
// rest of the frame. No mixin is needed. Font.DisplayMode.NORMAL is depth-tested (blocked by terrain);
// SEE_THROUGH draws through blocks when the "alwaysVisible" option is on.

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skylyrics.client.SkyLyricsClient;
import dev.skylyrics.core.ClientConfig;
import dev.skylyrics.core.Mode;
import dev.skylyrics.core.Colors;
import dev.skylyrics.core.Line;
import dev.skylyrics.core.SkyLayout;
import dev.skylyrics.core.Stage;
import dev.skylyrics.core.ViewState;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

/** Draws the current lyrics at the lyrics stage, as giant flat text in the sky. */
public final class SkyLyricsRenderer {
	/** Current-line glyph height in blocks at textScale 1. */
	private static final float CURRENT_HEIGHT_BLOCKS = 8f;
	private static final float SIDE_SCALE = 0.6f;
	private static final float ROMANIZED_SCALE = 0.5f;
	/** Rows wider than this (in blocks, at the current line's size) wrap. */
	private static final float MAX_ROW_BLOCKS = 60f;
	private static final float GAP_PX = 4f;
	private static final String NOTE = "♪";

	private SkyLyricsRenderer() {
	}

	/** Uses the smooth glowing renderer, or this pixel-font one when Java2D or the bundled fonts are unavailable. */
	public static void register() {
		boolean glow = GlowRenderer.available();
		LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
			if (glow && SkyLyricsClient.config().modeOrDefault() == Mode.WALK) {
				WalkRenderer.render(ctx);
			} else if (glow) {
				GlowRenderer.render(ctx);
			} else {
				render(ctx);
			}
		});
	}

	static void render(LevelRenderContext ctx) {
		Minecraft mc = Minecraft.getInstance();
		Optional<Stage> maybeStage = SkyLyricsClient.stage();
		if (SkyLyricsClient.hidden() || maybeStage.isEmpty() || mc.level == null) {
			return;
		}
		ClientConfig cfg = SkyLyricsClient.config();
		Stage stage = maybeStage.get();
		CameraRenderState cam = ctx.levelState().cameraRenderState;
		Vec3 eye = cam.pos;
		if (eye == null || !stage.visibleFrom(mc.level.dimension().identifier().toString(), eye.x, eye.y, eye.z, cfg.maxDrawDistance())) {
			return;
		}
		ViewState view = SkyLyricsClient.session().view(System.currentTimeMillis());
		if (view.isEmpty()) {
			return;
		}

		double dx = stage.x() - eye.x, dy = stage.y() - eye.y, dz = stage.z() - eye.z;
		double pull = SkyLayout.pullInFactor(Math.sqrt(dx * dx + dy * dy + dz * dz), cam.depthFar);
		Font font = mc.font;
		float pxToBlocks = CURRENT_HEIGHT_BLOCKS * cfg.textScale() / font.lineHeight;
		float scale = (float) (pxToBlocks * pull);

		PoseStack pose = ctx.poseStack();
		pose.pushPose();
		pose.translate(dx * pull, dy * pull, dz * pull);
		// Same convention as name tags facing a camera with yaw (yawDeg - 180), i.e. facing the placer.
		pose.rotateDegrees(Axis.YP, -stage.yawDeg());
		pose.scale(scale, -scale, scale);

		new Painter(ctx.submitNodeCollector(), pose, font, cfg, (int) (MAX_ROW_BLOCKS / pxToBlocks)).paint(view);
		pose.popPose();
	}

	/** Lays out previous (above), current (first row on the stage point), romanized and next (below). */
	private record Painter(SubmitNodeCollector out, PoseStack pose, Font font, ClientConfig cfg, int maxRowPx) {
		void paint(ViewState v) {
			Font.DisplayMode mode = cfg.alwaysVisible() ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL;
			Block prev = v.current() != null && cfg.showPrevious() && v.previous() != null
					? block(v.previous().displayWords(), SIDE_SCALE, null, Colors.withAlpha(cfg.unsungArgb(), 1f - v.enterAlpha()))
					: null;
			Block main;
			if (v.current() != null) {
				main = block(v.current().displayWords(), 1f, v.wordProgress(), Colors.withAlpha(cfg.sungArgb(), v.enterAlpha()));
			} else if (v.fallbackText() != null) {
				main = block(Line.splitWords(v.fallbackText()), 1f, null, cfg.sungArgb());
			} else if (v.instrumental()) {
				main = block(List.of(NOTE), 1f, null, cfg.sungArgb());
			} else {
				main = null;
			}
			Line cur = v.current();
			Block roman = cur != null && cfg.showRomanized() && cur.romanized() != null && !cur.romanized().isBlank()
					? block(Line.splitWords(cur.romanized()), ROMANIZED_SCALE, null, Colors.withAlpha(cfg.unsungArgb(), v.enterAlpha()))
					: null;
			Block next = cfg.showNext() && v.next() != null ? block(v.next().displayWords(), SIDE_SCALE, null, cfg.unsungArgb()) : null;

			SkyLayout.Stack at = SkyLayout.stack(height(prev), height(main), height(roman), height(next), font.lineHeight, GAP_PX);
			draw(prev, at.previousTop(), mode);
			draw(main, at.mainTop(), mode);
			draw(roman, at.romanizedTop(), mode);
			draw(next, at.nextTop(), mode);
		}

		private static float height(Block b) {
			return b == null ? 0 : b.height();
		}

		private Block block(List<String> wordList, float scale, float[] wordProgress, int color) {
			String[] words = wordList.toArray(new String[0]);
			int[] widths = new int[words.length];
			for (int i = 0; i < words.length; i++) {
				widths[i] = font.width(words[i]);
			}
			int space = font.width(" ");
			List<SkyLayout.Row> rows = SkyLayout.wrap(widths, space, (int) (maxRowPx / scale));
			boolean perWord = wordProgress != null && wordProgress.length == words.length;
			return new Block(words, widths, space, rows, scale, perWord ? wordProgress : null, color, rows.size() * font.lineHeight * scale);
		}

		private void draw(Block b, float top, Font.DisplayMode mode) {
			if (b == null) {
				return;
			}
			pose.pushPose();
			pose.translate(0, top, 0);
			pose.scale(b.scale(), b.scale(), b.scale());
			float rowY = 0;
			for (SkyLayout.Row row : b.rows()) {
				float x = -SkyLayout.rowWidth(b.widths(), b.space(), row) / 2f;
				for (int i = row.from(); i < row.to(); i++) {
					int color = b.progress() == null ? b.color() : Colors.blend(cfg.unsungArgb(), b.color(), b.progress()[i]);
					if ((color >>> 24) > 3) {
						out.submitText(pose, x, rowY, FormattedCharSequence.forward(b.words()[i], Style.EMPTY), false, mode,
								LightCoordsUtil.FULL_BRIGHT, color, 0, 0);
					}
					x += b.widths()[i] + b.space();
				}
				rowY += font.lineHeight;
			}
			pose.popPose();
		}
	}

	private record Block(String[] words, int[] widths, int space, List<SkyLayout.Row> rows, float scale, float[] progress,
			int color, float height) {
	}
}
