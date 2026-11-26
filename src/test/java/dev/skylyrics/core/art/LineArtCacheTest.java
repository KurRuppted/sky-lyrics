package dev.skylyrics.core.art;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.Test;

class LineArtCacheTest {
	private final Queue<Runnable> pending = new ArrayDeque<>();
	private final Executor manual = pending::add;
	private final List<String> built = new ArrayList<>();
	private final List<String> evicted = new ArrayList<>();

	private LineArtCache<String, String> cache(int capacity) {
		return new LineArtCache<>(capacity, manual, k -> {
			built.add(k);
			return Optional.of("art:" + k);
		}, evicted::add);
	}

	private void runAll() {
		while (!pending.isEmpty()) {
			pending.poll().run();
		}
	}

	@Test
	void buildsOffThreadAndReturnsWhenReady() {
		LineArtCache<String, String> c = cache(4);
		assertEquals(Optional.empty(), c.get("a"));
		assertEquals(Optional.empty(), c.get("a"));
		runAll();
		assertEquals(List.of("a"), built, "requested twice but must build once");
		assertEquals(Optional.of("art:a"), c.get("a"));
	}

	@Test
	void evictsLeastRecentlyUsed() {
		LineArtCache<String, String> c = cache(2);
		c.prefetch("a");
		c.prefetch("b");
		runAll();
		c.get("a");
		c.prefetch("c");
		runAll();
		assertEquals(List.of("art:b"), evicted);
		assertTrue(c.get("a").isPresent());
	}

	@Test
	void keyIncludesSettings() {
		LineArtCache<String, String> c = cache(4);
		c.prefetch("hello|gold");
		c.prefetch("hello|aqua");
		runAll();
		assertEquals(2, built.size());
	}

	@Test
	void clearReleasesAll() {
		LineArtCache<String, String> c = cache(4);
		c.prefetch("a");
		c.prefetch("b");
		runAll();
		c.clear();
		assertEquals(2, evicted.size());
		assertEquals(Optional.empty(), c.get("a"));
	}

	@Test
	void buildFinishingAfterClearIsDropped() {
		LineArtCache<String, String> c = cache(4);
		c.prefetch("a");
		c.clear();
		runAll();
		assertEquals(Optional.empty(), c.get("a"), "a stale build must not come back");
		assertTrue(evicted.isEmpty());
	}

	@Test
	void failedBuildDoesNotThrow() {
		LineArtCache<String, String> c = new LineArtCache<>(4, manual, k -> {
			throw new IllegalStateException("boom");
		}, evicted::add);
		c.prefetch("a");
		assertDoesNotThrow(this::runAll);
		assertEquals(Optional.empty(), c.get("a"));
	}

	@Test
	void errorInBuildIsStoredAsEmpty() {
		LineArtCache<String, String> c = new LineArtCache<>(4, manual, k -> {
			throw new InternalError("AWT failed drawing text");
		}, evicted::add);
		c.prefetch("a");
		assertDoesNotThrow(this::runAll);
		assertEquals(Optional.empty(), c.get("a"));
		assertTrue(pending.isEmpty(), "a failed build must not be retried every frame");
	}

	@Test
	void inFlightEldestDoesNotBlockEviction() {
		LineArtCache<String, String> c = cache(2);
		c.prefetch("a");
		Runnable buildA = pending.poll(); // a stays in flight
		c.prefetch("b");
		c.prefetch("c");
		c.prefetch("d");
		runAll();
		assertEquals(List.of("art:b", "art:c"), evicted.subList(0, 2), "older finished entries are evicted even while a is building");
		buildA.run();
		assertTrue(c.get("a").isPresent());
	}
}
