package dev.spritestream.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import dev.spritestream.MeshShader;
import dev.spritestream.SpriteStreamConfig.MeshMode;
import dev.spritestream.SpriteStreamMod;
import dev.spritestream.ShaderPatch;
import org.spongepowered.asm.mixin.Unique;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Check both stages together so a resource pack overriding a stage can opt out safely. */
@Mixin(ShaderManager.Configs.class)
public abstract class ShaderConfigsMixin {
	@Unique private static final ThreadLocal<Boolean> spritestream$readingPair = new ThreadLocal<>();

	@ModifyReturnValue(method = "getShader", at = @At("RETURN"))
	private String spritestream$patch(final String source, final Identifier id, final ShaderType type) {
		if (source == null || !ShaderPatch.SODIUM_TERRAIN.equals(id) || !ShaderPatch.enabled()
				|| spritestream$readingPair.get() != null) return source;
		boolean tiled = false;
		if (SpriteStreamMod.config.meshMode == MeshMode.TILED && MeshShader.supported()) {
			spritestream$readingPair.set(true);
			try {
				boolean vertex = type == ShaderType.VERTEX;
				String other = ((ShaderManager.Configs) (Object) this).getShader(id, vertex ? ShaderType.FRAGMENT : ShaderType.VERTEX);
				tiled = vertex ? MeshShader.enable(source, other) : MeshShader.enable(other, source);
				if (vertex && tiled) return MeshShader.vertex(source);
			} finally {
				spritestream$readingPair.remove();
			}
		}
		return type == ShaderType.FRAGMENT ? ShaderPatch.patchSodiumFragment(source, tiled) : source;
	}
}
