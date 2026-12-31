package dev.spritestream.mixin.iris;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.spritestream.ShaderPatch;
import dev.spritestream.IrisCompat;
import dev.spritestream.IrisMeshPrograms;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.TransformPatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Routes the shader pack's atlas sampling through the pool, for the terrain programs Iris builds on top of
 * Sodium. Shadows use the same mesh decoder for cut-outs but sample the base atlas without the pool.
 */
@Mixin(value = TransformPatcher.class, remap = false)
public abstract class TransformPatcherMixin {
	@ModifyReturnValue(method = "patchSodium", at = @At("RETURN"))
	private static Map<PatchShaderType, String> spritestream$patchTerrain(
		final Map<PatchShaderType, String> result,
		final String name, final String vertex, final String geometry, final String tessControl, final String tessEval, final String fragment,
		final AlphaTest alpha, final Object2ObjectMap<?, String> textureMap, final Set<String> textureOverrides, final boolean shadow,
		final boolean translucent
	) {
		if (result == null || result.get(PatchShaderType.FRAGMENT) == null || !ShaderPatch.enabled()) {
			return result;
		}
		// The result is cached by Iris, so patch a copy rather than the cached map.
		EnumMap<PatchShaderType, String> patched = new EnumMap<>(PatchShaderType.class);
		patched.putAll(result);
		if (!translucent && geometry == null && tessControl == null && tessEval == null && IrisCompat.meshHooks()) {
			var pair = IrisMeshPrograms.patch(result.get(PatchShaderType.VERTEX), result.get(PatchShaderType.FRAGMENT), shadow);
			if (pair != null) {
				patched.put(PatchShaderType.VERTEX, pair.vertex());
				patched.put(PatchShaderType.FRAGMENT, pair.fragment());
			}
		}
		if (!shadow) patched.put(PatchShaderType.FRAGMENT, ShaderPatch.patchIrisFragment(name, patched.get(PatchShaderType.FRAGMENT)));
		return patched;
	}
}
