package dev.spritestream.mixin.sodium;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import dev.spritestream.ShaderPatch;
import dev.spritestream.StreamManager;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.SodiumTerrainPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Declares the pool's textures and sprite table on Sodium's terrain pipelines. Since Sodium 0.9.4 for 26.4,
 * every terrain pipeline (opaque, translucent and each OIT stage) is built in one place.
 */
@Mixin(value = SodiumTerrainPipelines.class, remap = false)
public abstract class TerrainPipelinesMixin {
	@Redirect(
		method = "createShader",
		at = @At(
			value = "INVOKE",
			target = "Lcom/mojang/blaze3d/pipeline/RenderPipeline$Builder;withBindGroupLayout(Lcom/mojang/renderpearl/api/pipeline/BindGroupLayout;)Lcom/mojang/blaze3d/pipeline/RenderPipeline$Builder;",
			ordinal = 0
		)
	)
	private static RenderPipeline.Builder spritestream$addBindGroup(final RenderPipeline.Builder builder, final BindGroupLayout layout) {
		// Unpatched shaders (SpriteStream disabled) must not declare bindings nothing ever binds.
		if (!ShaderPatch.enabled()) {
			return builder.withBindGroupLayout(layout);
		}
		return builder.withBindGroupLayout(layout).withBindGroupLayout(StreamManager.BIND_GROUP);
	}
}
