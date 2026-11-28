package dev.skylyrics.client;

import dev.skylyrics.SkyLyrics;
import dev.skylyrics.core.BridgeMessage;
import dev.skylyrics.core.BridgeMessages;
import dev.skylyrics.core.SessionState;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Read-only connection to the local Tunebox bridge on 127.0.0.1. Runs on its own
 * daemon thread and reconnects with backoff (1 s, 2 s, 5 s, then every 10 s).
 * Nothing it does can block or crash the game: every failure just means "disconnected".
 */
public final class BridgeClient {
	private static final long[] BACKOFF_MS = { 1_000, 2_000, 5_000, 10_000 };

	private final int port;
	private final SessionState state;
	private volatile boolean running;
	private volatile WebSocket socket;
	private volatile CompletableFuture<WebSocket> sending;
	private Thread thread;

	public BridgeClient(int port, SessionState state) {
		this.port = port;
		this.state = state;
	}

	public synchronized void start() {
		if (running) {
			return;
		}
		running = true;
		thread = new Thread(this::loop, "SkyLyrics bridge");
		thread.setDaemon(true);
		thread.start();
	}

	public synchronized void stop() {
		running = false;
		WebSocket s = socket;
		if (s != null) {
			s.abort();
		}
		if (thread != null) {
			thread.interrupt();
			thread = null;
		}
		state.disconnected();
	}

	/** Sends a text frame to Tunebox (a shared-listening command); dropped when not connected or still sending the last one. */
	public void send(String text) {
		WebSocket s = socket;
		CompletableFuture<WebSocket> prev = sending;
		if (s == null || s.isOutputClosed() || (prev != null && !prev.isDone())) {
			return;
		}
		try {
			sending = s.sendText(text, true);
		} catch (RuntimeException e) {
			// The connection is going away; the reconnect loop takes it from here.
		}
	}

	private void loop() {
		HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
		URI uri = URI.create("ws://127.0.0.1:" + port + "/");
		int attempt = 0;
		while (running) {
			Listener listener = new Listener();
			try {
				socket = http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(2)).buildAsync(uri, listener).get(3, TimeUnit.SECONDS);
				listener.closed.await();
			} catch (InterruptedException e) {
				break;
			} catch (Exception e) {
				// Tunebox not running or bridge off: expected, stay quiet.
			} finally {
				WebSocket s = socket;
				socket = null;
				if (s != null) {
					s.abort();
				}
				state.disconnected();
			}
			attempt = listener.greeted ? 0 : Math.min(attempt + 1, BACKOFF_MS.length);
			if (!running) {
				break;
			}
			try {
				Thread.sleep(BACKOFF_MS[Math.max(0, attempt - 1)]);
			} catch (InterruptedException e) {
				break;
			}
		}
	}

	private final class Listener implements WebSocket.Listener {
		final CountDownLatch closed = new CountDownLatch(1);
		volatile boolean greeted;
		private final StringBuilder buffer = new StringBuilder();

		@Override
		public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
			buffer.append(data);
			if (last) {
				String text = buffer.toString();
				buffer.setLength(0);
				try {
					BridgeMessages.parse(text).ifPresent(m -> {
						if (m instanceof BridgeMessage.Hello) {
							greeted = true;
						}
						state.accept(m, System.currentTimeMillis());
					});
				} catch (RuntimeException e) {
					SkyLyrics.LOGGER.warn("Sky Lyrics: ignored a bridge message", e);
				}
			}
			ws.request(1);
			return null;
		}

		@Override
		public CompletionStage<?> onClose(WebSocket ws, int statusCode, String reason) {
			closed.countDown();
			return CompletableFuture.completedFuture(null);
		}

		@Override
		public void onError(WebSocket ws, Throwable error) {
			closed.countDown();
		}
	}
}
