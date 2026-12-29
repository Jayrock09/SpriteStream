package dev.spritestream;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import dev.spritestream.platform.Platform;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/** Shared setup and state; each loader's entry point calls {@link #init()} once on the client. */
public final class SpriteStreamMod {
	public static final Logger LOGGER = LogUtils.getLogger();
	/** {@code -Dspritestream.disabled=true} leaves every atlas untouched; used for baseline measurements. */
	public static final boolean DISABLED = Boolean.getBoolean("spritestream.disabled");
	/** Comma-separated debug switches from {@code -Dspritestream.debug=...}, for narrowing down rendering issues. */
	public static final java.util.Set<String> DEBUG = java.util.Set.of(System.getProperty("spritestream.debug", "").split(","));
	public static SpriteStreamConfig config = new SpriteStreamConfig();

	private static @Nullable Object irisApi;
	private static @Nullable Method irisPackInUse;
	private static boolean irisLookupDone;

	private SpriteStreamMod() {
	}

	public static void init() {
		config = SpriteStreamConfig.load();
		LOGGER.info(
			"[SpriteStream] {}: base {}x, max {}x, pool budget {} MiB",
			Platform.get().name(),
			config.baseResolution,
			config.maxResolution,
			config.vramBudgetMiB
		);
	}

	/**
	 * Streaming needs a terrain shader we can patch: Sodium's own, or an Iris shader pack's terrain programs
	 * (Iris builds those on top of Sodium too).
	 */
	public static boolean shouldStream() {
		return Session.STREAM;
	}

	// The mod list and installed hooks are fixed for the session. Shader pipelines can be
	// created before the first atlas reload, and the bind check runs on every terrain pass.
	private static final class Session {
		private static final boolean STREAM = checkStreaming();
	}

	private static boolean checkStreaming() {
		if (DISABLED || !Platform.get().isModLoaded("sodium")) {
			return false;
		}
		// With an Iris we cannot hook, a shader pack would show only the small base textures, so stay off.
		// (Iris does not reload resource packs when shaders are toggled, so streaming "only while shaders are off"
		// would leave a pack turned on later stuck at the base resolution.)
		IrisCompat.Decision iris = IrisCompat.decision();
		if (!iris.stream()) {
			LOGGER.warn("[SpriteStream] Streaming is off: {}. Textures load exactly as without SpriteStream. "
				+ "Remove Iris or use Iris 1.12 or newer to use it.", iris.whyOff());
			return false;
		}
		return true;
	}

	/** True while an Iris shader pack is rendering, which is when normal and specular maps are read. */
	public static boolean isIrisPackActive() {
		if (!irisLookupDone) {
			irisLookupDone = true;
			if (IrisCompat.isInstalled()) {
				try {
					Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
					irisApi = api.getMethod("getInstance").invoke(null);
					irisPackInUse = api.getMethod("isShaderPackInUse");
				} catch (ReflectiveOperationException | LinkageError e) {
					LOGGER.warn("[SpriteStream] Could not reach the Iris API; PBR maps will not stream", e);
				}
			}
		}
		if (irisPackInUse == null) {
			return false;
		}
		try {
			return (boolean) irisPackInUse.invoke(irisApi);
		} catch (ReflectiveOperationException | RuntimeException e) {
			return false;
		}
	}
}
