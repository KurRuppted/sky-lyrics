package dev.skylyrics.core.art;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A small LRU of built line art. {@link #get} never blocks: a missing entry is built on the executor
 * and shows up on a later call. Evicted (and cleared) values go to {@code onEvict} so their GPU
 * textures can be freed. Builds that finish after a {@link #clear()} are dropped.
 */
public final class LineArtCache<K, V> {
	private final int capacity;
	private final Executor executor;
	private final Function<K, Optional<V>> builder;
	private final Consumer<V> onEvict;
	/** Value is null while building, Optional.empty() when the build produced nothing. */
	private final LinkedHashMap<K, Optional<V>> entries = new LinkedHashMap<>(16, 0.75f, true);
	private long generation;

	public LineArtCache(int capacity, Executor executor, Function<K, Optional<V>> builder, Consumer<V> onEvict) {
		this.capacity = capacity;
		this.executor = executor;
		this.builder = builder;
		this.onEvict = onEvict;
	}

	public Optional<V> get(K key) {
		synchronized (this) {
			if (entries.containsKey(key)) {
				Optional<V> v = entries.get(key);
				return v == null ? Optional.empty() : v;
			}
		}
		prefetch(key);
		return Optional.empty();
	}

	public void prefetch(K key) {
		long gen;
		synchronized (this) {
			if (entries.containsKey(key)) {
				return;
			}
			entries.put(key, null);
			gen = generation;
		}
		executor.execute(() -> {
			Optional<V> result;
			try {
				result = builder.apply(key);
			} catch (Throwable t) {
				// Includes Errors (out of memory on a huge line, AWT failures): store "nothing" so the slot never stays stuck.
				System.getLogger("skylyrics").log(System.Logger.Level.WARNING, "Sky Lyrics: could not draw a lyric line", t);
				result = Optional.empty();
			}
			store(key, result, gen);
		});
	}

	private void store(K key, Optional<V> result, long gen) {
		List<V> evicted = new ArrayList<>();
		synchronized (this) {
			if (gen != generation || !entries.containsKey(key)) {
				return;
			}
			entries.put(key, result);
			// Evict the least recently used finished entries; in-flight builds are skipped, never evicted.
			var it = entries.entrySet().iterator();
			while (entries.size() > capacity && it.hasNext()) {
				Map.Entry<K, Optional<V>> e = it.next();
				if (e.getValue() == null) {
					continue;
				}
				it.remove();
				e.getValue().ifPresent(evicted::add);
			}
		}
		evicted.forEach(onEvict);
	}

	public void clear() {
		List<V> evicted = new ArrayList<>();
		synchronized (this) {
			generation++;
			for (Optional<V> v : entries.values()) {
				if (v != null) {
					v.ifPresent(evicted::add);
				}
			}
			entries.clear();
		}
		evicted.forEach(onEvict);
	}
}
