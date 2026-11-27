package dev.skylyrics.net;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

class SettingsPayloadTest {
	@Test
	void roundTripsEveryKind() {
		SettingsPayload[] all = {
				SettingsPayload.size(1.5f),
				SettingsPayload.distance(7.5f),
				SettingsPayload.sung(0xFFFFAA00),
				SettingsPayload.unsung(0xFFFF66CC),
				SettingsPayload.reset(),
				SettingsPayload.theme("festive"),
				SettingsPayload.mode("sky"),
		};
		for (SettingsPayload p : all) {
			RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), null);
			SettingsPayload.CODEC.encode(buf, p);
			assertEquals(p, SettingsPayload.CODEC.decode(buf));
			assertEquals(0, buf.readableBytes());
		}
	}
}
