package dev.spritestream.neoforge;

import dev.spritestream.SpriteStreamMod;
import dev.spritestream.SpriteStreamSettingsScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** NeoForge entry point (client only). */
@Mod(value = "spritestream", dist = Dist.CLIENT)
public final class SpriteStreamNeoForge {
	public SpriteStreamNeoForge(ModContainer container) {
		SpriteStreamMod.init();
		IConfigScreenFactory factory = (mod, parent) -> new SpriteStreamSettingsScreen(parent);
		container.registerExtensionPoint(IConfigScreenFactory.class, factory);
	}
}
