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
