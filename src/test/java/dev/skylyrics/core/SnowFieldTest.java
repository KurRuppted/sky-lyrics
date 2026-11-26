package dev.skylyrics.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;

class SnowFieldTest {
	@Test
	void spawnsInsideTheBoxAroundTheStage() {
		Random r = new Random(1);
		for (int i = 0; i < 500; i++) {
			double[] p = SnowField.aroundStage(r, 100, 120, -50, 1f);
			assertTrue(Math.abs(p[0] - 100) <= SnowField.STAGE_HALF_WIDTH, "x");
			assertTrue(Math.abs(p[2] + 50) <= SnowField.STAGE_HALF_WIDTH, "z");
			assertTrue(p[1] <= 120 + SnowField.ABOVE && p[1] >= 120 - SnowField.BELOW, "y");
		}
	}

	@Test
	void boxGrowsWithTextSize() {
		Random r = new Random(2);
		double maxX = 0;
		for (int i = 0; i < 500; i++) {
			maxX = Math.max(maxX, Math.abs(SnowField.aroundStage(r, 0, 0, 0, 2f)[0]));
		}
		assertTrue(maxX > SnowField.STAGE_HALF_WIDTH, "size 2 should spread wider");
	}

	@Test
	void eightFlakesPerSecondOnAverage() {
		SnowField f = new SnowField();
		int total = 0;
		for (int tick = 0; tick < 200; tick++) {
			total += f.flakesThisTick();
		}
		assertEquals(80, total, 1, "10 seconds of ticks should give about 80 flakes near the stage");
	}

	@Test
	void flurryAroundViewerStaysClose() {
		Random r = new Random(3);
		for (int i = 0; i < 500; i++) {
			double[] p = SnowField.aroundViewer(r, 10, 64, 10);
			assertTrue(Math.abs(p[0] - 10) <= SnowField.VIEWER_RADIUS && Math.abs(p[2] - 10) <= SnowField.VIEWER_RADIUS);
			assertTrue(p[1] >= 64 && p[1] <= 64 + SnowField.VIEWER_ABOVE);
		}
	}
}
