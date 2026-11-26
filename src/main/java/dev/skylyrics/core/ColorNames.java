package dev.skylyrics.core;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;

/** Minecraft's 16 chat color names plus #RRGGBB, as opaque ARGB. */
public final class ColorNames {
	private static final Map<String, Integer> BY_NAME = new LinkedHashMap<>();

	static {
		BY_NAME.put("black", 0x000000);
		BY_NAME.put("dark_blue", 0x0000AA);
		BY_NAME.put("dark_green", 0x00AA00);
		BY_NAME.put("dark_aqua", 0x00AAAA);
		BY_NAME.put("dark_red", 0xAA0000);
		BY_NAME.put("dark_purple", 0xAA00AA);
		BY_NAME.put("gold", 0xFFAA00);
		BY_NAME.put("gray", 0xAAAAAA);
		BY_NAME.put("dark_gray", 0x555555);
		BY_NAME.put("blue", 0x5555FF);
		BY_NAME.put("green", 0x55FF55);
		BY_NAME.put("aqua", 0x55FFFF);
		BY_NAME.put("red", 0xFF5555);
		BY_NAME.put("light_purple", 0xFF55FF);
		BY_NAME.put("yellow", 0xFFFF55);
		BY_NAME.put("white", 0xFFFFFF);
	}

	public static final List<String> NAMES = List.copyOf(BY_NAME.keySet());

	private ColorNames() {
	}

	public static OptionalInt parse(String input) {
		if (input == null) {
			return OptionalInt.empty();
		}
		String s = input.trim().toLowerCase(Locale.ROOT);
		Integer named = BY_NAME.get(s);
		if (named != null) {
			return OptionalInt.of(0xFF000000 | named);
		}
		if (s.matches("#[0-9a-f]{6}")) {
			return OptionalInt.of(0xFF000000 | Integer.parseInt(s.substring(1), 16));
		}
		return OptionalInt.empty();
	}

	public static String describe(int argb) {
		int rgb = argb & 0xFFFFFF;
		for (Map.Entry<String, Integer> e : BY_NAME.entrySet()) {
			if (e.getValue() == rgb) {
				return e.getKey();
			}
		}
		return String.format(Locale.ROOT, "#%06X", rgb);
	}
}
