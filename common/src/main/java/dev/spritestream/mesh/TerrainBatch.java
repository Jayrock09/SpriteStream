package dev.spritestream.mesh;

import dev.spritestream.SpriteStreamMod;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.builder.ChunkMeshBufferBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder.Vertex;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

/** Per section, one sparse grid for each facing and slice. Never retain sprites across rebuilds. */
public final class TerrainBatch {
	private static final AtomicInteger LOGS = new AtomicInteger();
	private static final AtomicInteger IRIS_LOGS = new AtomicInteger();
	private static final boolean DEBUG = SpriteStreamMod.DEBUG.contains("mesh");
	private final Tile[][] slices = new Tile[96][];
	private final Vertex[] scratch = Vertex.uninitializedQuad();
	private final boolean tiled;
	private final boolean iris;
	private int inputs;

	public TerrainBatch(boolean tiled, boolean iris) {
		this.tiled = tiled;
		this.iris = iris;
	}

	private record Tile(ChunkMeshBufferBuilder target, BlockState state, TextureAtlasSprite sprite,
			int bits, int order, int mapping, int color, int light, float ao, IrisFace data) {
		boolean matches(Tile b, boolean tiled) {
			return b != null && target == b.target && state == b.state && sprite == b.sprite && bits == b.bits
				&& color == b.color && light == b.light && ao == b.ao && (!tiled || mapping == b.mapping)
				&& java.util.Objects.equals(data, b.data);
		}
	}

	private static int endpoint(float value, float low, float high) {
		return value == low ? 0 : value == high ? 1 : -1;
	}

	// Two bits per corner, indexed by its position on the face. Opposites must stay opposite.
	static boolean orthogonal(int mapping) {
		return ((mapping ^ (mapping >> 6)) & 3) == 3 && (((mapping >> 2) ^ (mapping >> 4)) & 3) == 3
			&& ((mapping ^ (mapping >> 2)) & 3) != 0 && ((mapping ^ (mapping >> 4)) & 3) != 0;
	}

	public boolean collect(ChunkMeshBufferBuilder target, Vertex[] vertices, int bits, TextureAtlasSprite sprite,
			Direction dir, Vector3f offset, BlockState state) {
		if (dir == null) return false;
		int x = (int) offset.x, y = (int) offset.y, z = (int) offset.z;
		if (offset.x != x || offset.y != y || offset.z != z || ((x | y | z) & ~15) != 0) return false;
		Vertex first = vertices[0];
		Axis axis = dir.getAxis();
		int side = dir.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
		int slice = dir.get3DDataValue() * 16 + (axis == Axis.X ? x : axis == Axis.Y ? y : z);
		int cell = (axis == Axis.X ? z : x) + 16 * (axis == Axis.Y ? z : y);
		Tile[] grid = slices[slice];
		if (grid != null && grid[cell] != null) {
			// Replay a layered face before the overlay that follows it.
			emit(grid[cell], axis, cell, slice % 16 + side, side, 1, 1);
			grid[cell] = null;
			inputs--;
			return false;
		}
		if ((first.color >>> 24) != 255 || sprite == null || state == null || sprite.isAnimated() || (bits & ~7) != 0) return false;
		int size = sprite.contents().width();
		if (size != sprite.contents().height() || size < 2 || size > 32768 || Integer.bitCount(size) != 1) return false;
		int order = 0, mapping = 0, corners = 0;
		for (int n = 0; n < 4; n++) {
			Vertex v = vertices[n];
			if (v.color != first.color || v.light != first.light || v.ao != first.ao) return false;
			float dx = v.x - x, dy = v.y - y, dz = v.z - z;
			if ((axis == Axis.X ? dx : axis == Axis.Y ? dy : dz) != side) return false;
			int i = endpoint(axis == Axis.X ? dz : dx, 0, 1);
			int k = endpoint(axis == Axis.Y ? dz : dy, 0, 1);
			int u = endpoint(v.u, sprite.getU0(), sprite.getU1());
			int w = endpoint(v.v, sprite.getV0(), sprite.getV1());
			if ((i | k | u | w) < 0) return false;
			int corner = i + 2 * k;
			corners |= 1 << corner;
			order |= corner << (n * 2);
			mapping |= (u + 2 * w) << (corner * 2);
		}
		if (corners != 15 || !orthogonal(mapping)) return false;
		IrisFace data = iris ? IrisFace.capture(vertices, x, y, z) : null;
		if (iris && data == null) return false;
		if (grid == null) grid = slices[slice] = new Tile[256];
		grid[cell] = new Tile(target, state, sprite, bits, order, mapping, first.color, first.light, first.ao, data);
		inputs++;
		return true;
	}

