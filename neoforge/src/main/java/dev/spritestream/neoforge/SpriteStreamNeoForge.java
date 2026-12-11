package dev.spritestream.neoforge;

import dev.spritestream.SpriteStreamMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

/** NeoForge entry point (client only). */
@Mod(value = "spritestream", dist = Dist.CLIENT)
public final class SpriteStreamNeoForge {
	public SpriteStreamNeoForge() {
		SpriteStreamMod.init();
	}
}
