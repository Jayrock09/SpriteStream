package dev.spritestream.mixin.sodium;

import dev.spritestream.MeshShader;
import dev.spritestream.MeshShader.Format;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.builder.ChunkMeshBufferBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Identify the actual destination format once, without querying Iris on chunk workers. */
@Mixin(value = ChunkMeshBufferBuilder.class, remap = false)
abstract class MeshBufferMixin implements MeshShader.Buffer {
	@Unique private Format spritestream$format;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void spritestream$identify(ChunkVertexType type, int initialCapacity, CallbackInfo ci) {
		spritestream$format = type == ChunkMeshFormats.COMPACT ? Format.COMPACT :
			type.getClass().getName().equals("net.irisshaders.iris.vertices.sodium.terrain.XHFPModelVertexType")
				? Format.IRIS : Format.UNKNOWN;
	}

	@Override
	public Format spritestream$format() {
		return spritestream$format;
	}
}
