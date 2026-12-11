package dev.spritestream;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.MixinEnvironment;

/**
 * Launch check for automated builds, enabled with {@code -Dspritestream.smokeTest=true}: once the first frames
 * have been drawn, forces every class any mod's mixins target to load (so a hook that no longer fits the game
 * fails now instead of the first time that code runs), logs the result and closes the game.
 */
public final class SmokeTest {
	static final boolean ENABLED = Boolean.getBoolean("spritestream.smokeTest");
	private static int frames;
	private static boolean done;

	private SmokeTest() {
	}

	public static void frame(final Minecraft minecraft) {
		if (!ENABLED || done || ++frames < 120) {
			return;
		}
		done = true;
		SpriteStreamMod.LOGGER.info("[SpriteStream] Smoke test: {} frames drawn on {}, auditing mixins", frames, RenderBackend.name());
		try {
			MixinEnvironment.getCurrentEnvironment().audit();
			SpriteStreamMod.LOGGER.info("[SpriteStream] Smoke test: mixin audit finished");
		} catch (Throwable t) {
			SpriteStreamMod.LOGGER.error("[SpriteStream] Smoke test: mixin audit failed", t);
		}
		SpriteStreamMod.LOGGER.info("[SpriteStream] Smoke test: streaming {}", SpriteStreamMod.shouldStream() ? "on" : "off");
		minecraft.stop();
	}
}
