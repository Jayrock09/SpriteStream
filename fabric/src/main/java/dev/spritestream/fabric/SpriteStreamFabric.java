package dev.spritestream.fabric;

import dev.spritestream.SpriteStreamMod;
import net.fabricmc.api.ClientModInitializer;

/** Fabric entry point. */
public final class SpriteStreamFabric implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		SpriteStreamMod.init();
	}
}
