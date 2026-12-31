package dev.spritestream;

import dev.spritestream.SpriteStreamConfig.MeshMode;
import dev.spritestream.mesh.TerrainBatch;
import dev.spritestream.platform.Platform;
import java.util.regex.Pattern;

/** Companion to TerrainBatch's compact vertex encoding, restricted to the verified Sodium layout. */
public final class MeshShader {
	private static final String INIT = "_vert_init();";
	private static final String COORD = "v_TexCoord = (_vert_tex_diffuse_coord_bias * u_TexCoordShrink) + _vert_tex_diffuse_coord;";
	private static final Pattern RGSS = Pattern.compile(
		"vec4 sampleRGSS\\(sampler2D source, vec2 uv, vec2 pixelSize\\)\\s*\\{\\s*vec2 du = dFdx\\(uv\\);\\s*vec2 dv = dFdy\\(uv\\);");
	private static final String SAMPLE = "vec4 color = u_UseRGSS ? sampleRGSS(u_BlockTex, v_TexCoord, u_TexelSize)"
		+ " : sampleNearest(u_BlockTex, v_TexCoord, u_TexelSize);";
	private static volatile boolean ready;
	private static volatile Format selected = Format.COMPACT;

	private MeshShader() {}

	public static boolean supported() {
		Platform loader = Platform.get();
		String version = loader.modVersion("sodium");
		return version != null && (version.equals("0.9.4") || version.startsWith("0.9.4+"))
			&& !loader.isModLoaded("grassspan") && (!loader.isModLoaded("iris") || IrisCompat.meshHooks());
	}

	public enum Format { COMPACT, IRIS, UNKNOWN }

	public interface Buffer {
		Format spritestream$format();
	}

	public static boolean select(Format format) {
		boolean changed = selected != format;
		selected = format;
		return changed;
	}

	static Format selectedFormat() {
		return selected;
	}

	static boolean canMerge(MeshMode mode, Format target, Format pipeline, boolean compactReady) {
		if (mode == MeshMode.OFF || target != pipeline || target == Format.UNKNOWN) return false;
		return target == Format.IRIS || mode == MeshMode.STRETCH || compactReady;
	}

	public static TerrainBatch newBatch(Format format) {
		MeshMode mode = SpriteStreamMod.config.meshMode;
		if (!ShaderPatch.enabled() || !canMerge(mode, format, selected, ready)) return null;
		return new TerrainBatch(mode == MeshMode.TILED, format == Format.IRIS);
	}

	static boolean compatible(String vertex, String fragment) {
		return vertex != null && fragment != null && vertex.contains(INIT) && vertex.contains(COORD)
			&& vertex.contains("void main()") && fragment.contains("uniform sampler2D u_BlockTex;")
			&& fragment.contains(SAMPLE) && fragment.contains("vec4 sampleNearest(sampler2D source, vec2 uv, vec2 pixelSize, vec2 du,")
			&& RGSS.matcher(fragment).find() && !vertex.contains("location = 4) out") && !fragment.contains("location = 4) in");
	}

	public static boolean enable(String vertex, String fragment) {
		ready = compatible(vertex, fragment);
		if (!ready) SpriteStreamMod.LOGGER.warn("[SpriteStream] Unknown Sodium shader layout, skipping tiled meshes");
		return ready;
	}

	// Sodium biases each endpoint inward by one encoded UV unit before applying its shrink correction.
	public static String vertex(String source) {
		return source.replace("void main()", "layout(location = 4) flat out vec4 ss_Tile;\nvoid main()")
			.replace(INIT, INIT + """

				    ss_Tile = vec4(0.0);
				    bool ss_merged = (_material_params & 128u) != 0u;
				    if (ss_merged) _vert_color.a = 1.0;
				""")
			.replace(COORD, COORD + """

				    if (ss_merged) {
				        uint counts = uint(round(a_Color.a * 255.0));
				        vec2 tiles = vec2(float((counts & 15u) + 1u), float((counts >> 4u) + 1u));
				        vec2 corner = 0.5 + 0.5 * _vert_tex_diffuse_coord_bias;
				        vec2 span = exp2(float((_material_params >> 3u) & 15u)) * u_TexelSize
				            - 2.0 * (vec2(1.0 / 32768.0) - u_TexCoordShrink);
				        ss_Tile = vec4(v_TexCoord - corner * span, span);
				        // Match TerrainBatch's sub-block edge overlap without changing texel scale.
				        v_TexCoord = corner * tiles + _vert_tex_diffuse_coord_bias * (1.0 / 1024.0);
				    }
				""");
	}

	// Take gradients before fract so the edge of a repeat never looks like a jump across the atlas.
	static String fragment(String source) {
		return RGSS.matcher(source).replaceFirst(
			"vec4 sampleRGSS(sampler2D source, vec2 uv, vec2 pixelSize, vec2 du, vec2 dv) {")
			.replace("uniform sampler2D u_BlockTex;", "layout(location = 4) flat in vec4 ss_Tile;\nuniform sampler2D u_BlockTex;")
			.replace(SAMPLE, """
				bool ss_tiled = ss_Tile.z > 0.0;
				    vec2 ss_span = ss_tiled ? ss_Tile.zw : vec2(1.0);
				    vec2 ss_uv = ss_tiled ? ss_Tile.xy + fract(v_TexCoord) * ss_span : v_TexCoord;
				    vec2 ss_dx = dFdx(v_TexCoord) * ss_span;
				    vec2 ss_dy = dFdy(v_TexCoord) * ss_span;
				    vec4 color = ss_apply(u_UseRGSS ? sampleRGSS(u_BlockTex, ss_uv, u_TexelSize, ss_dx, ss_dy)
				        : sampleNearest(u_BlockTex, ss_uv, u_TexelSize, ss_dx, ss_dy, sqrt(ss_dx * ss_dx + ss_dy * ss_dy)),
				        ss_uv, ss_dx, ss_dy);
				""");
	}
}
