package dev.spritestream;

import dev.spritestream.SpriteStreamConfig.MeshMode;
import java.util.EnumSet;
import java.util.function.BiFunction;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.pipeline.programs.ShaderMap;
import net.irisshaders.iris.pipeline.programs.ShaderSupplier;
import net.irisshaders.iris.pipeline.transform.Patch;

/** Scoped to one Iris pipeline, including cached dimensions. Only loaded with the matching Iris hooks. */
public final class IrisMeshPrograms {
	public interface Owner {
		boolean spritestream$canMerge();
	}

	private static final ThreadLocal<IrisMeshPrograms> BUILDING = new ThreadLocal<>();
	private final EnumSet<ShaderKey> checked = EnumSet.noneOf(ShaderKey.class);
	private ShaderKey current;

	public ShaderSupplier load(ShaderKey key, Patch patch, BiFunction<ShaderKey, Patch, ShaderSupplier> factory) {
		if (SpriteStreamMod.config.meshMode == MeshMode.OFF || !switch (key) {
			case SODIUM_TERRAIN_SOLID, SODIUM_TERRAIN_CUTOUT, SHADOW_SODIUM_TERRAIN_SOLID, SHADOW_SODIUM_TERRAIN_CUTOUT -> true;
			default -> false;
		}) return factory.apply(key, patch);
		current = key;
		BUILDING.set(this);
		try {
			return factory.apply(key, patch);
		} finally {
			BUILDING.remove();
		}
	}

	public static IrisMeshShader.Pair patch(String vertex, String fragment, boolean shadow) {
		var build = BUILDING.get();
		if (build == null || build.current.isShadow() != shadow) return null;
		var pair = IrisMeshShader.patch(vertex, fragment, SpriteStreamMod.config.meshMode == MeshMode.TILED);
		if (pair != null) build.checked.add(build.current);
		if (SpriteStreamMod.DEBUG.contains("mesh")) {
			SpriteStreamMod.LOGGER.info("[SpriteStream] mesh program {} compatible={}", build.current, pair != null);
		}
		return pair;
	}

	public boolean ready(ShaderMap shaders) {
		for (var key : new ShaderKey[]{ShaderKey.SODIUM_TERRAIN_SOLID, ShaderKey.SODIUM_TERRAIN_CUTOUT,
				ShaderKey.SHADOW_SODIUM_TERRAIN_SOLID, ShaderKey.SHADOW_SODIUM_TERRAIN_CUTOUT}) {
			if (shaders.getShader(key) == null) {
				if (!key.isShadow()) return false;
			} else if (!checked.contains(key)) return false;
		}
		return true;
	}
}
