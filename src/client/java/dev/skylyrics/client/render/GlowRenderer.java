package dev.skylyrics.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.skylyrics.SkyLyrics;
import dev.skylyrics.client.SkyLyricsClient;
import dev.skylyrics.core.ClientConfig;
import dev.skylyrics.core.Line;
import dev.skylyrics.core.SkyLayout;
import dev.skylyrics.core.Stage;
import dev.skylyrics.core.Theme;
import dev.skylyrics.core.ViewState;
import dev.skylyrics.core.art.FontSet;
import dev.skylyrics.core.art.LineArt;
import dev.skylyrics.core.art.LineArtBuilder;
import dev.skylyrics.core.art.LineArtCache;
import dev.skylyrics.core.art.LineSpec;
import dev.skylyrics.core.art.WordBox;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the lyrics as smooth glowing pictures in the sky. Each line's art is built off-thread
 * ({@link LineArtBuilder}); until a line's art is ready it is simply not drawn, so frames never wait.
 */
public final class GlowRenderer {
	/** Font size the current line's art is drawn at; side lines and romanized use fractions of it. */
	static final float FONT_PX = 128f;
	/** Height of one current-line row in blocks at textScale 1 (same as the pixel-font renderer). */
	static final float ROW_BLOCKS = 8f;
	/** Nunito's ascent + descent per font size, used to size rows before the art exists. */
	static final float ROW_EM = 1.364f;
	static final float ROMANIZED = 0.5f;
	static final float MAX_ROW_BLOCKS = 60f;
	static final float GAP_EM = 0.12f;
	static final String NOTE = "♪";

