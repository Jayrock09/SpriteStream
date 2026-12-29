package dev.spritestream;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;

/** Bind the destructive development tools to one explicitly disposable single-player save per launch. */
final class DevWorldGuard {
	private @Nullable MinecraftServer approved;
	private boolean refused;

	boolean allows(final Minecraft minecraft) {
		if (this.refused) {
			return false;
		}
		MinecraftServer server = minecraft.getSingleplayerServer();
		if (server != null) {
			if (server == this.approved) {
				return true;
			}
			if (this.approved == null && isDisposable(server.getWorldPath(LevelResource.ROOT))) {
				this.approved = server;
				return true;
			}
		}
		this.refused = true;
		this.approved = null;
		SpriteStreamMod.LOGGER.error("[SpriteStream] Refusing world changes. Start with a disposable single-player copy marked .spritestream-disposable.");
		return false;
	}

	static boolean isDisposable(final Path world) {
		return Files.isRegularFile(world.resolve(".spritestream-disposable"), LinkOption.NOFOLLOW_LINKS);
	}

	/** Labels and scene names are both used as file names. */
	static boolean validName(final String name) {
		return name.matches("[a-zA-Z0-9][a-zA-Z0-9_-]{0,63}") && !name.matches("(?i)con|prn|aux|nul|com[1-9]|lpt[1-9]");
	}
}
