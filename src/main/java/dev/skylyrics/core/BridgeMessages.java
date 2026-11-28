package dev.skylyrics.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skylyrics.core.BridgeMessage.ControlStatus;
import dev.skylyrics.core.BridgeMessage.Hello;
import dev.skylyrics.core.BridgeMessage.LyricsUpdate;
import dev.skylyrics.core.BridgeMessage.Playback;
import dev.skylyrics.core.BridgeMessage.TrackChanged;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Parses bridge JSON text frames. Never throws: anything unusable becomes {@link Optional#empty()}. */
public final class BridgeMessages {
	public static final int PROTOCOL = 1;

	private BridgeMessages() {
	}

	public static Optional<BridgeMessage> parse(String json) {
		if (json == null || json.isBlank()) {
			return Optional.empty();
		}
		try {
			JsonElement root = JsonParser.parseString(json);
			if (!root.isJsonObject()) {
				return Optional.empty();
			}
			JsonObject o = root.getAsJsonObject();
			return Optional.ofNullable(switch (str(o, "type")) {
				case "hello" -> hello(o);
				case "track" -> track(o);
				case "lyrics" -> new LyricsUpdate(lyrics(o));
				case "control" -> new ControlStatus(bool(o, "allowed"));
				case "playback" -> new Playback(str(o, "trackId"), bool(o, "isPlaying"), lng(o, "positionMs"), lng(o, "at"));
				default -> null;
			});
		} catch (RuntimeException e) {
			return Optional.empty();
		}
	}

	private static Hello hello(JsonObject o) {
		int protocol = (int) lng(o, "protocol");
		return protocol == PROTOCOL ? new Hello(str(o, "app"), str(o, "version"), protocol) : null;
	}

	private static TrackChanged track(JsonObject o) {
		JsonElement t = required(o, "track");
		if (t.isJsonNull()) {
			return new TrackChanged(null);
		}
		JsonObject to = t.getAsJsonObject();
		List<String> artists = new ArrayList<>();
		for (JsonElement a : required(to, "artists").getAsJsonArray()) {
			artists.add(a.getAsString());
		}
		JsonElement share = to.get("share");
		String shareJson = share != null && share.isJsonObject() ? share.toString() : null;
		return new TrackChanged(new TrackInfo(str(to, "id"), str(to, "title"), artists, optStr(to, "album"), lng(to, "durationMs"), shareJson));
	}

	private static Lyrics lyrics(JsonObject o) {
		Lyrics.State state = Lyrics.State.valueOf(str(o, "state").toUpperCase(Locale.ROOT));
		Lyrics.Timing timing = Lyrics.Timing.valueOf(str(o, "timing").toUpperCase(Locale.ROOT));
		List<Line> lines = new ArrayList<>();
		for (JsonElement le : required(o, "lines").getAsJsonArray()) {
			JsonObject lo = le.getAsJsonObject();
			List<Word> words = new ArrayList<>();
			JsonElement we = lo.get("words");
			if (we != null && we.isJsonArray()) {
				for (JsonElement w : (JsonArray) we) {
					JsonObject wo = w.getAsJsonObject();
					words.add(new Word(lng(wo, "startMs"), lng(wo, "endMs"), str(wo, "text")));
				}
			}
			lines.add(new Line(lng(lo, "startMs"), lng(lo, "endMs"), str(lo, "text"), words, optStr(lo, "romanized"), optStr(lo, "translated")));
		}
		return new Lyrics(str(o, "trackId"), state, timing, lines);
	}

	private static JsonElement required(JsonObject o, String key) {
		JsonElement e = o.get(key);
		if (e == null) {
			throw new IllegalArgumentException("missing " + key);
		}
		return e;
	}

	private static String str(JsonObject o, String key) {
		JsonElement e = required(o, key);
		if (e.isJsonNull()) {
			throw new IllegalArgumentException("null " + key);
		}
		return e.getAsString();
	}

	private static String optStr(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e == null || e.isJsonNull() ? null : e.getAsString();
	}

	private static long lng(JsonObject o, String key) {
		JsonElement e = required(o, key);
		if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
			throw new IllegalArgumentException("not a number: " + key);
		}
		return e.getAsLong();
	}

	private static boolean bool(JsonObject o, String key) {
		JsonElement e = required(o, key);
		if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isBoolean()) {
			throw new IllegalArgumentException("not a boolean: " + key);
		}
		return e.getAsBoolean();
	}
}
