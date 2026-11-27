package dev.skylyrics.net;

import dev.skylyrics.SkyLyrics;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: the player changed one of their own lyric settings with a /lyrics command. */
public record SettingsPayload(Kind kind, float size, int color, String name) implements CustomPacketPayload {
	public enum Kind { SIZE, SUNG, UNSUNG, RESET, THEME, MODE, DISTANCE }

	public static final CustomPacketPayload.Type<SettingsPayload> TYPE = new CustomPacketPayload.Type<>(SkyLyrics.id("settings"));

	public static final StreamCodec<RegistryFriendlyByteBuf, SettingsPayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeEnum(p.kind());
				buf.writeFloat(p.size());
				buf.writeInt(p.color());
				buf.writeUtf(p.name());
			},
			buf -> new SettingsPayload(buf.readEnum(Kind.class), buf.readFloat(), buf.readInt(), buf.readUtf()));

	public static SettingsPayload size(float size) {
		return new SettingsPayload(Kind.SIZE, size, 0, "");
	}

	/** Walk-mode distance in blocks; carried in the {@code size} field. */
	public static SettingsPayload distance(float blocks) {
		return new SettingsPayload(Kind.DISTANCE, blocks, 0, "");
	}

	public static SettingsPayload sung(int argb) {
		return new SettingsPayload(Kind.SUNG, 0, argb, "");
	}

	public static SettingsPayload unsung(int argb) {
		return new SettingsPayload(Kind.UNSUNG, 0, argb, "");
	}

	public static SettingsPayload reset() {
		return new SettingsPayload(Kind.RESET, 0, 0, "");
	}

	public static SettingsPayload theme(String id) {
		return new SettingsPayload(Kind.THEME, 0, 0, id);
	}

	public static SettingsPayload mode(String id) {
		return new SettingsPayload(Kind.MODE, 0, 0, id);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
