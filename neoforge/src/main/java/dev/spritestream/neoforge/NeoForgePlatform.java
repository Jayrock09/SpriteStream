package dev.spritestream.neoforge;

import dev.spritestream.platform.Platform;
import java.nio.file.Path;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.neoforged.neoforge.client.textures.SpriteContentsConstructor;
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

	/** Mods using NeoForge's explicit constructor overload need their own sprite type and original dimensions. */
	@Override
	public SpriteResourceLoader spriteLoader(final SpriteResourceLoader vanilla, final SpriteLoad load) {
		return new SpriteResourceLoader() {
			@Override
			public @Nullable SpriteContents loadSprite(final Identifier id, final Resource resource) {
				return load.load(id, resource);
			}

			@Override
			public @Nullable SpriteContents loadSprite(final Identifier id, final Resource resource, final SpriteContentsConstructor constructor) {
				return vanilla.loadSprite(id, resource, constructor);
			}
		};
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
