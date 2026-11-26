package dev.skylyrics.core;

/**
 * Where the lyrics hang: a point in one dimension, and the yaw (Minecraft
 * convention, 0 = facing +Z) the text faces.
 */
public record Stage(String dimension, double x, double y, double z, float yawDeg) {
	/** Places a stage {@code distance} blocks in front of a player, {@code heightAbove} blocks up, facing back at them. */
	public static Stage place(String dimension, double px, double py, double pz, float playerYawDeg, int maxBuildY,
			double distance, double heightAbove) {
		double rad = Math.toRadians(playerYawDeg);
		double x = px - Math.sin(rad) * distance;
		double z = pz + Math.cos(rad) * distance;
		double y = Math.min(py + heightAbove, maxBuildY - 10);
		return new Stage(dimension, x, y, z, normalize(playerYawDeg + 180f));
	}

	public boolean visibleFrom(String viewerDimension, double vx, double vy, double vz, double maxDistance) {
		if (!dimension.equals(viewerDimension)) {
			return false;
		}
		double dx = x - vx, dy = y - vy, dz = z - vz;
		return dx * dx + dy * dy + dz * dz <= maxDistance * maxDistance;
	}

	static float normalize(float yaw) {
		float r = yaw % 360f;
		if (r >= 180f) {
			r -= 360f;
		} else if (r < -180f) {
			r += 360f;
		}
		return r;
	}
}
