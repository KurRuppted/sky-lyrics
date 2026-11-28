package dev.skylyrics.net;

import dev.skylyrics.SkyLyrics;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: this player's part in shared listening (sending as the DJ, following one, or neither). */
public record ShareRolePayload(Role role, String dj) implements CustomPacketPayload {
	public enum Role { NONE, DJ, LISTENER }

	public static final CustomPacketPayload.Type<ShareRolePayload> TYPE = new CustomPacketPayload.Type<>(SkyLyrics.id("share_role"));

	public static final StreamCodec<RegistryFriendlyByteBuf, ShareRolePayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeEnum(p.role());
				buf.writeUtf(p.dj(), 64);
			},
			buf -> new ShareRolePayload(buf.readEnum(Role.class), buf.readUtf(64)));

	public ShareRolePayload {
		dj = dj == null ? "" : dj.length() > 64 ? dj.substring(0, 64) : dj;
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
