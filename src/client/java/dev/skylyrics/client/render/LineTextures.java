package dev.skylyrics.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import dev.skylyrics.SkyLyrics;
import dev.skylyrics.core.art.LineArt;
import java.awt.image.BufferedImage;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * GPU textures for built line art. Uploads lazily on the render thread; releases requested from any
 * thread (cache evictions happen on the art thread) are queued and done on the next render.
 */
public final class LineTextures {
	public enum Layer { BASE, LIT, GLOW }

	private static final Map<LineArt, Identifier[]> UPLOADED = new IdentityHashMap<>();
	private static final Queue<LineArt> TO_RELEASE = new ConcurrentLinkedQueue<>();
	private static final AtomicLong NEXT_ID = new AtomicLong();

	private LineTextures() {
	}

	/** Render thread only. */
	public static Identifier texture(LineArt art, Layer layer) {
		Identifier[] ids = UPLOADED.computeIfAbsent(art, a -> new Identifier[3]);
		int i = layer.ordinal();
		if (ids[i] == null) {
			BufferedImage img = switch (layer) {
				case BASE -> art.base();
				case LIT -> art.litLetters();
				case GLOW -> art.glowAtlas();
			};
			Identifier id = SkyLyrics.id("line/" + NEXT_ID.incrementAndGet() + "_" + layer.name().toLowerCase(java.util.Locale.ROOT));
			Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, toNative(img)));
			ids[i] = id;
		}
		return ids[i];
	}

	/** Render thread: uploads at most one not-yet-uploaded layer of {@code art}, spreading upload cost over frames. */
	public static void preloadOne(LineArt art) {
		Identifier[] ids = UPLOADED.get(art);
		for (Layer layer : Layer.values()) {
			boolean exists = layer == Layer.BASE || (layer == Layer.LIT ? art.litLetters() != null : art.glowAtlas() != null);
			if (exists && (ids == null || ids[layer.ordinal()] == null)) {
				texture(art, layer);
				return;
			}
		}
	}

	/** Any thread. */
	public static void releaseLater(LineArt art) {
		TO_RELEASE.add(art);
	}

	/** Render thread: frees textures whose art was evicted. */
	public static void drainReleases() {
		LineArt art;
		while ((art = TO_RELEASE.poll()) != null) {
			Identifier[] ids = UPLOADED.remove(art);
			if (ids != null) {
				for (Identifier id : ids) {
					if (id != null) {
						Minecraft.getInstance().getTextureManager().release(id);
						GlowPipeline.forget(id);
					}
				}
			}
		}
	}

	private static NativeImage toNative(BufferedImage img) {
		int w = img.getWidth(), h = img.getHeight();
		NativeImage out = new NativeImage(w, h, false);
		int[] row = new int[w];
		for (int y = 0; y < h; y++) {
			img.getRGB(0, y, w, 1, row, 0, w);
			for (int x = 0; x < w; x++) {
				out.setPixel(x, y, row[x]);
			}
		}
		return out;
	}
}
