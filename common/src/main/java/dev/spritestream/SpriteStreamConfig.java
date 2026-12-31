package dev.spritestream;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;
import dev.spritestream.platform.Platform;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** User settings, stored in config/spritestream.json. */
public final class SpriteStreamConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Gson EDIT_JSON = new GsonBuilder().setStrictness(Strictness.STRICT).serializeNulls().setPrettyPrinting().create();
	private static final int CURRENT_VERSION = 2;

	/** Exact text when the editor opened. Retain unknown fields and detect concurrent edits. */
	private transient @Nullable String editingSource;

	/** Bumped when a default changes, so files written with the old default pick up the new one. */
	public int configVersion;

	/** Resolution every block texture is stored at in the always-resident atlas. */
	public int baseResolution = 64;
	/** Animated textures are not streamed, so they are capped here in the atlas instead. */
	public int animatedResolution = 256;
	/** Cap for the non-streamed atlases (items, particles, chests, ...); 0 leaves them untouched. GUI is never capped. */
	public int otherAtlasResolution = 256;
	/** Highest resolution the pool will hold (128 … 4096). Sources above this are downscaled. */
	public int maxResolution = 2048;
	/** Total VRAM for the high-res pool, in MiB. The pool is allocated once, so it can never exceed this. */
	public int vramBudgetMiB = 2560;
	/** Texels per screen pixel to aim for. 1.0 = one texel per pixel; lower trades sharpness for memory. */
	public float qualityBias = 1.0F;
	/** Geometry only. Keep the pack's original per-block scale unless stretching is requested. */
	public enum MeshMode { TILED, STRETCH, OFF }
	public MeshMode meshMode = MeshMode.TILED;

	/** Magnification only. AUTO follows the actual streamed tier, including in mixed packs. */
	public enum CloseUpFilter {
		SHARP, OFF, SMOOTH, AUTO;

		/** Sprite table code used by ShaderPatch. Zero preserves the original sharp sampling path. */
		float shaderCode(int resolution) {
			return switch (this) {
				case SHARP -> 0.0F;
				case OFF -> -1.0F;
				case SMOOTH -> 1.0F;
				case AUTO -> resolution <= 256 ? -1.0F : 1.0F;
			};
		}
	}

	public CloseUpFilter closeUpFilter = CloseUpFilter.SHARP;
	/** Maximum anisotropy on streamed colour, capped by the GPU. */
	public int anisotropy = 16;
	/** Screen probe grid. More rays catch smaller objects; cost is on the render thread. */
	public int probeColumns = 64;
	public int probeRows = 36;
	/** Upload budget per frame, in MiB, to avoid stutter. */
	public int uploadMiBPerFrame = 24;
	/** Seconds a texture stays at a tier after it stops being wanted there. */
	public float evictDelaySeconds = 3.0F;
	/** Fade between resolutions over this many seconds so upgrades do not pop. */
	public float fadeSeconds = 0.25F;
	/** Background decode threads. */
	public int decodeThreads = 3;
	/**
	 * With Iris installed, shrink the {@code _n}/{@code _s} maps while the resource pack loads, so turning a
	 * shader pack on does not stall the game while Iris builds its PBR atlases.
	 */
	public boolean preparePbrMapsAtLoad = true;
	/**
	 * Vanilla stitches a PBR pack's {@code _n}/{@code _s} maps into the block atlas although nothing draws them
	 * there. Put a small placeholder in their slot instead of decoding the full-size map (faster loading, less RAM).
	 */
	public boolean skipPbrMapsInBlockAtlas = true;
	/** Write a status line to the log every few seconds. */
	public boolean logStats = true;

	public static Path path() {
		return Platform.get().configDir().resolve("spritestream.json");
	}

	public static SpriteStreamConfig load() {
		return load(path());
	}

	public SpriteStreamConfig copy() {
		SpriteStreamConfig copy = GSON.fromJson(GSON.toJsonTree(this), SpriteStreamConfig.class);
		copy.editingSource = this.editingSource;
		return copy;
	}

	private static @Nullable String readSource(final Path path) throws IOException {
		if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
			return null;
		}
		if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
			throw new IOException("Expected a regular spritestream.json file.");
		}
		return Files.readString(path);
	}

	/** The editor must never turn the startup fallback for a broken file into a write of defaults. */
	public static SpriteStreamConfig readForEditing(final Path path) throws IOException {
		String source = readSource(path);
		if (source == null) {
			return defaults();
		}
		try {
			SpriteStreamConfig config = EDIT_JSON.fromJson(source, SpriteStreamConfig.class);
			if (config == null) {
				throw new IOException("Expected a JSON object in spritestream.json.");
			}
			if (config.configVersion > CURRENT_VERSION) {
				throw new IOException("A newer version of SpriteStream created this file.");
			}
			config.migrate();
			config.sanitize();
			config.editingSource = source;
			return config;
		} catch (JsonParseException e) {
			throw new IOException("Invalid spritestream.json. Fix the file and reopen settings.", e);
		}
	}

	/** Only persist changed settings. Migrations and limits for other fields stay in memory. */
	public static synchronized void saveEdits(final Path path, final SpriteStreamConfig original, final SpriteStreamConfig edited)
		throws IOException {
		SpriteStreamConfig normalized = edited.copy();
		normalized.sanitize();
		JsonObject before = GSON.toJsonTree(original).getAsJsonObject();
		JsonObject after = GSON.toJsonTree(normalized).getAsJsonObject();
		if (before.equals(after)) {
			return;
		}
		String source = original.editingSource;
		JsonObject output = source == null ? before.deepCopy() : EDIT_JSON.fromJson(source, JsonObject.class);
		for (var setting : after.entrySet()) {
			if (!setting.getValue().equals(before.get(setting.getKey()))) {
				output.add(setting.getKey(), setting.getValue());
			}
		}
		// An explicit 128× choice in an older file must survive the old-default migration.
		if (original.animatedResolution != normalized.animatedResolution) {
			output.addProperty("configVersion", CURRENT_VERSION);
		}

		Path directory = path.toAbsolutePath().getParent();
		Files.createDirectories(directory);
		Path temp = Files.createTempFile(directory, "spritestream-", ".tmp");
		try {
			Files.writeString(temp, EDIT_JSON.toJson(output));
			if (!Objects.equals(source, readSource(path))) {
				throw new IOException("Settings changed on disk. Reopen the screen before saving.");
			}
			Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	/** Migrate in memory. Starting a different loader or version must preserve existing settings. */
	static SpriteStreamConfig load(final Path path) {
		if (Files.exists(path)) {
			try {
				return fromJson(Files.readString(path));
			} catch (Exception e) {
				// Leave the file as it is, so a typo does not silently wipe every other setting in it.
				SpriteStreamMod.LOGGER.warn("Could not read {}, using defaults until it is fixed", path, e);
				return defaults();
			}
		}
		SpriteStreamConfig config = defaults();
		try {
			Files.createDirectories(path.getParent());
			Files.writeString(path, GSON.toJson(config), StandardOpenOption.CREATE_NEW);
		} catch (IOException e) {
			SpriteStreamMod.LOGGER.warn("Could not write {}", path, e);
		}
		return config;
	}

	/** A fresh config with every default, already sanitized. */
	public static SpriteStreamConfig defaults() {
		SpriteStreamConfig config = new SpriteStreamConfig();
		config.configVersion = CURRENT_VERSION;
		config.sanitize();
		return config;
	}

	/** Parses a saved config, upgrading old defaults and clamping every value to its valid range. */
	public static SpriteStreamConfig fromJson(final String json) {
		SpriteStreamConfig read = GSON.fromJson(json, SpriteStreamConfig.class);
		if (read == null) {
			return defaults();
		}
		read.migrate();
		read.sanitize();
		return read;
	}

	/** Moves values still at an old default to the current default. */
	private void migrate() {
		// Files from before configVersion existed parse it as 0.
		if (this.configVersion < 2 && this.animatedResolution == 128) {
			this.animatedResolution = 256;
		}
		this.configVersion = CURRENT_VERSION;
	}

	private void sanitize() {
		this.baseResolution = Integer.highestOneBit(Math.clamp(this.baseResolution, 16, 256));
		this.animatedResolution = Integer.highestOneBit(Math.clamp(this.animatedResolution, 16, 1024));
		this.otherAtlasResolution = this.otherAtlasResolution <= 0 ? 0 : Integer.highestOneBit(Math.clamp(this.otherAtlasResolution, 16, 4096));
		this.maxResolution = Integer.highestOneBit(Math.clamp(this.maxResolution, this.baseResolution * 2, 4096));
		this.vramBudgetMiB = Math.clamp(this.vramBudgetMiB, 128, 65536);
		this.qualityBias = Math.clamp(this.qualityBias, 0.1F, 4.0F);
		if (this.meshMode == null) this.meshMode = MeshMode.TILED;
		if (this.closeUpFilter == null) this.closeUpFilter = CloseUpFilter.SHARP;
		this.anisotropy = Integer.highestOneBit(Math.clamp(this.anisotropy, 1, 16));
		this.probeColumns = Math.clamp(this.probeColumns, 8, 256);
		this.probeRows = Math.clamp(this.probeRows, 8, 256);
		this.uploadMiBPerFrame = Math.clamp(this.uploadMiBPerFrame, 1, 512);
		this.evictDelaySeconds = Math.clamp(this.evictDelaySeconds, 0.0F, 60.0F);
		this.fadeSeconds = Math.clamp(this.fadeSeconds, 0.0F, 5.0F);
		this.decodeThreads = Math.clamp(this.decodeThreads, 1, 16);
	}
}
