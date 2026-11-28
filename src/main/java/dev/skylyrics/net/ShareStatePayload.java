package dev.skylyrics.net;

import dev.skylyrics.SkyLyrics;
import dev.skylyrics.core.SharedPlayback;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Shared listening, both ways: the DJ's game tells the server what it plays, and the server passes it
 * on to listeners with the DJ's name filled in. Empty strings stand for "none" (no song, can't be shared).
 */
public record ShareStatePayload(String dj, String trackId, String title, String share, long positionMs, boolean playing)
		implements CustomPacketPayload {
	/** Song details are a few hundred characters; anything far bigger is not a real song. */
	public static final int MAX_SHARE = 8_000;
	private static final int MAX_TEXT = 512;

	public static final CustomPacketPayload.Type<ShareStatePayload> TYPE = new CustomPacketPayload.Type<>(SkyLyrics.id("share_state"));

	public static final StreamCodec<RegistryFriendlyByteBuf, ShareStatePayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeUtf(p.dj(), MAX_TEXT);
				buf.writeUtf(p.trackId(), MAX_TEXT);
				buf.writeUtf(p.title(), MAX_TEXT);
				buf.writeUtf(p.share(), MAX_SHARE);
				buf.writeLong(p.positionMs());
				buf.writeBoolean(p.playing());
			},
			buf -> new ShareStatePayload(buf.readUtf(MAX_TEXT), buf.readUtf(MAX_TEXT), buf.readUtf(MAX_TEXT), buf.readUtf(MAX_SHARE),
					buf.readLong(), buf.readBoolean()));

	public ShareStatePayload {
		dj = clip(dj, MAX_TEXT);
		trackId = clip(trackId, MAX_TEXT);
		title = clip(title, MAX_TEXT);
		share = share == null || share.length() > MAX_SHARE ? "" : share;
		positionMs = Math.max(0, positionMs);
	}

	private static String clip(String s, int max) {
		return s == null ? "" : s.length() > max ? s.substring(0, max) : s;
	}

	public static ShareStatePayload of(SharedPlayback p) {
		return p == null ? new ShareStatePayload("", "", "", "", 0, false)
				: new ShareStatePayload("", p.trackId(), p.title(), p.share(), p.positionMs(), p.playing());
	}

	public ShareStatePayload withDj(String name) {
		return new ShareStatePayload(name, trackId, title, share, positionMs, playing);
	}

	public SharedPlayback playback() {
		return new SharedPlayback(trackId, title, share.isEmpty() ? null : share, positionMs, playing);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
