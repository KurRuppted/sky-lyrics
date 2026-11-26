package dev.skylyrics.core;

import java.util.ArrayList;
import java.util.List;

/** Layout maths for the sky text, kept free of Minecraft so it can be tested. Widths are font pixels. */
public final class SkyLayout {
	/** Fraction of the camera's far plane the text may sit at before it is pulled closer. */
	static final double FAR_PLANE_FRACTION = 0.8;

	/** Words {@code [from, to)} drawn on one row. */
	public record Row(int from, int to) {
	}

	private SkyLayout() {
	}

	/**
	 * Splits words into rows no wider than {@code maxWidth} where possible, with rows of similar
	 * width (a long line becomes two even halves, not one full row and a stub). A single word
	 * wider than the limit gets a row to itself.
	 */
	public static List<Row> wrap(int[] wordWidths, int spaceWidth, int maxWidth) {
		List<Row> rows = new ArrayList<>();
		if (wordWidths.length == 0) {
			return rows;
		}
		int total = rowWidth(wordWidths, spaceWidth, new Row(0, wordWidths.length));
		if (total <= maxWidth) {
			rows.add(new Row(0, wordWidths.length));
			return rows;
		}
		int rowCount = (total + maxWidth - 1) / maxWidth;
		double target = Math.min(maxWidth, total / (double) rowCount);
		int from = 0;
		int width = 0;
		for (int i = 0; i < wordWidths.length; i++) {
			int add = (i == from ? 0 : spaceWidth) + wordWidths[i];
			if (i > from && width + add > target) {
				rows.add(new Row(from, i));
				from = i;
				width = wordWidths[i];
			} else {
				width += add;
			}
		}
		rows.add(new Row(from, wordWidths.length));
		return rows;
	}

	public static int rowWidth(int[] wordWidths, int spaceWidth, Row row) {
		int w = 0;
		for (int i = row.from(); i < row.to(); i++) {
			w += wordWidths[i] + (i > row.from() ? spaceWidth : 0);
		}
		return w;
	}

	/**
	 * Where each lyric line appears around the stage, in blocks at text size 1 (x right, y up).
	 * A loose ring: above, left, right, lower left, upper right, just below.
	 */
	private static final float[][] SLOTS = { { 0, 8 }, { -22, -4 }, { 20, -1 }, { -12, -12 }, { 14, 12 }, { 0, -7 } };

	/** The spot for line {@code lineIndex} of the song; -1 (no current line) uses the top spot. */
	public static float[] slot(int lineIndex) {
		return SLOTS[Math.floorMod(Math.max(0, lineIndex), SLOTS.length)].clone();
	}

	/** Top edges (y grows downward) of each piece of the lyrics stack. */
	public record Stack(float previousTop, float mainTop, float romanizedTop, float nextTop) {
	}

	/**
	 * Stacks previous, main, romanized and next text so the main line's first row is always
	 * centred on the stage point: the previous line grows upward and everything else downward,
	 * so a line that wraps to more rows never shifts the current line. A height of 0 means
	 * the piece is absent and takes no space or gap.
	 */
	public static Stack stack(float previousHeight, float mainHeight, float romanizedHeight, float nextHeight, float rowHeight, float gap) {
		float mainTop = -rowHeight / 2f;
		float previousTop = mainTop - gap - previousHeight;
		float y = mainTop + mainHeight + (mainHeight > 0 ? gap : 0);
		float romanizedTop = y;
		y += romanizedHeight + (romanizedHeight > 0 ? gap : 0);
		return new Stack(previousTop, mainTop, romanizedTop, y);
	}

	/**
	 * Text beyond the camera's far plane would be clipped, so it is drawn closer along the same
	 * line of sight and shrunk by the same factor: it looks identical, just never disappears.
	 * Returns the factor to multiply both the offset and the scale by (1 = draw where it is).
	 */
	public static double pullInFactor(double distance, double farPlane) {
		double limit = farPlane * FAR_PLANE_FRACTION;
		if (farPlane <= 0 || distance <= limit) {
			return 1.0;
		}
		return limit / distance;
	}
}
