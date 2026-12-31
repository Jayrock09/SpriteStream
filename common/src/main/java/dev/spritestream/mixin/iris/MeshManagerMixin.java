package dev.spritestream.mixin.iris;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.spritestream.IrisMeshPrograms;
import dev.spritestream.MeshShader;
import dev.spritestream.SpriteStreamMod;
import net.irisshaders.iris.pipeline.PipelineManager;
import net.irisshaders.iris.pipeline.VanillaRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PipelineManager.class, remap = false)
abstract class MeshManagerMixin {
	@Shadow private WorldRenderingPipeline pipeline;
	@Unique private WorldRenderingPipeline spritestream$selected;
	@Unique private boolean spritestream$retired;

	@Inject(method = "destroyPipeline", at = @At("HEAD"))
	private void spritestream$retire(CallbackInfo ci) {
		// Stop starting merges during a reload. Make Iris retire the old section builders
		// even if a failed shader switch brings back the same vertex format.
		spritestream$retired |= spritestream$selected != null;
		spritestream$selected = null;
		MeshShader.select(MeshShader.Format.UNKNOWN);
	}

	@Unique
	private boolean spritestream$select() {
		if (pipeline == spritestream$selected) return false;
		spritestream$selected = pipeline;
		var format = pipeline instanceof VanillaRenderingPipeline ? MeshShader.Format.COMPACT
			: pipeline instanceof IrisMeshPrograms.Owner owner && owner.spritestream$canMerge()
				? MeshShader.Format.IRIS : MeshShader.Format.UNKNOWN;
		if (SpriteStreamMod.DEBUG.contains("mesh")) {
			SpriteStreamMod.LOGGER.info("[SpriteStream] mesh pipeline {} format={}", pipeline.getClass().getSimpleName(), format);
		}
		boolean rebuild = MeshShader.select(format) || spritestream$retired;
		spritestream$retired = false;
		return rebuild && SpriteStreamMod.config.meshMode != dev.spritestream.SpriteStreamConfig.MeshMode.OFF;
	}

	// Use Iris's own rebuild barrier. Even two packs with the same stride can disagree about tiling.
	@ModifyExpressionValue(method = "preparePipeline", at = @At(value = "INVOKE",
		target = "Lnet/irisshaders/iris/shaderpack/materialmap/WorldRenderingSettings;isReloadRequired()Z"))
	private boolean spritestream$reload(boolean reload) {
		return spritestream$select() || reload;
	}

	// Iris skips the reload check when selecting a previously cached dimension.
	@Inject(method = "preparePipeline", at = @At("RETURN"))
	private void spritestream$cached(CallbackInfoReturnable<WorldRenderingPipeline> ci) {
		if (spritestream$select() && Minecraft.getInstance().levelExtractor != null) {
			Minecraft.getInstance().levelExtractor.allChanged();
		}
	}
}
