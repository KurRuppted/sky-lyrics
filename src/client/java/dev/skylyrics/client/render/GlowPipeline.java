package dev.skylyrics.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.skylyrics.SkyLyrics;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * Render types for the glowing sky text: textured, translucent, full-bright and with NO fog
 * (vanilla's {@code core/position_tex_color} shader has no fog code), so the lyrics stay visible
 * from far away. Depth-tested against terrain (26.3 uses reversed-Z, hence GREATER_THAN_OR_EQUAL)
 * unless {@code seeThrough}; never writes depth, so overlapping layers blend.
 */
public final class GlowPipeline {
	private static final RenderPipeline DEPTH_TESTED = build("pipeline/sky_lyrics", Optional.of(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)));
	private static final RenderPipeline SEE_THROUGH = build("pipeline/sky_lyrics_see_through", Optional.empty());
	private static final Map<Identifier, RenderType[]> TYPES = new HashMap<>();
	private static Method create;

	private GlowPipeline() {
	}

	private static RenderPipeline build(String path, Optional<DepthStencilState> depth) {
		return RenderPipeline.builder()
				.withLocation(SkyLyrics.id(path))
				.withBindGroupLayout(BindGroupLayouts.GLOBALS)
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withVertexShader("core/position_tex_color")
				.withFragmentShader("core/position_tex_color")
				.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
				.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
				.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
				.withPrimitiveTopology(PrimitiveTopology.QUADS)
				.withDepthStencilState(depth)
				.withCull(false)
				.build();
	}

	/** One render type per texture and depth mode; call {@link #forget} when the texture is released. */
	public static RenderType renderType(Identifier texture, boolean seeThrough) {
		RenderType[] pair = TYPES.computeIfAbsent(texture, t -> new RenderType[2]);
		int i = seeThrough ? 1 : 0;
		if (pair[i] == null) {
			RenderSetup setup = RenderSetup.builder(seeThrough ? SEE_THROUGH : DEPTH_TESTED)
					.withTexture("Sampler0", texture, () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
					.sortOnUpload()
					.createRenderSetup();
			pair[i] = create(SkyLyrics.MOD_ID + "_" + texture.getPath().replace('/', '_') + (seeThrough ? "_xray" : ""), setup);
		}
		return pair[i];
	}

	public static void forget(Identifier texture) {
		TYPES.remove(texture);
	}

	/** RenderType.create is package-private in 26.3; names are unobfuscated, so reflection is stable. */
	private static RenderType create(String name, RenderSetup setup) {
		try {
			if (create == null) {
				create = RenderType.class.getDeclaredMethod("create", String.class, RenderSetup.class);
				create.setAccessible(true);
			}
			return (RenderType) create.invoke(null, name, setup);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("Sky Lyrics: cannot create render type", e);
		}
	}
}
