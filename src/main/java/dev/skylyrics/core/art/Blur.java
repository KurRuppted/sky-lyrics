package dev.skylyrics.core.art;

import java.awt.image.BufferedImage;

/** Separable Gaussian blur of an image's alpha channel, painted in one color. */
public final class Blur {
	private Blur() {
	}

	/**
	 * Blurs the alpha of {@code src} with a CSS-style blur radius (sigma = radius / 2) and returns
	 * a same-size ARGB image whose color is {@code rgb} everywhere.
	 */
	public static BufferedImage gaussianAlpha(BufferedImage src, float radius, int rgb) {
		int w = src.getWidth(), h = src.getHeight();
		float[] a = new float[w * h];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				a[y * w + x] = (src.getRGB(x, y) >>> 24);
			}
		}
		if (radius > 0.01f) {
			float[] kernel = kernel(radius / 2f);
			a = pass(a, w, h, kernel, true);
			a = pass(a, w, h, kernel, false);
		}
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		int color = rgb & 0xFFFFFF;
		int[] row = new int[w];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int alpha = Math.min(255, Math.round(a[y * w + x]));
				row[x] = (alpha << 24) | color;
			}
			out.setRGB(0, y, w, 1, row, 0, w);
		}
		return out;
	}

	private static float[] kernel(float sigma) {
		int r = Math.max(1, (int) Math.ceil(sigma * 3));
		float[] k = new float[2 * r + 1];
		float sum = 0;
		for (int i = -r; i <= r; i++) {
			float v = (float) Math.exp(-(i * i) / (2 * sigma * sigma));
			k[i + r] = v;
			sum += v;
		}
		for (int i = 0; i < k.length; i++) {
			k[i] /= sum;
		}
		return k;
	}

	private static float[] pass(float[] in, int w, int h, float[] k, boolean horizontal) {
		float[] out = new float[in.length];
		int r = k.length / 2;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				float s = 0;
				for (int i = -r; i <= r; i++) {
					int xx = horizontal ? x + i : x;
					int yy = horizontal ? y : y + i;
					if (xx >= 0 && xx < w && yy >= 0 && yy < h) {
						s += in[yy * w + xx] * k[i + r];
					}
				}
				out[y * w + x] = s;
			}
		}
		return out;
	}
}
