package dev.skylyrics.core.art;

import dev.skylyrics.core.GlowPalette;
import dev.skylyrics.core.SkyLayout;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.LineMetrics;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Draws a lyric line with Java2D: smooth letters, a soft shadow, and a four-layer glow per word. */
public final class LineArtBuilder {
	/** Glow blur radii as fractions of the font size, tight to wide (matches the approved mockup). */
	static final float[] GLOW_RADII = { 0.13f, 0.35f, 0.74f, 1.30f };
	/** Margin around each glow sprite, in font sizes, so the widest blur fades out before the sprite edge. */
	static final float GLOW_PAD = 2.0f;
	/** The glow is blurry anyway, so it is stored at quarter resolution. */
	static final float GLOW_SCALE = 0.25f;
	static final float SHADOW_BLUR = 0.12f;
	static final float SHADOW_DROP = 0.04f;
	static final int SHADOW_ARGB = 0x40000814;

	private LineArtBuilder() {
	}

	public static Optional<LineArt> build(LineSpec spec, FontSet fonts) {
		if (spec.words().isEmpty()) {
			return Optional.empty();
		}
		String text = String.join(" ", spec.words());
		float px = spec.fontPx();
		Font font = fonts.fontFor(text, px);
		if (font == null) {
			return Optional.empty();
		}
		FontRenderContext frc = new FontRenderContext(null, true, true);
		LineMetrics lm = font.getLineMetrics(text, frc);
		float ascent = lm.getAscent();
		int rowH = (int) Math.ceil(lm.getAscent() + lm.getDescent());
		int[] widths = new int[spec.words().size()];
		for (int i = 0; i < widths.length; i++) {
			widths[i] = Math.max(1, (int) Math.ceil(font.getStringBounds(spec.words().get(i), frc).getWidth()));
		}
		int space = (int) Math.ceil(font.getStringBounds(" ", frc).getWidth());
		List<SkyLayout.Row> rows = SkyLayout.wrap(widths, space, spec.maxRowPx());
		int maxRowW = 0;
		for (SkyLayout.Row r : rows) {
			maxRowW = Math.max(maxRowW, SkyLayout.rowWidth(widths, space, r));
		}
		int pad = (int) Math.ceil(px * (SHADOW_BLUR * 1.5f + SHADOW_DROP));
		int w = maxRowW + 2 * pad;
		int h = rows.size() * rowH + 2 * pad;

		int[] xs = new int[widths.length];
		int[] rowOf = new int[widths.length];
		for (int ri = 0; ri < rows.size(); ri++) {
			SkyLayout.Row r = rows.get(ri);
			int x = pad + (maxRowW - SkyLayout.rowWidth(widths, space, r)) / 2;
			for (int i = r.from(); i < r.to(); i++) {
				xs[i] = x;
				rowOf[i] = ri;
				x += widths[i] + space;
			}
		}

		BufferedImage mask = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		drawWords(mask, font, spec.words(), xs, rowOf, pad, rowH, ascent, 0xFFFFFFFF, 0);
		BufferedImage base = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = base.createGraphics();
		BufferedImage shadow = Blur.gaussianAlpha(mask, SHADOW_BLUR * px, SHADOW_ARGB);
		g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (SHADOW_ARGB >>> 24) / 255f));
		g.drawImage(shadow, 0, Math.round(SHADOW_DROP * px), null);
		g.dispose();
		drawWords(base, font, spec.words(), xs, rowOf, pad, rowH, ascent, spec.unsungArgb(), 0);

		BufferedImage lit = null;
		BufferedImage atlas = null;
		List<WordBox> boxes = new ArrayList<>();
		if (spec.lit()) {
			lit = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
			drawSung(lit, font, spec, xs, rowOf, pad, rowH, ascent);
			atlas = buildGlowAtlas(spec, font, widths, rowH, ascent, boxes, xs, rowOf, pad);
		} else {
			for (int i = 0; i < widths.length; i++) {
				boxes.add(new WordBox(rowOf[i], xs[i], pad + rowOf[i] * rowH, widths[i], rowH, 0, 0, 0, 0));
			}
		}
		return Optional.of(new LineArt(base, lit, atlas, GLOW_SCALE, boxes, rows.size(), rowH, pad, !fonts.isThemeFont(font)));
	}

	private static BufferedImage buildGlowAtlas(LineSpec spec, Font font, int[] widths, int rowH, float ascent,
			List<WordBox> boxes, int[] xs, int[] rowOf, int pad) {
		float px = spec.fontPx();
		float s = GLOW_SCALE;
		int glowPad = (int) Math.ceil(GLOW_PAD * px);
		Font small = font.deriveFont(px * s);
		List<BufferedImage> sprites = new ArrayList<>();
		int atlasW = 1, atlasH = 0;
		for (int i = 0; i < widths.length; i++) {
			int sw = (int) Math.ceil((widths[i] + 2 * glowPad) * s);
			int sh = (int) Math.ceil((rowH + 2 * glowPad) * s);
			BufferedImage m = new BufferedImage(sw, sh, BufferedImage.TYPE_INT_ARGB);
			Graphics2D mg = smooth(m.createGraphics());
			mg.setFont(small);
			mg.setColor(Color.WHITE);
			mg.drawString(spec.words().get(i), glowPad * s, (glowPad + ascent) * s);
			mg.dispose();
			BufferedImage sprite = new BufferedImage(sw, sh, BufferedImage.TYPE_INT_ARGB);
			Graphics2D sg = sprite.createGraphics();
			int[] layers = GlowPalette.layers(sungColor(spec, i));
			for (int l = GLOW_RADII.length - 1; l >= 0; l--) {
				sg.drawImage(Blur.gaussianAlpha(m, GLOW_RADII[l] * px * s, layers[l]), 0, 0, null);
			}
			sg.dispose();
			boxes.add(new WordBox(rowOf[i], xs[i], pad + rowOf[i] * rowH, widths[i], rowH, 0, atlasH, sw, sh));
			sprites.add(sprite);
			atlasW = Math.max(atlasW, sw);
			atlasH += sh;
		}
		BufferedImage atlas = new BufferedImage(atlasW, Math.max(1, atlasH), BufferedImage.TYPE_INT_ARGB);
		Graphics2D ag = atlas.createGraphics();
		int y = 0;
		for (BufferedImage sp : sprites) {
			ag.drawImage(sp, 0, y, null);
			y += sp.getHeight();
		}
		ag.dispose();
		return atlas;
	}

	/** The sung color of word {@code i}: festive red/green when alternating, else the spec's sung color. */
	static int sungColor(LineSpec spec, int i) {
		return spec.alternate() ? GlowPalette.festive(i) : spec.sungArgb();
	}

	private static void drawSung(BufferedImage img, Font font, LineSpec spec, int[] xs, int[] rowOf, int pad, int rowH, float ascent) {
		Graphics2D g = smooth(img.createGraphics());
		g.setFont(font);
		for (int i = 0; i < spec.words().size(); i++) {
			g.setColor(new Color(sungColor(spec, i), true));
			g.drawString(spec.words().get(i), (float) xs[i], pad + rowOf[i] * rowH + ascent);
		}
		g.dispose();
	}

	private static void drawWords(BufferedImage img, Font font, List<String> words, int[] xs, int[] rowOf, int pad, int rowH,
			float ascent, int argb, int dy) {
		Graphics2D g = smooth(img.createGraphics());
		g.setFont(font);
		g.setColor(new Color(argb, true));
		for (int i = 0; i < words.size(); i++) {
			g.drawString(words.get(i), (float) xs[i], pad + rowOf[i] * rowH + ascent + dy);
		}
		g.dispose();
	}

	private static Graphics2D smooth(Graphics2D g) {
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		return g;
	}
}
