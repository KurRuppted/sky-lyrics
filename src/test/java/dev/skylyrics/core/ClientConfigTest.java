package dev.skylyrics.core;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ClientConfigTest {
	@Test
	void writesDefaultsWhenMissing(@TempDir Path dir) {
		Path f = dir.resolve("skylyrics-client.json");
		ClientConfig c = ClientConfig.load(f);
		assertEquals(ClientConfig.DEFAULTS, c);
		assertEquals(5544, c.bridgePort());
		assertEquals(512, c.maxDrawDistance());
		assertFalse(c.alwaysVisible());
		assertTrue(Files.exists(f));
	}

	@Test
	void readsOwnerEdits(@TempDir Path dir) throws Exception {
		Path f = dir.resolve("skylyrics-client.json");
		ClientConfig.load(f);
		Files.writeString(f, Files.readString(f).replace("5544", "5545").replace("\"alwaysVisible\": false", "\"alwaysVisible\": true"));
		ClientConfig c = ClientConfig.load(f);
		assertEquals(5545, c.bridgePort());
		assertTrue(c.alwaysVisible());
	}

	@Test
	void brokenOrOutOfRangeFallsBackToDefaults(@TempDir Path dir) throws Exception {
		Path f = dir.resolve("skylyrics-client.json");
		Files.writeString(f, "{oops");
		assertEquals(ClientConfig.DEFAULTS, ClientConfig.load(f));
		Files.writeString(f, "{\"bridgePort\":99999}");
		assertEquals(ClientConfig.DEFAULTS, ClientConfig.load(f));
	}
}
