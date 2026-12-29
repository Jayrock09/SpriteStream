package dev.spritestream.platform;

import java.nio.file.Path;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.jspecify.annotations.Nullable;

/**
 * The few things SpriteStream needs from the mod loader. Fabric and NeoForge each provide one; every method is
 * safe to call while mixins are being set up (before mods initialise).
 */
public interface Platform {
	/** "Fabric" or "NeoForge", for the log. */
	String name();

	boolean isModLoaded(String modId);

	/** The version string a mod declares, or null when it is not installed. */
	@Nullable String modVersion(String modId);

	/** Where config files go. */
	Path configDir();

	/**
	 * Wraps a sprite loading function as a {@link SpriteResourceLoader}. NeoForge changes that interface's single
	 * method, so each loader builds the wrapper itself.
	 */
	SpriteResourceLoader spriteLoader(SpriteResourceLoader vanilla, SpriteLoad load);

	/** Loads one sprite, the way vanilla's {@code SpriteResourceLoader} does; null means "use the missing texture". */
	@FunctionalInterface
	interface SpriteLoad {
		@Nullable SpriteContents load(Identifier spriteLocation, Resource resource);
	}

	/** The loader in use. Picked by looking for each loader's own classes, so it works before mods load. */
	static Platform get() {
		return Holder.INSTANCE;
	}

	final class Holder {
		private static final Platform INSTANCE = find();

		private Holder() {
		}

		private static Platform find() {
			String[] candidates = {
				"dev.spritestream.fabric.FabricPlatform",
				"dev.spritestream.neoforge.NeoForgePlatform",
			};
			for (String candidate : candidates) {
				try {
					Class<?> type = Class.forName(candidate, true, Platform.class.getClassLoader());
					Platform platform = (Platform) type.getDeclaredConstructor().newInstance();
					if (platform.available()) {
						return platform;
					}
				} catch (ReflectiveOperationException | LinkageError e) {
					// Not this loader's jar, or its loader classes are missing.
				}
			}
			return new NoPlatform();
		}
	}

	/** True when this loader is the one running. */
	default boolean available() {
		return true;
	}

	/** Used by unit tests and anything else running outside a mod loader: no mods, config in the working directory. */
	final class NoPlatform implements Platform {
		@Override
		public String name() {
			return "none";
		}

		@Override
		public boolean isModLoaded(final String modId) {
			return false;
		}

		@Override
		public @Nullable String modVersion(final String modId) {
			return null;
		}

		@Override
		public Path configDir() {
			return Path.of("config");
		}

		@Override
		public SpriteResourceLoader spriteLoader(final SpriteResourceLoader vanilla, final SpriteLoad load) {
			throw new UnsupportedOperationException("sprite loading needs a mod loader");
		}
	}
}
