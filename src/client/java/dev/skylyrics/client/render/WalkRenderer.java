package dev.skylyrics.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.skylyrics.client.SkyLyricsClient;
import dev.skylyrics.core.ClientConfig;
import dev.skylyrics.core.Line;
import dev.skylyrics.core.PhraseField;
import dev.skylyrics.core.PhraseField.Phrase;
import dev.skylyrics.core.ViewState;
import dev.skylyrics.core.art.FontSet;
import dev.skylyrics.core.art.LineArt;
import dev.skylyrics.core.art.LineArtBuilder;
import dev.skylyrics.core.art.LineArtCache;
import dev.skylyrics.core.art.LineSpec;
import dev.skylyrics.core.art.WordBox;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * Walk mode: each new lyric line becomes a phrase placed in the world a few blocks ahead of the player,
 * alternating left and right ({@link PhraseField}). Its words pop in one at a time as they're sung, with
 * the glow; older phrases stay where they are as plain text until the player is 64 blocks away.
 */
public final class WalkRenderer {
	/** Art font size: phrases are close, so half the sky size is plenty and keeps memory low. */
	static final float FONT_PX = 64f;
	/** One row is about this many blocks tall at /lyrics size 1. */
	static final float ROW_BLOCKS = 0.6f;
	static final float MAX_ROW_BLOCKS = 4.5f;
	/** Average character width as a fraction of a row's height, to size a phrase before its art exists. */
	static final float CHAR_EM = 0.32f;

	private static final PhraseField FIELD = new PhraseField();
	private static final Map<Long, LineSpec> SPECS = new HashMap<>();
	private static final LineArtCache<LineSpec, LineArt> CACHE = new LineArtCache<>(PhraseField.MAX + 8, GlowRenderer.ART_THREAD,
			spec -> LineArtBuilder.build(spec, FontSet.load(spec.theme())), LineTextures::releaseLater);
	private static String dimension;

	private WalkRenderer() {
	}

	public static void clear() {
		FIELD.clear();
		SPECS.clear();
		CACHE.clear();
		Minecraft.getInstance().execute(LineTextures::drainReleases);
	}

	static void render(LevelRenderContext ctx) {
		LineTextures.drainReleases();
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) {
			return;
		}
		String dim = mc.level.dimension().identifier().toString();
		if (!dim.equals(dimension)) {
			dimension = dim;
			FIELD.clear();
			SPECS.clear();
		}
		if (SkyLyricsClient.hidden()) {
			return;
		}
		ClientConfig cfg = SkyLyricsClient.config();
		Vec3 eye = ctx.levelState().cameraRenderState.pos;
		if (eye == null) {
			return;
		}
		FIELD.forgetFarFrom(eye.x, eye.y, eye.z);

		float rowPx = FONT_PX * GlowRenderer.ROW_EM;
		float pxToBlocks = ROW_BLOCKS * cfg.textScale() / rowPx;
		int maxRowPx = (int) (MAX_ROW_BLOCKS * cfg.textScale() / pxToBlocks);
		ViewState v = SkyLyricsClient.session().view(System.currentTimeMillis());
		String currentKey = placeCurrent(mc, cfg, v, eye, maxRowPx, pxToBlocks * rowPx);

