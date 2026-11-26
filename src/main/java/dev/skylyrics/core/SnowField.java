package dev.skylyrics.core;

import java.util.Random;

/**
 * Where festive snowflakes spawn: a wide box around the stage (it scales with the text size), plus a
 * light flurry around the viewer, since flakes 70+ blocks away are too small to see on their own.
 */
public final class SnowField {
	/** Half the box width around the stage, in blocks at text size 1 (the text is about 60 blocks wide). */
	public static final double STAGE_HALF_WIDTH = 40;
	public static final double ABOVE = 10;
	public static final double BELOW = 30;
	public static final double VIEWER_RADIUS = 16;
	public static final double VIEWER_ABOVE = 12;
	/** Flakes per second near the stage (at 20 ticks per second). */
	static final double PER_SECOND = 8;

	private double carry;

	/** How many stage flakes to spawn this tick, so the average is {@link #PER_SECOND}. */
	public int flakesThisTick() {
		carry += PER_SECOND / 20.0;
		int n = (int) carry;
		carry -= n;
		return n;
	}

	public static double[] aroundStage(Random r, double sx, double sy, double sz, float textScale) {
		double half = STAGE_HALF_WIDTH * textScale;
		return new double[] {
				sx + (r.nextDouble() * 2 - 1) * half,
				sy - BELOW * textScale + r.nextDouble() * (ABOVE + BELOW) * textScale,
				sz + (r.nextDouble() * 2 - 1) * half };
	}

	public static double[] aroundViewer(Random r, double vx, double vy, double vz) {
		return new double[] {
				vx + (r.nextDouble() * 2 - 1) * VIEWER_RADIUS,
				vy + r.nextDouble() * VIEWER_ABOVE,
				vz + (r.nextDouble() * 2 - 1) * VIEWER_RADIUS };
	}
}
