package dev.spritestream.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.packs.resources.ResourceManager;
import dev.spritestream.BaseAtlasLoader;
import dev.spritestream.SpriteStreamMod;
import java.util.Set;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Swaps in the shrinking loader for the block atlas only. */
@Mixin(SpriteLoader.class)
public abstract class SpriteLoaderMixin {
	private static final Identifier GUI_ATLAS = Identifier.withDefaultNamespace("textures/atlas/gui.png");

	@Shadow
	@Final
	private Identifier location;

	@SuppressWarnings("deprecation")
	@Redirect(
		method = "loadAndStitch",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/texture/atlas/SpriteResourceLoader;create(Ljava/util/Set;)Lnet/minecraft/client/renderer/texture/atlas/SpriteResourceLoader;"
		)
	)
	private SpriteResourceLoader spritestream$wrapLoader(
		final Set<MetadataSectionType<?>> additionalMetadata, @Local(argsOnly = true) final ResourceManager resources
	) {
		BaseAtlasLoader.beginReload(resources);
		if (!BaseAtlasLoader.isActive()) {
			return SpriteResourceLoader.create(additionalMetadata);
		}
		if (TextureAtlas.LOCATION_BLOCKS.equals(this.location)) {
			return BaseAtlasLoader.createForBlocks(additionalMetadata);
		}
		// GUI sprites carry nine-slice borders in pixels, so shrinking them would break their layout.
		int cap = SpriteStreamMod.config.otherAtlasResolution;
		if (cap > 0 && !GUI_ATLAS.equals(this.location)) {
			return BaseAtlasLoader.createCapped(additionalMetadata, cap);
		}
		return SpriteResourceLoader.create(additionalMetadata);
	}
}
