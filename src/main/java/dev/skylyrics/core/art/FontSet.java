package dev.skylyrics.core.art;

import dev.skylyrics.core.Theme;
import java.awt.Font;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;

/**
 * The theme's bundled font, with Java's logical SansSerif font as a fallback for text it can't show
 * (Japanese, Korean, symbols such as the music note). Only headless-safe AWT APIs are used.
 */
public final class FontSet {
	static {
		if (System.getProperty("java.awt.headless") == null) {
			System.setProperty("java.awt.headless", "true");
		}
	}

	private static final Map<Theme, FontSet> LOADED = new EnumMap<>(Theme.class);
	private final Font themeFont;
	private final Font fallback = new Font(Font.SANS_SERIF, Font.BOLD, 1);

	private FontSet(Font themeFont) {
		this.themeFont = themeFont;
	}

	public static synchronized FontSet load(Theme theme) {
		return LOADED.computeIfAbsent(theme, t -> {
			try (InputStream in = FontSet.class.getResourceAsStream(t.fontResource())) {
				return new FontSet(in == null ? null : Font.createFont(Font.TRUETYPE_FONT, in));
			} catch (Exception e) {
				return new FontSet(null);
			}
		});
	}

	/** True when the bundled font could not be read; lines then use the fallback font only. */
	public boolean themeFontMissing() {
		return themeFont == null;
	}

	/** The font to draw {@code text} with at {@code px}, or null if no available font can show all of it. */
	public Font fontFor(String text, float px) {
		if (themeFont != null && themeFont.canDisplayUpTo(text) == -1) {
			return themeFont.deriveFont(px);
		}
		if (fallback.canDisplayUpTo(text) == -1) {
			return fallback.deriveFont(px);
		}
		return null;
	}

	boolean isThemeFont(Font f) {
		return themeFont != null && f.getFontName().equals(themeFont.getFontName());
	}
}
