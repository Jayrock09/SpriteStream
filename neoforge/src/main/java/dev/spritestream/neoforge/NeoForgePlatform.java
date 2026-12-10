package dev.spritestream.neoforge;

import dev.spritestream.platform.Platform;
import java.nio.file.Path;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.loading.moddiscovery.ModInfo;
import org.jspecify.annotations.Nullable;

/**
 * NeoForge's view of the installed mods. Uses the loading mod list rather than {@code ModList}, because the
 * Iris check runs while mixins are set up, before {@code ModList} exists. Loaded by name from {@link Platform#get()}.
 */
public final class NeoForgePlatform implements Platform {
	@Override
	public String name() {
		return "NeoForge";
	}

	@Override
	public boolean isModLoaded(final String modId) {
		return find(modId) != null;
	}

	@Override
	public @Nullable String modVersion(final String modId) {
		ModInfo mod = find(modId);
		return mod == null ? null : mod.getVersion().toString();
	}

	@Override
	public Path configDir() {
		return FMLPaths.CONFIGDIR.get();
	}

	@Override
	public boolean available() {
		try {
			return FMLLoader.getCurrent() != null;
		} catch (RuntimeException | LinkageError e) {
			return false;
		}
	}

	private static @Nullable ModInfo find(final String modId) {
		for (ModInfo mod : FMLLoader.getCurrent().getLoadingModList().getMods()) {
			if (mod.getModId().equals(modId)) {
				return mod;
			}
		}
		return null;
	}
}
