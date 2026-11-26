package dev.skylyrics.core;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StageTest {
	private static final String OW = "minecraft:overworld";

	@Test
	void placesInFrontFacingSouth() {
		Stage s = Stage.place(OW, 0, 64, 0, 0f, 320, 70, 40);
		assertEquals(0, s.x(), 1e-6);
		assertEquals(70, s.z(), 1e-6);
		assertEquals(104, s.y(), 1e-6);
		assertEquals(-180f, s.yawDeg(), 1e-4);
		assertEquals(OW, s.dimension());
	}

	@Test
	void placesInFrontFacingWest() {
		Stage s = Stage.place(OW, 10, 64, 5, 90f, 320, 70, 40);
		assertEquals(-60, s.x(), 1e-6);
		assertEquals(5, s.z(), 1e-6);
		assertEquals(-90f, s.yawDeg(), 1e-4);
	}

	@Test
	void clampsBelowBuildLimit() {
		assertEquals(310, Stage.place(OW, 0, 300, 0, 0f, 320, 70, 40).y(), 1e-6);
	}

	@Test
	void visibleOnlyInSameDimensionWithinCap() {
		Stage s = new Stage(OW, 0, 100, 0, 0f);
		assertTrue(s.visibleFrom(OW, 100, 100, 0, 512));
		assertFalse(s.visibleFrom("minecraft:the_nether", 0, 100, 0, 512));
		assertFalse(s.visibleFrom(OW, 600, 100, 0, 512));
	}

	@Test
	void storeRoundTripsAndHandlesMissingAndCorrupt(@TempDir Path dir) throws Exception {
		Path f = dir.resolve("skylyrics_stage.json");
		assertEquals(Optional.empty(), StageStore.load(f));
		Stage s = new Stage(OW, 1.5, 104, -70.25, -180f);
		StageStore.save(f, Optional.of(s));
		assertEquals(Optional.of(s), StageStore.load(f));
		StageStore.save(f, Optional.empty());
		assertFalse(Files.exists(f));
		Files.writeString(f, "{not json");
		assertEquals(Optional.empty(), StageStore.load(f));
		Files.writeString(f, "{\"dimension\":\"minecraft:overworld\"}");
		assertEquals(Optional.empty(), StageStore.load(f));
	}

	@Test
	void serverConfigWritesDefaults(@TempDir Path dir) throws Exception {
		Path f = dir.resolve("config").resolve("skylyrics-server.json");
		ServerConfig c = ServerConfig.load(f);
		assertEquals(new ServerConfig(false, 70, 40), c);
		assertTrue(Files.exists(f));
		Files.writeString(f, "{\"opsOnly\":true,\"distance\":90,\"heightAbove\":30}");
		assertEquals(new ServerConfig(true, 90, 30), ServerConfig.load(f));
		Files.writeString(f, "garbage");
		assertEquals(new ServerConfig(false, 70, 40), ServerConfig.load(f));
	}
}
