package dev.spritestream.mixin.iris;

import dev.spritestream.IrisMeshPrograms;
import java.util.function.BiFunction;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.pipeline.programs.ShaderSupplier;
import net.irisshaders.iris.pipeline.transform.Patch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = IrisRenderingPipeline.class, remap = false)
abstract class MeshPipelineMixin implements IrisMeshPrograms.Owner {
	@Unique private final IrisMeshPrograms spritestream$programs = new IrisMeshPrograms();

	@ModifyArg(method = "<init>", at = @At(value = "INVOKE",
		target = "Lnet/irisshaders/iris/pipeline/programs/ShaderLoadingMap;<init>(Ljava/util/function/BiFunction;)V"), index = 0)
	private BiFunction<ShaderKey, Patch, ShaderSupplier> spritestream$track(BiFunction<ShaderKey, Patch, ShaderSupplier> factory) {
		return (key, patch) -> spritestream$programs.load(key, patch, factory);
	}

	@Override
	public boolean spritestream$canMerge() {
		return spritestream$programs.ready(((IrisRenderingPipeline) (Object) this).getShaderMap());
	}
}
