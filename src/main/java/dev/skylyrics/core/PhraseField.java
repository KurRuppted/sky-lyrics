package dev.skylyrics.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Walk mode: where lyric phrases sit in the world around one player. Each new line is placed
 * {@link #AHEAD} blocks in front of the player's eyes and {@link #SIDE} blocks to the side,
 * alternating left and right. Phrases stay put (players walk past them) until the player is more
 * than {@link #KEEP_DISTANCE} blocks away. A new phrase replaces an old one only if they overlap.
 */
public final class PhraseField {
	/** Default distance ahead; players pick their own with /lyrics distance, from MIN_AHEAD to MAX_AHEAD. */
	public static final double AHEAD = 10.5;
	public static final double MIN_AHEAD = 3;
	public static final double MAX_AHEAD = 20;
	public static final double SIDE = 2;
	/** How far above the player's eyes phrases appear. */
	public static final double ABOVE_EYES = 3.5;
	public static final double KEEP_DISTANCE = 64;
	/** At most this many phrases are up at once; a new one removes the oldest. */
	public static final int MAX = 2;

	/**
	 * One placed phrase. {@code yawDeg} is the direction the text faces (back at the player);
	 * {@code halfWidth}/{@code halfHeight} are in blocks, for overlap checks.
	 */
	public record Phrase(long id, String key, double x, double y, double z, float yawDeg, double halfWidth, double halfHeight, boolean left) {
	}

	private final List<Phrase> phrases = new ArrayList<>();
	private String lastKey;
	private boolean lastLeft;
	private long nextId;

	/**
	 * Places the phrase for line {@code key} (e.g. "trackId#lineIndex") unless it is the line shown last.
	 * {@code width}/{@code height} are the phrase's size in blocks.
	 */
	public Optional<Phrase> show(String key, double eyeX, double eyeY, double eyeZ, float playerYawDeg, double width, double height) {
		return show(key, eyeX, eyeY, eyeZ, playerYawDeg, width, height, AHEAD);
	}

	/** Like {@link #show(String, double, double, double, float, double, double)}, {@code ahead} blocks in front. */
	public Optional<Phrase> show(String key, double eyeX, double eyeY, double eyeZ, float playerYawDeg, double width, double height, double ahead) {
		if (key.equals(lastKey)) {
			return Optional.empty();
		}
		boolean left = lastKey == null || !lastLeft;
		double rad = Math.toRadians(playerYawDeg);
		double fx = -Math.sin(rad), fz = Math.cos(rad); // ahead
		double lx = Math.cos(rad), lz = Math.sin(rad); // the player's left
		double side = left ? SIDE : -SIDE;
		Phrase p = new Phrase(nextId++, key, eyeX + fx * ahead + lx * side, eyeY + ABOVE_EYES, eyeZ + fz * ahead + lz * side,
				Stage.normalize(playerYawDeg + 180f), width / 2, height / 2, left);
		phrases.removeIf(old -> overlaps(old, p));
		phrases.add(p);
		while (phrases.size() > MAX) {
			phrases.remove(0);
		}
		lastKey = key;
		lastLeft = left;
		return Optional.of(p);
	}

	/** Removes phrases more than {@link #KEEP_DISTANCE} blocks from the player. */
	public void forgetFarFrom(double px, double py, double pz) {
		double max2 = KEEP_DISTANCE * KEEP_DISTANCE;
		phrases.removeIf(p -> {
			double dx = p.x() - px, dy = p.y() - py, dz = p.z() - pz;
			return dx * dx + dy * dy + dz * dz > max2;
		});
	}

	public List<Phrase> phrases() {
		return List.copyOf(phrases);
	}

	/** The phrase placed most recently, if it is still kept. */
	public Optional<Phrase> latest() {
		return phrases.isEmpty() || !phrases.get(phrases.size() - 1).key().equals(lastKey) ? Optional.empty()
				: Optional.of(phrases.get(phrases.size() - 1));
	}

	/**
	 * The yaw that turns phrase {@code p} (left-right only) to face a viewer at {@code viewerX, viewerZ},
	 * so it stays readable as players walk past it. Same convention as {@link Phrase#yawDeg()}.
	 */
	public static float facingYaw(Phrase p, double viewerX, double viewerZ) {
		double vx = p.x() - viewerX, vz = p.z() - viewerZ; // viewer looking at the phrase
		if (vx * vx + vz * vz < 1e-6) {
			return p.yawDeg();
		}
		float lookYaw = (float) Math.toDegrees(Math.atan2(-vx, vz));
		return Stage.normalize(lookYaw + 180f);
	}

	public void clear() {
		phrases.clear();
		lastKey = null;
		lastLeft = false;
	}

	private static boolean overlaps(Phrase a, Phrase b) {
		double dx = a.x() - b.x(), dz = a.z() - b.z();
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		return horizontal < a.halfWidth() + b.halfWidth() && Math.abs(a.y() - b.y()) < a.halfHeight() + b.halfHeight();
	}
}
