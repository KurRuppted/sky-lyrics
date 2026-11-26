package dev.skylyrics.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skylyrics.client.SkyLyricsClient;
import dev.skylyrics.core.ClientConfig;
import dev.skylyrics.core.Line;
import dev.skylyrics.core.PhraseColors;
import dev.skylyrics.core.PhraseField;
import dev.skylyrics.core.PhraseField.Phrase;
import dev.skylyrics.core.SkyLayout;
import dev.skylyrics.core.ViewState;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

/**
 * Walk mode, in Minecraft's own pixel font: each new lyric line becomes a phrase placed a few blocks ahead
 * of the player, alternating left and right ({@link PhraseField}). Its words pop in one at a time as
 * they're sung, the current word gold and earlier ones white; older phrases stay put (turning to face
 * the player) in white.
 */
public final class WalkRenderer {
	/** One row is about this many blocks tall at /lyrics size 1. */
	static final float ROW_BLOCKS = 0.6f;
	static final float MAX_ROW_BLOCKS = 4.5f;
	/** How strongly a phrase shows through blocks in front of it (like player name tags through walls). */
	static final float THROUGH_BLOCKS_ALPHA = 0.4f;

	private static final PhraseField FIELD = new PhraseField();
	private static final Map<Long, List<String>> WORDS = new HashMap<>();
	private static String dimension;

	private WalkRenderer() {
	}

	public static void clear() {
		FIELD.clear();
		WORDS.clear();
	}

	static void render(LevelRenderContext ctx) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) {
			return;
		}
		String dim = mc.level.dimension().identifier().toString();
		if (!dim.equals(dimension)) {
			dimension = dim;
			clear();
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

		Font font = mc.font;
		float pxToBlocks = ROW_BLOCKS * cfg.textScale() / font.lineHeight;
		int maxRowPx = (int) (MAX_ROW_BLOCKS / (ROW_BLOCKS / font.lineHeight));
		ViewState v = SkyLyricsClient.session().view(System.currentTimeMillis());
		String currentKey = placeCurrent(mc, font, v, eye, maxRowPx, pxToBlocks);

		Set<Long> alive = new HashSet<>();
		PoseStack pose = ctx.poseStack();
		Font.DisplayMode mode = cfg.alwaysVisible() ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL;
		for (Phrase p : FIELD.phrases()) {
			alive.add(p.id());
			List<String> words = WORDS.get(p.id());
			if (words == null) {
				continue;
			}
			boolean live = p.key().equals(currentKey);
			pose.pushPose();
			pose.translate(p.x() - eye.x, p.y() - eye.y, p.z() - eye.z);
			pose.rotateDegrees(Axis.YP, -PhraseField.facingYaw(p, eye.x, eye.z)); // turns to face the viewer
			pose.scale(pxToBlocks, -pxToBlocks, pxToBlocks);
			int[] colors = PhraseColors.colors(words.size(), live ? v.wordProgress() : null, live, cfg.sungArgb(), cfg.festiveAlternate());
			draw(ctx.submitNodeCollector(), pose, font, words, maxRowPx, live ? wordAlphas(words.size(), v) : null, colors, mode);
			pose.popPose();
		}
		WORDS.keySet().retainAll(alive);
	}

	/** Places the phrase for the line being sung now (once per line). Returns its key, or null when nothing is sung. */
	private static String placeCurrent(Minecraft mc, Font font, ViewState v, Vec3 eye, int maxRowPx, float pxToBlocks) {
		List<String> words;
		String key;
		if (v.current() != null) {
			words = v.current().displayWords();
			key = v.current().startMs() + ":" + v.current().text();
		} else if (v.fallbackText() != null) {
			words = Line.splitWords(v.fallbackText());
			key = "title:" + v.fallbackText();
		} else {
			return null; // instrumental breaks show nothing in walk mode
		}
		if (words.isEmpty()) {
			return null;
		}
		int[] widths = widths(font, words);
		List<SkyLayout.Row> rows = SkyLayout.wrap(widths, font.width(" "), maxRowPx);
		int widest = 0;
		for (SkyLayout.Row r : rows) {
			widest = Math.max(widest, SkyLayout.rowWidth(widths, font.width(" "), r));
		}
		FIELD.show(key, eye.x, eye.y, eye.z, mc.player.getYRot(), widest * pxToBlocks, rows.size() * font.lineHeight * pxToBlocks)
				.ifPresent(p -> WORDS.put(p.id(), words));
		return key;
	}

	/** Pop-in per word: a word appears during the first quarter of its sung time. Line-timed lines appear together. */
	private static float[] wordAlphas(int count, ViewState v) {
		float[] a = new float[count];
		float[] wp = v.wordProgress();
		boolean perWord = v.current() != null && wp.length == count && count > 0;
		for (int i = 0; i < count; i++) {
			a[i] = perWord ? Math.min(1f, wp[i] * 4f) : (v.current() != null ? v.enterAlpha() : 1f);
		}
		return a;
	}

	/**
	 * Draws a phrase with its first row centred on the origin. {@code liveAlphas} null = a settled phrase,
	 * every word shown. Otherwise each word fades and grows in as it's sung.
	 */
	private static void draw(SubmitNodeCollector out, PoseStack pose, Font font, List<String> words, int maxRowPx, float[] liveAlphas,
			int[] colors, Font.DisplayMode mode) {
		int[] widths = widths(font, words);
		int space = font.width(" ");
		float y = -font.lineHeight / 2f;
		int i = 0;
		for (SkyLayout.Row row : SkyLayout.wrap(widths, space, maxRowPx)) {
			float x = -SkyLayout.rowWidth(widths, space, row) / 2f;
			for (i = row.from(); i < row.to(); i++) {
				float alpha = liveAlphas == null ? 1f : liveAlphas[i];
				int rgb = colors[i]; // current word gold (or festive), earlier words white
				int a = Math.round(((rgb >>> 24) & 255) * Math.max(0f, Math.min(1f, alpha)));
				if (a > 3) {
					float grow = liveAlphas == null ? 1f : 0.7f + 0.3f * alpha;
					pose.pushPose();
					pose.translate(x + widths[i] / 2f, y + font.lineHeight / 2f, 0);
					pose.scale(grow, grow, 1f);
					FormattedCharSequence text = FormattedCharSequence.forward(words.get(i), Style.EMPTY);
					float tx = -widths[i] / 2f, ty = -font.lineHeight / 2f;
					int color = (a << 24) | (rgb & 0xFFFFFF);
					if (mode == Font.DisplayMode.NORMAL) {
						// Name-tag style: a faded copy shows through blocks, and the normal copy on top is full bright when nothing's in the way.
						int faded = Math.round(a * THROUGH_BLOCKS_ALPHA);
						if (faded > 3) {
							out.submitText(pose, tx, ty, text, false, Font.DisplayMode.SEE_THROUGH, LightCoordsUtil.FULL_BRIGHT,
									(faded << 24) | (rgb & 0xFFFFFF), 0, 0);
						}
					}
					out.submitText(pose, tx, ty, text, false, mode, LightCoordsUtil.FULL_BRIGHT, color, 0, 0);
					pose.popPose();
				}
				x += widths[i] + space;
			}
			y += font.lineHeight;
		}
	}

	private static int[] widths(Font font, List<String> words) {
		int[] w = new int[words.size()];
		for (int i = 0; i < w.length; i++) {
			w[i] = font.width(words.get(i));
		}
		return w;
	}
}
