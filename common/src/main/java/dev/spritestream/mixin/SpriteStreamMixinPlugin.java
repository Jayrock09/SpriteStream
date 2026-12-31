package dev.spritestream.mixin;

import dev.spritestream.IrisCompat;
import dev.spritestream.MeshShader;
import dev.spritestream.SpriteStreamMod;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Adds the Iris hooks when a supported Iris is installed (see {@link dev.spritestream.IrisCompat}), only after
 * checking it still has everything they hook
 * ({@link dev.spritestream.IrisHookCheck}). They are not listed in the mixin config, so any
 * other Iris (or no Iris) never sees them, and a changed Iris turns SpriteStream off instead of crashing the game.
 */
public final class SpriteStreamMixinPlugin implements IMixinConfigPlugin {
	@Override
	public void onLoad(final String mixinPackage) {
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(final String targetClassName, final String mixinClassName) {
		return !(mixinClassName.endsWith(".SodiumRendererMixin") || mixinClassName.endsWith(".MeshBufferMixin"))
			|| MeshShader.supported();
	}

	@Override
	public void acceptTargets(final Set<String> myTargets, final Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		if (SpriteStreamMod.DISABLED) {
			return null;
		}
		List<String> iris = new java.util.ArrayList<>(IrisCompat.mixins());
		if (!iris.isEmpty() && MeshShader.supported() && IrisCompat.meshHooks()) {
			iris.addAll(List.of("iris.MeshEncoderMixin", "iris.MeshPipelineMixin", "iris.MeshManagerMixin"));
		}
		return iris.isEmpty() ? null : iris;
	}

	@Override
	public void preApply(final String targetClassName, final ClassNode targetClass, final String mixinClassName, final IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(final String targetClassName, final ClassNode targetClass, final String mixinClassName, final IMixinInfo mixinInfo) {
	}
}
