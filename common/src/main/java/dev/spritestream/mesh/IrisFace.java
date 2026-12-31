package dev.spritestream.mesh;

import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder.Vertex;
import net.irisshaders.iris.vertices.sodium.terrain.ChunkVertexExtension;

/** Keep Iris data when replaying a face after the block renderer has moved on. */
record IrisFace(int id, byte type, byte emission, boolean ignoreMidBlock, int baseX, int baseY, int baseZ) {
	static IrisFace capture(Vertex[] vertices, int x, int y, int z) {
		var first = (ChunkVertexExtension) vertices[0];
		for (Vertex vertex : vertices) {
			var v = (ChunkVertexExtension) vertex;
			// Iris feeds world coordinates to beginBlock. Sodium positions are section-relative.
			if ((v.getLocalPosX() & 15) != x || (v.getLocalPosY() & 15) != y || (v.getLocalPosZ() & 15) != z ||
				v.getBlockId() != first.getBlockId() || v.getRenderType() != first.getRenderType() ||
				v.getBlockEmission() != first.getBlockEmission() || v.ignoreMidBlock() != first.ignoreMidBlock()) return null;
		}
		return new IrisFace(first.getBlockId(), first.getRenderType(), first.getBlockEmission(), first.ignoreMidBlock(),
			first.getLocalPosX() - x, first.getLocalPosY() - y, first.getLocalPosZ() - z);
	}

	void restore(Vertex vertex, int x, int y, int z) {
		var v = (ChunkVertexExtension) vertex;
		v.iris$setData(emission, type, id, baseX + x, baseY + y, baseZ + z);
		v.iris$ignoresMidBlock(ignoreMidBlock);
	}
}