		Set<Long> alive = new HashSet<>();
		PoseStack pose = ctx.poseStack();
		for (Phrase p : FIELD.phrases()) {
			alive.add(p.id());
			LineSpec spec = SPECS.get(p.id());
			if (spec == null) {
				continue;
			}
			Optional<LineArt> art = CACHE.get(spec);
			if (art.isEmpty()) {
				continue;
			}
			boolean live = p.key().equals(currentKey);
			pose.pushPose();
			pose.translate(p.x() - eye.x, p.y() - eye.y, p.z() - eye.z);
			pose.rotateDegrees(Axis.YP, -PhraseField.facingYaw(p, eye.x, eye.z)); // turns to face the viewer
			pose.scale(pxToBlocks, -pxToBlocks, pxToBlocks);
			draw(ctx.submitNodeCollector(), pose, art.get(), live ? wordAlphas(art.get(), v) : null, cfg.alwaysVisible());
			pose.popPose();
		}
		SPECS.keySet().retainAll(alive);
	}

	/** Places the phrase for the line being sung now (once per line). Returns its key, or null when nothing is sung. */
	private static String placeCurrent(Minecraft mc, ClientConfig cfg, ViewState v, Vec3 eye, int maxRowPx, float rowBlocks) {
		List<String> words;
		String key;
		if (v.current() != null) {
			Line cur = v.current();
			words = cur.displayWords();
			key = cur.startMs() + ":" + cur.text();
		} else if (v.fallbackText() != null) {
			words = Line.splitWords(v.fallbackText());
			key = "title:" + v.fallbackText();
		} else {
			return null; // instrumental breaks show nothing in walk mode
		}
		if (words.isEmpty()) {
			return null;
		}
		LineSpec spec = new LineSpec(words, FONT_PX, maxRowPx, cfg.themeOrDefault(), cfg.sungArgb(), cfg.unsungArgb(), true, cfg.festiveAlternate());
		int chars = String.join(" ", words).length();
		double rowWidth = Math.min(MAX_ROW_BLOCKS * cfg.textScale(), chars * CHAR_EM * rowBlocks);
		int rows = (int) Math.max(1, Math.ceil(chars * CHAR_EM * rowBlocks / (MAX_ROW_BLOCKS * cfg.textScale())));
		FIELD.show(key, eye.x, eye.y, eye.z, mc.player.getYRot(), rowWidth, rows * rowBlocks)
				.ifPresent(p -> {
					SPECS.put(p.id(), spec);
					CACHE.prefetch(spec);
				});
		return key;
	}

	/** Pop-in per word: a word appears in the first quarter of its sung time. Line-timed lines appear together. */
	private static float[] wordAlphas(LineArt art, ViewState v) {
		float[] a = new float[art.words().size()];
		float[] wp = v.wordProgress();
		boolean perWord = v.current() != null && wp.length == a.length && wp.length > 0;
		for (int i = 0; i < a.length; i++) {
			a[i] = perWord ? Math.min(1f, wp[i] * 4f) : (v.current() != null ? v.enterAlpha() : 1f);
		}
		return a;
	}

	/**
	 * Draws a phrase with its first row centred on the origin. {@code liveAlphas} null = a settled phrase:
	 * every word fully shown as plain sung-color text, no glow. Otherwise each word pops in with its glow.
	 */
	private static void draw(SubmitNodeCollector out, PoseStack pose, LineArt a, float[] liveAlphas, boolean xray) {
		float W = a.base().getWidth(), H = a.base().getHeight();
		float ox = -W / 2f, oy = -a.rowHeightPx() / 2f - a.padPx();
		Identifier lit = LineTextures.texture(a, LineTextures.Layer.LIT);
		Identifier glow = liveAlphas != null ? LineTextures.texture(a, LineTextures.Layer.GLOW) : null;
		float aw = a.glowAtlas().getWidth(), ah = a.glowAtlas().getHeight();
		float inv = 1f / a.glowScale();
		for (int i = 0; i < a.words().size(); i++) {
			float alpha = liveAlphas == null ? 1f : liveAlphas[i];
			if (alpha <= 0.004f) {
				continue;
			}
			WordBox b = a.words().get(i);
			float grow = liveAlphas == null ? 1f : 0.7f + 0.3f * alpha;
			float cx = ox + b.x() + b.w() / 2f, cy = oy + b.y() + b.h() / 2f;
			if (glow != null) {
				float gw = b.glowW() * inv * grow, gh = b.glowH() * inv * grow;
				quad(out, pose, glow, xray, cx - gw / 2, cy - gh / 2, cx + gw / 2, cy + gh / 2,
						b.glowX() / aw, b.glowY() / ah, (b.glowX() + b.glowW()) / aw, (b.glowY() + b.glowH()) / ah, alpha);
			}
			float w = b.w() * grow, h = b.h() * grow;
			quad(out, pose, lit, xray, cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2,
					b.x() / W, b.y() / H, (b.x() + b.w()) / W, (b.y() + b.h()) / H, alpha);
		}
	}

	private static void quad(SubmitNodeCollector out, PoseStack pose, Identifier tex, boolean xray, float x0, float y0, float x1, float y1,
			float u0, float v0, float u1, float v1, float alpha) {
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
