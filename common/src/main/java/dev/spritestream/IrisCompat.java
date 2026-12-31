package dev.spritestream;

import dev.spritestream.IrisHookCheck.HookSet;
import java.util.List;
import dev.spritestream.platform.ModVersion;
import dev.spritestream.platform.Platform;
import org.jspecify.annotations.Nullable;

/**
 * Which Iris is installed and whether our hooks fit it. Safe to call before mods initialise. Iris 1.12+ binds
 * samplers as texture views and runs shader packs on OpenGL and Vulkan; it is the only Iris line for 26.4.
 */
public final class IrisCompat {
	/** First Iris line with texture-view samplers (and shader packs on Vulkan). */
	static final String MIN_VERSION = "1.12.0-";

	private static IrisHookCheck.@Nullable Result checked;

	private IrisCompat() {
	}

	/** What to do with a given Iris. */
	public record Decision(boolean stream, HookSet hooks, @Nullable String whyOff) {
		static Decision off(final String why) {
			return new Decision(false, HookSet.NONE, why);
		}
	}

	/**
	 * The pure rules, for tests: {@code version} is the installed Iris (null when absent), {@code check} what the
	 * class-file check found.
	 */
	static Decision decide(final @Nullable String version, final boolean hooksInJar, final IrisHookCheck.Result check) {
		if (version == null) {
			return new Decision(true, HookSet.NONE, null);
		}
		String friendly = version;
		if (!ModVersion.parse(version).atLeast(MIN_VERSION)) {
			return Decision.off("Iris " + friendly + " is older than 1.12, which the shader-pack support needs");
		}
		if (!hooksInJar) {
			return Decision.off("this SpriteStream build was made without the Iris hooks");
		}
		if (check.set() == HookSet.NONE) {
			return Decision.off("Iris " + friendly + " changed code SpriteStream hooks into (" + String.join(", ", check.missing()) + ")");
		}
		return new Decision(true, check.set(), null);
	}

	/** Whether Iris can run a shader pack with these hooks. Iris 1.12+ runs them on every backend. */
	static boolean shaderPacksPossible(final HookSet hooks) {
		return hooks == HookSet.TEXTURE_BINDING;
	}

	// ---------------------------------------------------------------- live game

	public static Decision decision() {
		return decide(installedVersionOrNull(), hooksPresent(), check());
	}

	/** Mixins for the chosen hook set; empty when Iris is absent or unsupported. */
	public static List<String> mixins() {
		return decision().hooks().mixins();
	}

	/** True when the Iris hooks are applied. */
	public static boolean hooksUsable() {
		return decision().hooks() != HookSet.NONE;
	}

	/**
	 * True when Iris could render a shader pack in this session (so its PBR maps are worth preparing). Only call
	 * once the render device exists, never during mixin setup.
	 */
	public static boolean shaderPacksPossible() {
		return shaderPacksPossible(decision().hooks());
	}

	/** Why streaming is off because of Iris, for the log; null when Iris is absent or supported. */
	public static @Nullable String whyUnusable() {
		return decision().whyOff();
	}

	private static synchronized IrisHookCheck.Result check() {
		if (checked == null) {
			checked = isInstalled() ? IrisHookCheck.choose(IrisCompat.class.getClassLoader()) : new IrisHookCheck.Result(HookSet.NONE, List.of());
		}
		return checked;
	}

	public static boolean isInstalled() {
		return Platform.get().isModLoaded("iris");
	}

	private static final class Mesh {
		static final boolean VERIFIED = installedVersion().split("\\+", 2)[0].equals("1.12.5")
			&& hooksUsable() && IrisHookCheck.meshLayout(IrisCompat.class.getClassLoader());
	}

	public static boolean meshHooks() {
		return Mesh.VERIFIED;
	}

	/** True when this jar was built with the Iris hooks included. */
	public static boolean hooksPresent() {
		return IrisCompat.class.getClassLoader().getResource("dev/spritestream/mixin/iris/TransformPatcherMixin.class") != null;
	}

	public static String installedVersion() {
		String version = installedVersionOrNull();
		return version == null ? "none" : version;
	}

	private static @Nullable String installedVersionOrNull() {
		return Platform.get().modVersion("iris");
	}
}
