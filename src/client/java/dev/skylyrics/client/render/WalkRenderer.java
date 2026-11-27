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
import dev.skylyrics.core.Typing;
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
 * they're sung, typing out letter by letter: the current word gold and earlier ones white; older phrases stay put (turning to face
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
			draw(ctx.submitNodeCollector(), pose, font, words, maxRowPx, live ? typedChars(words, v) : null, colors, mode);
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
		FIELD.show(key, eye.x, eye.y, eye.z, mc.player.getYRot(), widest * pxToBlocks, rows.size() * font.lineHeight * pxToBlocks, SkyLyricsClient.config().walkDistanceOrDefault())
				.ifPresent(p -> WORDS.put(p.id(), words));
		return key;
	}

	/**
	 * Typewriter reveal: how many letters of each word are typed so far. A word types out while it's sung;
	 * lines without word timing are shown whole.
	 */
	private static int[] typedChars(List<String> words, ViewState v) {
		int[] n = new int[words.size()];
		float[] wp = v.wordProgress();
		boolean perWord = v.current() != null && wp.length == n.length && n.length > 0;
		for (int i = 0; i < n.length; i++) {
			n[i] = perWord ? Typing.visibleChars(words.get(i), wp[i]) : words.get(i).length();
		}
		return n;
	}

	/**
	 * Draws a phrase with its first row centred on the origin. {@code typed} null = a settled phrase, every word
	 * shown; otherwise only the typed letters of each word, growing rightward from the word's place.
	 */
	private static void draw(SubmitNodeCollector out, PoseStack pose, Font font, List<String> words, int maxRowPx, int[] typed,
			int[] colors, Font.DisplayMode mode) {
		int[] widths = widths(font, words);
		int space = font.width(" ");
		float y = -font.lineHeight / 2f;
		for (SkyLayout.Row row : SkyLayout.wrap(widths, space, maxRowPx)) {
			float x = -SkyLayout.rowWidth(widths, space, row) / 2f;
			for (int i = row.from(); i < row.to(); i++) {
				String word = words.get(i);
				String shown = typed == null ? word : word.substring(0, typed[i]);
				if (!shown.isEmpty()) {
					int rgb = colors[i]; // current word gold (or festive), earlier words white
					FormattedCharSequence text = FormattedCharSequence.forward(shown, Style.EMPTY);
					if (mode == Font.DisplayMode.NORMAL) {
						// Name-tag style: a faded copy shows through blocks, and the normal copy on top is full bright when nothing's in the way.
						int faded = Math.round(((rgb >>> 24) & 255) * THROUGH_BLOCKS_ALPHA);
						out.submitText(pose, x, y, text, false, Font.DisplayMode.SEE_THROUGH, LightCoordsUtil.FULL_BRIGHT,
								(faded << 24) | (rgb & 0xFFFFFF), 0, 0);
					}
					out.submitText(pose, x, y, text, false, mode, LightCoordsUtil.FULL_BRIGHT, rgb, 0, 0);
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
