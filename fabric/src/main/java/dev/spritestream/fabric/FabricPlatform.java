package dev.spritestream.fabric;

import dev.spritestream.platform.Platform;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import org.jspecify.annotations.Nullable;

/** Fabric Loader's view of the installed mods. Loaded by name from {@link Platform#get()}. */
public final class FabricPlatform implements Platform {
	@Override
	public String name() {
		return "Fabric";
	}

	@Override
	public boolean isModLoaded(final String modId) {
		return FabricLoader.getInstance().isModLoaded(modId);
	}

	@Override
	public @Nullable String modVersion(final String modId) {
		return FabricLoader.getInstance().getModContainer(modId)
			.map(mod -> mod.getMetadata().getVersion().getFriendlyString())
			.orElse(null);
	}

	@Override
	public Path configDir() {
		return FabricLoader.getInstance().getConfigDir();
	}

	@Override
	public SpriteResourceLoader spriteLoader(final SpriteResourceLoader vanilla, final SpriteLoad load) {
		return load::load;
	}

	@Override
	public boolean available() {
		try {
			return FabricLoader.getInstance() != null;
		} catch (RuntimeException | LinkageError e) {
			return false;
		}
	}
}
