package dev.spritestream;

import java.nio.file.Files;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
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
	private static Runnable settings;

	private SmokeTest() {
	}

	public static void frame(final Minecraft minecraft) {
		if (!ENABLED || done) {
			return;
		}
		if (Boolean.getBoolean("spritestream.testSettings") && Files.exists(minecraft.gameDirectory.toPath().resolve(".pause"))) {
			SpriteStreamMod.LOGGER.info("[SpriteStream] Settings test paused");
			done = true;
			minecraft.stop();
			return;
		}
		if (settings != null) {
			settings.run();
			return;
		}
		// A large resource pack can take far longer than 120 frames to load.
		if (!minecraft.isGameLoadFinished() || minecraft.gui.overlay() != null || ++frames < 120) return;
		done = true;
		SpriteStreamMod.LOGGER.info("[SpriteStream] Smoke test: {} frames drawn on {}, auditing mixins", frames, RenderBackend.name());
		try {
			MixinEnvironment.getCurrentEnvironment().audit();
			SpriteStreamMod.LOGGER.info("[SpriteStream] Smoke test: mixin audit finished");
		} catch (Throwable t) {
			SpriteStreamMod.LOGGER.error("[SpriteStream] Smoke test: mixin audit failed", t);
		}
		SpriteStreamMod.LOGGER.info("[SpriteStream] Smoke test: Iris {}", IrisCompat.installedVersion());
		BaseAtlasLoader.Source stone = BaseAtlasLoader.sources().get(Identifier.withDefaultNamespace("block/stone"));
		if (stone != null) {
			SpriteStreamMod.LOGGER.info("[SpriteStream] Smoke test: stone source {}x{} from {}",
				stone.width(), stone.height(), stone.resource().sourcePackId());
		}
		SpriteStreamMod.LOGGER.info("[SpriteStream] Smoke test: streaming {}",
			BaseAtlasLoader.isActive() && StreamManager.hasPool() ? "on" : "off");
		if (Boolean.getBoolean("spritestream.testSettings")) {
			try {
				// Only the opt-in smoke source set contains the menu exercise and its loader dependencies.
				settings = (Runnable) Class.forName("dev.spritestream.smoke.SettingsSmoke").getConstructor().newInstance();
				done = false;
				return;
			} catch (ReflectiveOperationException e) {
				SpriteStreamMod.LOGGER.error("Could not load the settings smoke check", e);
			}
		}
		minecraft.stop();
	}
}