	public void finish() {
		int outputs = 0;
		int limit = tiled ? (iris ? 3 : 16) : 4;
		for (int s = 0; s < slices.length; s++) {
			Tile[] grid = slices[s];
			if (grid == null) continue;
			Direction dir = Direction.from3DDataValue(s / 16);
			int plane = s % 16 + (dir.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0);
			for (int cell = 0; cell < 256; cell++) {
				Tile tile = grid[cell];
				if (tile == null) continue;
				int width = 1, height = 1;
				while (width < limit && cell % 16 + width < 16 && tile.matches(grid[cell + width], tiled)) width++;
				rows: while (height < limit && cell / 16 + height < 16) {
					for (int i = 0; i < width; i++) {
						if (!tile.matches(grid[cell + height * 16 + i], tiled)) break rows;
					}
					height++;
				}
				for (int row = cell; row < cell + height * 16; row += 16) Arrays.fill(grid, row, row + width, null);
				emit(tile, dir.getAxis(), cell, plane, plane - s % 16, width, height);
				outputs++;
			}
		}
		if (DEBUG && inputs > 8 && (iris ? IRIS_LOGS : LOGS).getAndIncrement() < 50) {
			SpriteStreamMod.LOGGER.info("[SpriteStream] mesh {} eligible faces -> {} quads ({}, {})",
				inputs, outputs, iris ? "Iris" : "compact", tiled ? "tiled" : "stretch");
		}
	}

	// Reuse the opaque alpha byte for counts. The vertex shader restores 1.0 before lighting.
	static int repeats(int mapping, int width, int height) {
		boolean horizontalU = ((mapping ^ (mapping >> 2)) & 1) != 0;
		return horizontalU ? (width - 1) | ((height - 1) << 4) : (height - 1) | ((width - 1) << 4);
	}

	// 15 sprite size exponents × 8 nontrivial U/V pairs up to 3×3 fit in seven bits.
	// The tag exists only in the argument passed to the Iris encoder, never in the GPU buffer.
	static int irisMaterial(int exponent, int repeats) {
		int code = (exponent - 1) * 8 + (repeats & 15) + 3 * (repeats >>> 4);
		return 0x53530000 | (code << 8);
	}

	public static int encodeIris(int packed, int material) {
		return (material & 0xffff8000) == 0x53530000 ? packed | ((material & 0x7f00) << 9) : packed;
	}

	private void emit(Tile tile, Axis axis, int cell, int plane, int side, int width, int height) {
		int bits = tile.bits, color = tile.color;
		TextureAtlasSprite sprite = tile.sprite;
		if (tiled && width * height > 1) {
			int exponent = Integer.numberOfTrailingZeros(sprite.contents().width());
			int counts = repeats(tile.mapping, width, height);
			if (iris) bits |= irisMaterial(exponent, counts);
			else {
				bits |= 128 | (exponent << 3);
				color = (color & 0xffffff) | (counts << 24);
			}
		}
		for (int n = 0; n < 4; n++) {
			int corner = (tile.order >> (2 * n)) & 3;
			// A long edge can meet several independently rasterized short edges.
			// Cover raster rounding at T junctions. MeshShader compensates the UVs.
			float p = cell % 16 + width * (corner & 1);
			float q = cell / 16 + height * (corner >> 1);
			if (width * height > 1) {
				p += (corner & 1) == 0 ? -1f / 1024 : 1f / 1024;
				q += (corner & 2) == 0 ? -1f / 1024 : 1f / 1024;
			}
			int uv = (tile.mapping >> (2 * corner)) & 3;
			Vertex v = scratch[n];
			v.x = axis == Axis.X ? plane : p;
			v.y = axis == Axis.Y ? plane : q;
			v.z = axis == Axis.Z ? plane : axis == Axis.X ? p : q;
			v.u = (uv & 1) == 0 ? sprite.getU0() : sprite.getU1();
			v.v = uv < 2 ? sprite.getV0() : sprite.getV1();
			v.color = color;
			v.light = tile.light;
			v.ao = tile.ao;
			if (tile.data != null) {
				// Mid-block belongs to the original block at this outer corner.
				int i = cell % 16 + (width - 1) * (corner & 1);
				int j = cell / 16 + (height - 1) * (corner >> 1);
				int k = plane - side;
				tile.data.restore(v, axis == Axis.X ? k : i, axis == Axis.Y ? k : j, axis == Axis.Z ? k : axis == Axis.X ? i : j);
			}
		}
		tile.target.push(scratch, bits);
	}
}
