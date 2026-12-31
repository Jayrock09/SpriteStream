package dev.spritestream;

import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** Small, deliberately narrow grammar for Iris 1.12.5's transformed pass-through terrain shaders. */
public final class IrisMeshShader {
	private IrisMeshShader() {}

	public record Pair(String vertex, String fragment) {}

	private static final String MAIN = "void main() {";
	private static final String UV = "vec4((_vert_tex_diffuse_coord_bias * u_TexCoordShrink) + _vert_tex_diffuse_coord, 0.0f, 1.0f)";
	private static final Pattern ASSIGN = Pattern.compile("(?m)^(\\w+) = (?:"
		+ Pattern.quote(UV) + "|" + Pattern.quote("(mat4(1.0f) * " + UV + ")") + ")\\.xy;");
	private static final Pattern READ = Pattern.compile("\\btexture\\((gtexture|normals|specular), (\\w+)\\)");
	private static final Pattern ATLAS = Pattern.compile("\\b(gtexture|normals|specular)\\b");

	// Only straight-line position, colour, UV, light and Iris fallback fog. No displacement,
	// custom mid-block logic, vertex texture reads or implicit dependence on the vertex index.
	private static boolean simpleVertex(String vertex, String assignment) {
		int start = vertex.indexOf("_vert_init();");
		int end = vertex.indexOf('}', start);
		if (start < 0 || end < 0 || !vertex.contains("in uvec4 a_LightAndData;")
				|| !vertex.contains("vec2 u_TexelSize;") || !vertex.contains("vec2 u_TexCoordShrink;")
				|| !vertex.contains("const uint TEXTURE_BITS = 15u;")) return false;
		boolean position = false;
		for (String line : vertex.substring(start, end).split("\n")) {
			line = line.strip();
			if (line.equals("gl_Position = iris_ftransform();") ||
				line.equals("gl_Position = (iris_undoRevZ(u_ProjectionMatrix) * u_ModelViewMatrix) * getVertexPosition();")) {
				position = true;
			} else if (!line.isEmpty() && !line.equals(assignment) && !line.equals("_vert_init();")
					&& !line.equals("iris_FogFragCoord = 0.0f;") && !line.equals("vec3 position = getVertexPosition().xyz;")
					&& !line.equals("fogDistance = vec2(max(length(position.xz), abs(position.y)), length(position));")
					&& !line.matches("\\w+ = (_vert_color|mc_chunkFade);")
					&& !line.equals("lightCoord = clamp((vec4(_vert_tex_light_coord, 0.0f, 1.0f).xy + 8.0f) / 256.0f, vec2(0.5f / 16.0f), vec2(15.5f / 16.0f));")) {
				return false;
			}
		}
		return position;
	}

	/** Only direct atlas reads can be replaced without losing pack-specific gradients or POM offsets. */
	public static @Nullable Pair patch(String vertex, String fragment, boolean tiled) {
		if (vertex == null || fragment == null || vertex.contains("ss_") || fragment.contains("ss_")
				|| vertex.contains("layout(location") || fragment.contains("gl_PrimitiveID")
				|| fragment.contains("gl_BaryCoord") || !fragment.contains(MAIN)) return null;
		var match = ASSIGN.matcher(vertex);
		if (!match.find() || !simpleVertex(vertex, match.group())) return null;
		String uv = match.group(1);
		String out = "out vec2 " + uv + ";";
		String in = "in vec2 " + uv + ";";
		if (!vertex.contains("\n" + out) || !fragment.contains("\n" + in)) return null;

		int main = fragment.indexOf(MAIN);
		String preamble = fragment.substring(0, main);
		String body = fragment.substring(main + MAIN.length());
		// The generated locals only exist in main. Leave helper definitions after main alone.
		int depth = 1;
		for (int i = 0; i < body.length(); i++) {
			if (body.charAt(i) == '{') depth++;
			if (body.charAt(i) == '}' && --depth == 0 && !body.substring(i + 1).isBlank()) return null;
		}
		var reads = READ.matcher(body);
		boolean color = false;
		while (reads.find()) {
			if (!reads.group(2).equals(uv)) return null;
			if (reads.group(1).equals("gtexture")) color = true;
		}
		String rest = preamble.replace(in, "").replaceAll("uniform sampler2D (gtexture|normals|specular);", "")
			+ reads.replaceAll("");
		if (!color || ATLAS.matcher(rest).find() || Pattern.compile("\\b" + uv + "\\b").matcher(rest).find()) return null;
		if (!tiled) return new Pair(vertex, fragment);

		// Named varying, paired in both stages. The low bit in a_LightAndData.z is Iris tangent handedness.
		String v = vertex.replace(out, out + "\nflat out vec4 ss_IrisTile;")
			.replace(match.group(), match.group() + """

				ss_IrisTile = vec4(0.0);
				uint ss_code = a_LightAndData.z >> 1u;
				if (ss_code != 0u) {
				    uint ss_pair = (ss_code - 1u) % 8u + 1u;
				    vec2 ss_tiles = vec2(ss_pair % 3u + 1u, ss_pair / 3u + 1u);
				    vec2 ss_corner = 0.5 + 0.5 * _vert_tex_diffuse_coord_bias;
				    vec2 ss_span = exp2(float((ss_code - 1u) / 8u + 1u)) * u_TexelSize
				        - 2.0 * (vec2(1.0 / 32768.0) - u_TexCoordShrink);
				    ss_IrisTile = vec4($UV - ss_corner * ss_span, ss_span);
				    $UV = ss_corner * ss_tiles + _vert_tex_diffuse_coord_bias * (1.0 / 1024.0);
				}
				""".replace("$UV", uv));
		String f = preamble.replace(in, in + "\nflat in vec4 ss_IrisTile;") + MAIN + """

			bool ss_merged = ss_IrisTile.z > 0.0;
			vec2 ss_span = ss_merged ? ss_IrisTile.zw : vec2(1.0);
			vec2 ss_dx = dFdx($UV) * ss_span;
			vec2 ss_dy = dFdy($UV) * ss_span;
			vec2 ss_uv = ss_merged ? ss_IrisTile.xy + fract($UV) * ss_span : $UV;
			""".replace("$UV", uv) + reads.replaceAll("textureGrad($1, ss_uv, ss_dx, ss_dy)");
		return new Pair(v, f);
	}
}
