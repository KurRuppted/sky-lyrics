package dev.skylyrics.client;

import dev.skylyrics.core.ListenSync;
import dev.skylyrics.core.SessionState;
import dev.skylyrics.core.SharedPlayback;
import dev.skylyrics.net.ShareRolePayload;
import dev.skylyrics.net.ShareRolePayload.Role;
import dev.skylyrics.net.ShareStatePayload;
import java.util.Objects;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Shared listening on this game. As the DJ it reports what this player's Tunebox plays to the server
 * (on every change, and once a second while playing). As a listener it gets the DJ's reports and asks
 * this player's Tunebox to play the same song at the same point ({@link ListenSync}).
 * Everything here runs on the client thread.
 */
final class ShareClient {
	/** How often the DJ re-reports a playing song, in ticks (1 s). */
	private static final int REPORT_TICKS = 20;
	/** How often a listener checks it is still in time, in ticks (0.25 s). */
	private static final int SYNC_TICKS = 5;
	/** A DJ position this far from where the last report said it would be counts as a seek. */
	private static final long SEEK_MS = 1_500;

	private final SessionState session;
	private final Consumer<String> toTunebox;
	private Role role = Role.NONE;
	private String djName = "";
	private final ListenSync sync = new ListenSync();
	private int ticks;
	private SharedPlayback lastSent;
	private long lastSentAtMs;
	private boolean sentOnce;
	private boolean warnedControl;
	private String warnedUnshareable;

	ShareClient(SessionState session, Consumer<String> toTunebox) {
		this.session = session;
		this.toTunebox = toTunebox;
	}

	void onRole(ShareRolePayload p, Minecraft mc) {
		role = p.role();
		djName = p.dj();
		sync.clear();
		lastSent = null;
		sentOnce = false;
		warnedControl = false;
		warnedUnshareable = null;
		if (role == Role.LISTENER && mc.player != null) {
			if (!session.connected()) {
				mc.player.sendSystemMessage(Component.literal("Open TunedBox so it can play the DJ's music."));
			} else if (!session.controlAllowed()) {
				warnControl(mc);
			}
		}
	}

	void onState(ShareStatePayload p) {
		if (role == Role.LISTENER) {
			djName = p.dj();
			sync.target(p.playback(), System.currentTimeMillis());
		}
	}

	void reset() {
		role = Role.NONE;
		djName = "";
		sync.clear();
		lastSent = null;
	}

	void tick(Minecraft mc) {
		ticks++;
		long now = System.currentTimeMillis();
		if (role == Role.DJ) {
			report(now);
		} else if (role == Role.LISTENER && ticks % SYNC_TICKS == 0) {
			follow(mc, now);
		}
	}

	private void report(long now) {
		if (!ClientPlayNetworking.canSend(ShareStatePayload.TYPE)) {
			return;
		}
		SharedPlayback p = session.playing(now).orElse(null);
		boolean changed;
		if (lastSent == null || p == null) {
			changed = !sentOnce || (lastSent == null) != (p == null);
		} else {
			long expected = lastSent.positionMs() + (lastSent.playing() ? now - lastSentAtMs : 0);
			changed = !p.trackId().equals(lastSent.trackId()) || p.playing() != lastSent.playing()
					|| !Objects.equals(p.share(), lastSent.share()) || Math.abs(p.positionMs() - expected) > SEEK_MS;
		}
		boolean due = ticks % REPORT_TICKS == 0 && p != null && p.playing();
		if (!changed && !due) {
			return;
		}
		ClientPlayNetworking.send(ShareStatePayload.of(p));
		lastSent = p;
		lastSentAtMs = now;
		sentOnce = true;
	}

	private void follow(Minecraft mc, long now) {
		SharedPlayback target = sync.target().orElse(null);
		if (target == null || !session.connected()) {
			return;
		}
		if (target.share() == null && !target.trackId().isEmpty()) {
			if (!target.trackId().equals(warnedUnshareable) && mc.player != null) {
				warnedUnshareable = target.trackId();
				mc.player.sendOverlayMessage(Component.literal(djName + "'s song is only on their computer, so it can't be shared."));
			}
			return;
		}
		if (!session.controlAllowed()) {
			warnControl(mc);
			return;
		}
		warnedControl = false;
		sync.next(session.playing(now).orElse(null), now).ifPresent(toTunebox);
	}

	private void warnControl(Minecraft mc) {
		if (warnedControl || mc.player == null) {
			return;
		}
		warnedControl = true;
		mc.player.sendSystemMessage(Component.literal(
				"To listen along, turn on \"Let Minecraft control playback\" in TunedBox: Settings, Integrations, Minecraft lyrics bridge."));
	}
}
