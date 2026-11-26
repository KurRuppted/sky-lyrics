package dev.skylyrics.core;

import java.util.List;

/** Works out what to draw for a song position. Pure and allocation-light: called every frame. */
public final class LyricsView {
	/** A silence longer than this before the next line shows "♪" instead of the last line. */
	static final long GAP_MS = 3_000;
	static final float FADE_MS = 250f;

	private LyricsView() {
	}

	public static ViewState at(TrackInfo track, Lyrics lyrics, long pos) {
		if (track == null) {
			return ViewState.EMPTY;
		}
		if (lyrics != null && lyrics.state() == Lyrics.State.INSTRUMENTAL) {
			return new ViewState(null, null, null, new float[0], 1f, true, null, -1);
		}
		if (lyrics == null || lyrics.state() != Lyrics.State.SYNCED || lyrics.lines().isEmpty()) {
			return new ViewState(null, null, null, new float[0], 1f, false, fallback(track), -1);
		}
		List<Line> lines = lyrics.lines();
		int i = lastStartedAtOrBefore(lines, pos);
		if (i < 0) {
			Line first = lines.get(0);
			return new ViewState(null, null, first, new float[0], 0f, first.startMs() - pos > GAP_MS, null, -1);
		}
		Line line = lines.get(i);
		Line prev = i > 0 ? lines.get(i - 1) : null;
		Line next = i + 1 < lines.size() ? lines.get(i + 1) : null;
		if (pos >= line.endMs() && (next == null || next.startMs() - pos > GAP_MS)) {
			return new ViewState(line, null, next, new float[0], 0f, true, null, -1);
		}
		float alpha = clamp((pos - line.startMs()) / FADE_MS);
		return new ViewState(prev, line, next, progress(lyrics.timing(), line, pos), alpha, false, null, i);
	}

	private static int lastStartedAtOrBefore(List<Line> lines, long pos) {
		int lo = 0, hi = lines.size() - 1, found = -1;
		while (lo <= hi) {
			int mid = (lo + hi) >>> 1;
			if (lines.get(mid).startMs() <= pos) {
				found = mid;
				lo = mid + 1;
			} else {
				hi = mid - 1;
			}
		}
		return found;
	}

	private static float[] progress(Lyrics.Timing timing, Line line, long pos) {
		if (timing != Lyrics.Timing.WORD || line.words().isEmpty()) {
			return new float[0];
		}
		float[] p = new float[line.words().size()];
		for (int i = 0; i < p.length; i++) {
			Word w = line.words().get(i);
			p[i] = clamp((pos - w.startMs()) / (float) Math.max(1, w.endMs() - w.startMs()));
		}
		return p;
	}

	private static String fallback(TrackInfo t) {
		return t.artists().isEmpty() ? t.title() : t.title() + " — " + String.join(", ", t.artists());
	}

	private static float clamp(float v) {
		return Math.max(0f, Math.min(1f, v));
	}
}
