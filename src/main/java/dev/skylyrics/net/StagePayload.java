package dev.skylyrics.net;

import dev.skylyrics.SkyLyrics;
import dev.skylyrics.core.Stage;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: where the lyrics stage is, or that there is none. */
public record StagePayload(Optional<Stage> stage) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<StagePayload> TYPE = new CustomPacketPayload.Type<>(SkyLyrics.id("stage"));

	public static final StreamCodec<RegistryFriendlyByteBuf, StagePayload> CODEC = StreamCodec.of(
			(buf, payload) -> {
				buf.writeBoolean(payload.stage().isPresent());
				payload.stage().ifPresent(s -> {
					buf.writeUtf(s.dimension());
					buf.writeDouble(s.x());
					buf.writeDouble(s.y());
					buf.writeDouble(s.z());
					buf.writeFloat(s.yawDeg());
				});
			},
			buf -> new StagePayload(buf.readBoolean()
					? Optional.of(new Stage(buf.readUtf(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat()))
					: Optional.empty()));

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
