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
		assertEquals(Theme.GLOW, c.themeOrDefault());
		assertNull(c.sungColor());
		assertTrue(Files.exists(f));
	}

	@Test
	void pixelDefaultsAreClearlyDifferent() {
		// Plain pixel text has no glow, so sung and unsung must differ in color itself (gold vs light gray), both opaque.
		ClientConfig c = ClientConfig.DEFAULTS;
		assertEquals(0xFFFFC83D, c.sungArgb());
		assertEquals(0xFFB4B4B4, c.unsungArgb());
		assertTrue(rgbDistance(c.sungArgb(), c.unsungArgb()) > 120);
	}

	private static double rgbDistance(int a, int b) {
		int dr = ((a >> 16) & 255) - ((b >> 16) & 255), dg = ((a >> 8) & 255) - ((b >> 8) & 255), db = (a & 255) - (b & 255);
		return Math.sqrt(dr * dr + dg * dg + db * db);
	}

	@Test
	void customColorsOverrideTheTheme() {
		ClientConfig c = ClientConfig.DEFAULTS.withSung(0xFFFF5555).withUnsung(0xFF55FFFF);
		assertEquals(0xFFFF5555, c.sungArgb());
		assertEquals(0xFF55FFFF, c.unsungArgb());
		ClientConfig reset = c.withSung(null).withUnsung(null);
		assertEquals(ClientConfig.DEFAULTS.sungArgb(), reset.sungArgb());
	}

	@Test
	void walkDistanceDefaultsAndStaysInRange() {
		assertEquals(PhraseField.AHEAD, ClientConfig.DEFAULTS.walkDistanceOrDefault());
		assertEquals(7.5, ClientConfig.DEFAULTS.withWalkDistance(7.5).walkDistanceOrDefault());
		assertEquals(3, ClientConfig.DEFAULTS.withWalkDistance(1).walkDistanceOrDefault());
		assertEquals(20, ClientConfig.DEFAULTS.withWalkDistance(50).walkDistanceOrDefault());
		assertEquals(PhraseField.AHEAD, ClientConfig.DEFAULTS.withWalkDistance(0).walkDistanceOrDefault(), "files from before the setting");
	}

	@Test
	void withersChangeOneField() {
		ClientConfig c = ClientConfig.DEFAULTS.withTextScale(1.5f).withTheme(Theme.FESTIVE);
		assertEquals(1.5f, c.textScale());
		assertEquals(Theme.FESTIVE, c.themeOrDefault());
		assertEquals(5544, c.bridgePort());
	}

	@Test
	void festiveUsesWarmWhiteAndAlternatesUnlessCustom() {
		ClientConfig f = ClientConfig.DEFAULTS.withTheme(Theme.FESTIVE);
		assertEquals(0xFFE8DCC8, f.unsungArgb());
		assertTrue(f.festiveAlternate());
		assertFalse(f.withSung(0xFF5555FF).festiveAlternate());
		assertFalse(ClientConfig.DEFAULTS.festiveAlternate());
	}

	@Test
	void walkModeIsTheDefaultAndSwitches() {
		assertEquals(Mode.WALK, ClientConfig.DEFAULTS.modeOrDefault());
		assertEquals(Mode.SKY, ClientConfig.DEFAULTS.withMode(Mode.SKY).modeOrDefault());
		assertEquals(Mode.WALK, new ClientConfig(5544, 1f, "glow", "teleport", null, null, true, true, true, false, 512, 0).modeOrDefault());
	}

	@Test
	void unknownThemeFallsBackToGlow() {
		ClientConfig c = new ClientConfig(5544, 1f, "disco", "walk", null, null, true, true, true, false, 512, 0);
		assertEquals(Theme.GLOW, c.themeOrDefault());
	}

	@Test
	void saveRoundTrips(@TempDir Path dir) {
		Path f = dir.resolve("skylyrics-client.json");
		ClientConfig c = ClientConfig.DEFAULTS.withTextScale(2f).withSung(0xFFFFAA00).withTheme(Theme.FESTIVE);
		ClientConfig.save(f, c);
		assertEquals(c, ClientConfig.load(f));
	}

	@Test
	void migratesOldColorFields(@TempDir Path dir) throws Exception {
		Path f = dir.resolve("skylyrics-client.json");
		Files.writeString(f, "{\"bridgePort\":5545,\"textScale\":1.0,\"currentColor\":-14275,\"dimColor\":-4934476,"
				+ "\"showPrevious\":true,\"showNext\":true,\"showRomanized\":true,\"alwaysVisible\":false,\"maxDrawDistance\":512.0}");
		ClientConfig c = ClientConfig.load(f);
		assertEquals(5545, c.bridgePort());
		assertEquals(Theme.GLOW, c.themeOrDefault());
		assertEquals(PhraseField.AHEAD, c.walkDistanceOrDefault(), "an old file without the distance gets the default");
		String rewritten = Files.readString(f);
		assertTrue(rewritten.contains("\"theme\""), rewritten);
		assertTrue(rewritten.contains("\"mode\""), rewritten);
		assertEquals(Mode.WALK, c.modeOrDefault());
		assertFalse(rewritten.contains("currentColor"), rewritten);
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
