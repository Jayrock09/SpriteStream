package dev.spritestream.mixin;

import dev.spritestream.BaseAtlasLoader;
import dev.spritestream.Benchmark;
import dev.spritestream.TestHarness;
import dev.spritestream.SmokeTest;
import dev.spritestream.StreamManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Drives the streamer once per frame, after the camera has moved and before anything is drawn. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "update", at = @At("TAIL"))
	private void spritestream$frame(final DeltaTracker deltaTracker, final CallbackInfo ci) {
		Benchmark.frame(Minecraft.getInstance());
		SmokeTest.frame(Minecraft.getInstance());
		if (BaseAtlasLoader.isActive()) {
			StreamManager.get().frame();
		}
		TestHarness.frame(Minecraft.getInstance());
	}
}