	private static final ExecutorService ART_THREAD = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "SkyLyrics art");
		t.setDaemon(true);
		t.setPriority(Thread.NORM_PRIORITY - 1);
		return t;
	});
	private static final LineArtCache<LineSpec, LineArt> CACHE = new LineArtCache<>(8, ART_THREAD,
			spec -> LineArtBuilder.build(spec, FontSet.load(spec.theme())), LineTextures::releaseLater);

	private GlowRenderer() {
	}

	/** False when Java2D or the bundled fonts can't be used; the pixel-font renderer takes over. */
	public static boolean available() {
		try {
			return !FontSet.load(Theme.GLOW).themeFontMissing();
		} catch (Throwable t) {
			SkyLyrics.LOGGER.warn("Sky Lyrics: smooth lyrics unavailable, using the pixel font", t);
			return false;
		}
	}

	/** Frees every line texture (on leaving a world, or when the look changes). */
	public static void clear() {
		CACHE.clear();
		// No world frames run on the title screen, so free the textures on the client thread now.
		Minecraft.getInstance().execute(LineTextures::drainReleases);
	}

	static void render(LevelRenderContext ctx) {
		LineTextures.drainReleases();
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
		float rowPx = FONT_PX * ROW_EM;
		float pxToBlocks = ROW_BLOCKS * cfg.textScale() / rowPx;
		int maxRowPx = (int) (MAX_ROW_BLOCKS / pxToBlocks);

		PoseStack pose = ctx.poseStack();
		pose.pushPose();
		pose.translate(dx * pull, dy * pull, dz * pull);
		pose.rotateDegrees(Axis.YP, -stage.yawDeg());
		float s = (float) (pxToBlocks * pull);
		pose.scale(s, -s, s);
		new Painter(ctx.submitNodeCollector(), pose, cfg, maxRowPx, rowPx).paint(view);
		pose.popPose();
	}

	private record Painter(SubmitNodeCollector out, PoseStack pose, ClientConfig cfg, int maxRowPx, float rowPx) {
		LineSpec spec(List<String> words, float scale, boolean lit) {
			return new LineSpec(words, FONT_PX * scale, maxRowPx, cfg.themeOrDefault(), cfg.sungArgb(), cfg.unsungArgb(), lit, lit && cfg.festiveAlternate());
		}

		/**
		 * Scattered layout: only the current line, at its own spot around the stage (line n uses slot n mod 6),
		 * with its first row centred on the spot. The previous line fades out and drifts up at its own spot.
		 */
		void paint(ViewState v) {
			Line cur = v.current();
			LineSpec mainSpec;
			if (cur != null) {
				mainSpec = spec(cur.displayWords(), 1f, true);
			} else if (v.fallbackText() != null) {
				mainSpec = spec(Line.splitWords(v.fallbackText()), 1f, true);
			} else if (v.instrumental()) {
				mainSpec = spec(List.of(NOTE), 1f, true);
			} else {
				mainSpec = null;
			}
			LineSpec prevSpec = cur != null && cfg.showPrevious() && v.previous() != null ? spec(v.previous().displayWords(), 1f, true) : null;
			LineSpec romanSpec = cur != null && cfg.showRomanized() && cur.romanized() != null && !cur.romanized().isBlank()
					? spec(Line.splitWords(cur.romanized()), ROMANIZED, false) : null;
			if (v.next() != null) {
				// Build the next line ahead, then upload its pictures one per frame so the line change never stalls.
				get(spec(v.next().displayWords(), 1f, true)).ifPresent(LineTextures::preloadOne);
			}

			boolean xray = cfg.alwaysVisible();
			float enter = cur != null ? v.enterAlpha() : 1f;
			float gap = GAP_EM * FONT_PX;

			get(prevSpec).ifPresent(a -> {
				float[] at = spot(v.currentIndex() - 1);
				float top = at[1] - a.rowHeightPx() / 2f - 0.3f * rowPx * enter;
				drawBase(a, at[0], top, 1f - enter, xray);
				drawLit(a, at[0], top, 1f - enter, allLit(a), xray);
			});
			Optional<LineArt> main = get(mainSpec);
			main.ifPresent(a -> {
				float[] at = spot(cur != null ? v.currentIndex() : -1);
				float top = at[1] - a.rowHeightPx() / 2f;
				drawBase(a, at[0], top, enter, xray);
				drawLit(a, at[0], top, enter, progressFor(a, v, cur), xray);
				get(romanSpec).ifPresent(r -> drawBase(r, at[0], top + a.rows() * a.rowHeightPx() + gap, enter, xray));
			});
		}

		/** A slot's centre in art pixels (y down). Slots are in blocks at size 1, so they scale with /lyrics size. */
		private float[] spot(int lineIndex) {
			float[] b = SkyLayout.slot(lineIndex);
			float pxPerBlock = rowPx / ROW_BLOCKS;
			return new float[] { b[0] * pxPerBlock, -b[1] * pxPerBlock };
		}

		private static float[] allLit(LineArt a) {
			float[] p = new float[a.words().size()];
			java.util.Arrays.fill(p, 1f);
			return p;
		}

		/** Per-word glow alpha: a word lights during the first quarter of its sung time. Lines without word timing light together. */
		private float[] progressFor(LineArt art, ViewState v, Line cur) {
			float[] p = new float[art.words().size()];
			float[] wp = v.wordProgress();
			boolean perWord = cur != null && wp.length == p.length && wp.length > 0;
			for (int i = 0; i < p.length; i++) {
				p[i] = perWord ? Math.min(1f, wp[i] * 4f) : 1f;
			}
			return p;
		}

		private Optional<LineArt> get(LineSpec spec) {
			return spec == null ? Optional.empty() : CACHE.get(spec);
		}

		/** Draws the whole base picture centred on {@code cx}, with its text (not its padding) starting at {@code top}. */
		private void drawBase(LineArt a, float cx, float top, float alpha, boolean xray) {
			if (alpha <= 0.004f) {
				return;
			}
			float w = a.base().getWidth(), h = a.base().getHeight();
			float x0 = cx - w / 2f, y0 = top - a.padPx();
			quad(LineTextures.texture(a, LineTextures.Layer.BASE), xray, x0, y0, x0 + w, y0 + h, 0, 0, 1, 1, alpha);
		}

		private void drawLit(LineArt a, float cx, float top, float lineAlpha, float[] wordAlpha, boolean xray) {
			if (a.litLetters() == null || lineAlpha <= 0.004f) {
				return;
			}
			float W = a.base().getWidth(), H = a.base().getHeight();
			float ox = cx - W / 2f, oy = top - a.padPx();
			float aw = a.glowAtlas().getWidth(), ah = a.glowAtlas().getHeight();
			float inv = 1f / a.glowScale();
			Identifier glow = LineTextures.texture(a, LineTextures.Layer.GLOW);
			Identifier lit = LineTextures.texture(a, LineTextures.Layer.LIT);
			for (int i = 0; i < a.words().size(); i++) {
				float alpha = lineAlpha * wordAlpha[i];
				if (alpha <= 0.004f) {
					continue;
				}
				WordBox b = a.words().get(i);
				float gw = b.glowW() * inv, gh = b.glowH() * inv;
				float gx = ox + b.x() - (gw - b.w()) / 2f, gy = oy + b.y() - (gh - b.h()) / 2f;
				quad(glow, xray, gx, gy, gx + gw, gy + gh, b.glowX() / aw, b.glowY() / ah, (b.glowX() + b.glowW()) / aw, (b.glowY() + b.glowH()) / ah, alpha);
				quad(lit, xray, ox + b.x(), oy + b.y(), ox + b.x() + b.w(), oy + b.y() + b.h(),
						b.x() / W, b.y() / H, (b.x() + b.w()) / W, (b.y() + b.h()) / H, alpha);
			}
		}

		private void quad(Identifier tex, boolean xray, float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, float alpha) {
			int color = (Math.round(Math.max(0f, Math.min(1f, alpha)) * 255) << 24) | 0xFFFFFF;
			out.submitCustomGeometry(pose, GlowPipeline.renderType(tex, xray), (p, vc) -> {
				vertex(vc, p, x0, y0, u0, v0, color);
				vertex(vc, p, x0, y1, u0, v1, color);
				vertex(vc, p, x1, y1, u1, v1, color);
				vertex(vc, p, x1, y0, u1, v0, color);
			});
		}

		private static void vertex(VertexConsumer vc, PoseStack.Pose p, float x, float y, float u, float v, int color) {
			vc.addVertex(p, x, y, 0f).setUv(u, v).setColor(color);
		}
	}
}
