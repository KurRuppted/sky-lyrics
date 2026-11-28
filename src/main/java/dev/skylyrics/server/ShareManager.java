package dev.skylyrics.server;

import dev.skylyrics.net.ShareRolePayload;
import dev.skylyrics.net.ShareRolePayload.Role;
import dev.skylyrics.net.ShareStatePayload;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Shared listening on this server: one DJ, whose game reports what their Tunebox plays, and the players
 * listening along, who get each report passed on so their own Tunebox can play the same song in time.
 * Everything runs on the server thread.
 */
public final class ShareManager {
	private static UUID dj;
	private static String djName = "";
	private static ShareStatePayload last;
	private static final Set<UUID> listeners = new HashSet<>();

	private ShareManager() {
	}

	public static boolean isDj(ServerPlayer p) {
		return p.getUUID().equals(dj);
	}

	public static boolean hasDj() {
		return dj != null;
	}

	public static String djName() {
		return djName;
	}

	/** Makes {@code p} the DJ (replacing any other) and tells everyone with the mod. */
	public static void becomeDj(MinecraftServer server, ServerPlayer p) {
		ServerPlayer old = dj == null ? null : server.getPlayerList().getPlayer(dj);
		if (old != null && old != p) {
			sendRole(old, Role.NONE, "");
		}
		dj = p.getUUID();
		djName = p.getName().getString();
		last = null;
		listeners.remove(dj);
		sendRole(p, Role.DJ, djName);
		for (UUID id : listeners) {
			ServerPlayer l = server.getPlayerList().getPlayer(id);
			if (l != null) {
				sendRole(l, Role.LISTENER, djName);
			}
		}
		announce(server, djName + " is now the DJ. Type /lyrics listen to listen along.");
	}

	/** Ends shared listening; listeners stay signed up for the next DJ. */
	public static void stopDj(MinecraftServer server) {
		if (dj == null) {
			return;
		}
		ServerPlayer p = server.getPlayerList().getPlayer(dj);
		if (p != null) {
			sendRole(p, Role.NONE, "");
		}
		announce(server, djName + " stopped being the DJ.");
		endDj();
	}

	/** Adds or removes {@code p} as a listener; returns true when they are now listening. */
	public static boolean toggleListen(ServerPlayer p) {
		if (listeners.remove(p.getUUID())) {
			sendRole(p, Role.NONE, "");
			return false;
		}
		listeners.add(p.getUUID());
		sendRole(p, Role.LISTENER, djName);
		if (last != null) {
			send(p, last);
		}
		return true;
	}

	/** A report from a player's game; only the DJ's are passed on. */
	public static void onState(MinecraftServer server, ServerPlayer from, ShareStatePayload state) {
		if (!isDj(from)) {
			return;
		}
		last = state.withDj(djName);
		for (UUID id : listeners) {
			ServerPlayer p = server.getPlayerList().getPlayer(id);
			if (p != null) {
				send(p, last);
			}
		}
	}

	public static void onLeave(MinecraftServer server, ServerPlayer p) {
		listeners.remove(p.getUUID());
		if (isDj(p)) {
			announce(server, djName + " left, so shared listening stopped.");
			endDj();
		}
	}

	public static void clear() {
		endDj();
		listeners.clear();
	}

	private static void endDj() {
		dj = null;
		djName = "";
		last = null;
	}

	private static void sendRole(ServerPlayer p, Role role, String name) {
		if (ServerPlayNetworking.canSend(p, ShareRolePayload.TYPE)) {
			ServerPlayNetworking.send(p, new ShareRolePayload(role, name));
		}
	}

	private static void send(ServerPlayer p, ShareStatePayload state) {
		if (ServerPlayNetworking.canSend(p, ShareStatePayload.TYPE)) {
			ServerPlayNetworking.send(p, state);
		}
	}

	private static void announce(MinecraftServer server, String text) {
		for (ServerPlayer p : PlayerLookup.all(server)) {
			if (ServerPlayNetworking.canSend(p, ShareRolePayload.TYPE)) {
				p.sendSystemMessage(Component.literal(text));
			}
		}
	}
}
