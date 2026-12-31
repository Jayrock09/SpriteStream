package dev.spritestream.mixin.sodium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.spritestream.mesh.TerrainBatch;
import dev.spritestream.MeshShader;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.builder.ChunkMeshBufferBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder.Vertex;
import net.caffeinemc.mods.sodium.client.render.model.MutableQuadViewImpl;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer", remap = false)
abstract class SodiumRendererMixin {
	@Shadow @Final private Vector3f posOffset;
	@Unique private TerrainBatch spritestream$batch;
	@Unique private MeshShader.Format spritestream$format;
	@Unique private BlockState spritestream$state;

	@Inject(method = "prepare", at = @At("HEAD"))
	private void spritestream$begin(CallbackInfo ci) {
		spritestream$batch = null;
		spritestream$format = null;
	}

	@Inject(method = "renderModel", at = @At("HEAD"))
	private void spritestream$model(CallbackInfo ci, @Local(argsOnly = true) BlockState state) {
		spritestream$state = state;
	}

	@WrapOperation(method = "bufferQuad", at = @At(value = "INVOKE",
		target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/builder/ChunkMeshBufferBuilder;push([Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexEncoder$Vertex;I)V"))
	private void spritestream$collect(ChunkMeshBufferBuilder target, Vertex[] vs, int bits, Operation<Void> send,
		@Local(argsOnly = true) MutableQuadViewImpl quad, @Local(argsOnly = true) Material material,
		@Local TextureAtlasSprite sprite) {
		var format = ((MeshShader.Buffer) (Object) target).spritestream$format();
		if (spritestream$format == null) {
			spritestream$format = format;
			spritestream$batch = MeshShader.newBatch(format);
		}
		if (spritestream$batch == null || format != spritestream$format || material.isTranslucent() ||
			!spritestream$batch.collect(target, vs, bits, sprite, quad.sodium$getLightFace(), posOffset, spritestream$state))
			send.call(target, vs, bits);
	}

	@Inject(method = "release", at = @At("HEAD"))
	private void spritestream$end(CallbackInfo ci) {
		var batch = spritestream$batch;
		spritestream$batch = null;
		spritestream$state = null;
		if (batch != null) batch.finish();
	}
}
