package dev.skylyrics.net;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.skylyrics.core.Stage;
import io.netty.buffer.Unpooled;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

class StagePayloadTest {
	private static StagePayload roundTrip(StagePayload p) {
		RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), null);
		StagePayload.CODEC.encode(buf, p);
		StagePayload back = StagePayload.CODEC.decode(buf);
		assertEquals(0, buf.readableBytes());
		return back;
	}

	@Test
	void stageRoundTrips() {
		StagePayload p = new StagePayload(Optional.of(new Stage("minecraft:overworld", 12.5, 104, -70.25, -180f)));
		assertEquals(p, roundTrip(p));
	}

	@Test
	void noStageRoundTrips() {
		StagePayload p = new StagePayload(Optional.empty());
		assertEquals(p, roundTrip(p));
	}
}
