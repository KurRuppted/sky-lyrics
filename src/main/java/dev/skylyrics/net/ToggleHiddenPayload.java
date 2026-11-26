package dev.skylyrics.net;

import dev.skylyrics.SkyLyrics;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: the player ran {@code /lyrics hide}, so flip their local hide toggle.
 * The command lives on the server because Fabric would not forward other {@code /lyrics}
 * subcommands past a client-side {@code /lyrics} root.
 */
public record ToggleHiddenPayload() implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<ToggleHiddenPayload> TYPE = new CustomPacketPayload.Type<>(SkyLyrics.id("toggle_hidden"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ToggleHiddenPayload> CODEC = StreamCodec.unit(new ToggleHiddenPayload());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
