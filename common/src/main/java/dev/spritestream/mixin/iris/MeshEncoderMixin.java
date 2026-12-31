package dev.spritestream.mixin.iris;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.spritestream.mesh.TerrainBatch;
import net.irisshaders.iris.vertices.sodium.terrain.XHFPTerrainVertex;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Iris drops the Sodium material argument. Preserve light, tangent sign and section ID. */
@Mixin(value = XHFPTerrainVertex.class, remap = false)
abstract class MeshEncoderMixin {
	@ModifyExpressionValue(method = "write", at = @At(value = "INVOKE",
		target = "Lnet/irisshaders/iris/vertices/sodium/terrain/XHFPTerrainVertex;packLightAndData(IZI)I"))
	private int spritestream$tiles(int packed, @Local(argsOnly = true, ordinal = 0) int material) {
		return TerrainBatch.encodeIris(packed, material);
	}
}
