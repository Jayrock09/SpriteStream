package dev.spritestream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SpriteStreamConfigTest {
	@Test
	void meshModeDefaultsAndRoundTrips(@TempDir Path temp) throws IOException {
		for (String json : List.of("{}", "{\"meshMode\":null}", "{\"meshMode\":\"unknown\"}")) {
			assertEquals(SpriteStreamConfig.MeshMode.TILED, SpriteStreamConfig.fromJson(json).meshMode);
		}
		Path path = temp.resolve("spritestream.json");
		Files.writeString(path, "{\"custom\":true}");
		for (var mode : SpriteStreamConfig.MeshMode.values()) {
			var old = SpriteStreamConfig.readForEditing(path);
			var edit = old.copy();
			edit.meshMode = mode;
			SpriteStreamConfig.saveEdits(path, old, edit);
			assertEquals(mode, SpriteStreamConfig.load(path).meshMode);
			assertEquals(true, JsonParser.parseString(Files.readString(path)).getAsJsonObject().get("custom").getAsBoolean());
		}
	}

	@Test
	void closeUpFilteringUsesActualStreamedTier() {
		var mode = SpriteStreamConfig.CloseUpFilter.AUTO;
		assertEquals(-1.0F, mode.shaderCode(128));
		assertEquals(-1.0F, mode.shaderCode(256));
		assertEquals(1.0F, mode.shaderCode(512));
		assertEquals(1.0F, mode.shaderCode(2048));
		assertEquals(0.0F, SpriteStreamConfig.fromJson("{}").closeUpFilter.shaderCode(256));
		assertEquals(-1.0F, SpriteStreamConfig.CloseUpFilter.OFF.shaderCode(2048));
		assertEquals(1.0F, SpriteStreamConfig.CloseUpFilter.SMOOTH.shaderCode(256));
		assertEquals(16, SpriteStreamConfig.defaults().anisotropy);
		assertEquals(1, SpriteStreamConfig.fromJson("{\"anisotropy\":0}").anisotropy);
		assertEquals(8, SpriteStreamConfig.fromJson("{\"anisotropy\":15}").anisotropy);
		assertEquals(16, SpriteStreamConfig.fromJson("{\"anisotropy\":32}").anisotropy);
	}

	@Test
	void explicitAnimatedCapAndFilteringSurviveLegacyMigration(@TempDir Path temp) throws IOException {
		Path path = temp.resolve("spritestream.json");
		Files.writeString(path, "{\"animatedResolution\":128,\"custom\":true}");
		var original = SpriteStreamConfig.readForEditing(path);
		assertEquals(256, original.animatedResolution);
		var edit = original.copy();
		edit.closeUpFilter = SpriteStreamConfig.CloseUpFilter.AUTO;
		edit.animatedResolution = 128;
		edit.anisotropy = 4;
		SpriteStreamConfig.saveEdits(path, original, edit);
		var saved = SpriteStreamConfig.load(path);
		assertEquals(128, saved.animatedResolution);
		assertEquals(4, saved.anisotropy);
		assertEquals(edit.closeUpFilter, saved.closeUpFilter);
		assertEquals(true, JsonParser.parseString(Files.readString(path)).getAsJsonObject().get("custom").getAsBoolean());
	}

	@Test
	void editsRoundTripWithoutChangingAnOpenSnapshot(@TempDir Path temp) throws IOException {
		Path path = temp.resolve("config/spritestream.json");
		SpriteStreamConfig original = SpriteStreamConfig.readForEditing(path);
		SpriteStreamConfig edit = original.copy();
		SpriteStreamConfig.saveEdits(path, original, edit);
		assertFalse(Files.exists(path));
		edit.vramBudgetMiB = 1536;
		edit.baseResolution = 128;
		edit.maxResolution = 1024;
		edit.qualityBias = 1.25F;
		edit.fadeSeconds = 0.5F;
		edit.logStats = false;
		assertEquals(64, original.baseResolution);
		assertFalse(Files.exists(path));
		SpriteStreamConfig.saveEdits(path, original, edit);
		SpriteStreamConfig loaded = SpriteStreamConfig.load(path);
		assertEquals(1536, loaded.vramBudgetMiB);
		assertEquals(128, loaded.baseResolution);
		assertEquals(1024, loaded.maxResolution);
		assertEquals(1.25F, loaded.qualityBias);
		assertEquals(0.5F, loaded.fadeSeconds);
		assertFalse(loaded.logStats);
		assertEquals(64, original.baseResolution);
	}

	@Test
	void onlyEditedFieldsChangeInLegacyFiles(@TempDir Path temp) throws IOException {
		Path path = temp.resolve("spritestream.json");
		String source = """
			{"animatedResolution":128, "probeColumns":101, "maxResolution":1200, "qualityBias":0.973,
			 "extra":{"optional":null, "custom":[1,2,3]}}
			""";
		Files.writeString(path, source);
		SpriteStreamConfig original = SpriteStreamConfig.readForEditing(path);
		assertEquals(256, original.animatedResolution);
		assertEquals(1024, original.maxResolution);
		SpriteStreamConfig edit = original.copy();
		SpriteStreamConfig.saveEdits(path, original, edit);
		assertEquals(source, Files.readString(path));
		edit.vramBudgetMiB = 3072;
		SpriteStreamConfig.saveEdits(path, original, edit);
		JsonObject expected = JsonParser.parseString(source).getAsJsonObject();
		expected.addProperty("vramBudgetMiB", 3072);
		assertEquals(expected, JsonParser.parseString(Files.readString(path)));
		assertEquals(256, SpriteStreamConfig.load(path).animatedResolution);
	}

	@Test
	void invalidOrNewerConfigurationCannotBeOverwritten(@TempDir Path temp) throws IOException {
		Path path = temp.resolve("spritestream.json");
		for (String source : List.of("", "null", "[]", "{", "{unquoted: 2}", "{\"vramBudgetMiB\":\"bad\"}", "{\"configVersion\":3}")) {
			Files.writeString(path, source);
			assertThrows(IOException.class, () -> SpriteStreamConfig.readForEditing(path), source);
			assertEquals(source, Files.readString(path));
		}
	}

	@Test
	void staleEditorDoesNotOverwriteAnotherSave(@TempDir Path temp) throws IOException {
		Path path = temp.resolve("spritestream.json");
		Files.writeString(path, "{}");
		SpriteStreamConfig original = SpriteStreamConfig.readForEditing(path);
		SpriteStreamConfig edit = original.copy();
		edit.qualityBias = 1.5F;
		String external = "{\"logStats\":false}";
		Files.writeString(path, external);
		assertThrows(IOException.class, () -> SpriteStreamConfig.saveEdits(path, original, edit));
		assertEquals(external, Files.readString(path));
		try (var entries = Files.list(temp)) {
			assertEquals(List.of(path), entries.toList());
		}
	}

	@Test
	void saveRespectsResolutionLimits(@TempDir Path temp) throws IOException {
		Path path = temp.resolve("spritestream.json");
		Files.writeString(path, "{\"baseResolution\":64,\"maxResolution\":128}");
		SpriteStreamConfig original = SpriteStreamConfig.readForEditing(path);
		SpriteStreamConfig edit = original.copy();
		edit.baseResolution = 256;
		edit.vramBudgetMiB = 1;
		SpriteStreamConfig.saveEdits(path, original, edit);
		JsonObject saved = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
		assertEquals(256, saved.get("baseResolution").getAsInt());
		assertEquals(512, saved.get("maxResolution").getAsInt());
		assertEquals(128, saved.get("vramBudgetMiB").getAsInt());
	}

	@Test
	void firstRunCreatesConfigAndLaterLaunchesPreserveUserFiles(@TempDir Path temp) throws IOException {
		Path path = temp.resolve("config/spritestream.json");
		SpriteStreamConfig.load(path);
		assertEquals(64, SpriteStreamConfig.fromJson(Files.readString(path)).baseResolution);
		String settings = "{\"vramBudgetMiB\":1024,\"unknownSetting\":true}";
		Files.writeString(path, settings);
		assertEquals(1024, SpriteStreamConfig.load(path).vramBudgetMiB);
		assertEquals(settings, Files.readString(path));
		Files.writeString(path, "{");
		assertEquals(64, SpriteStreamConfig.load(path).baseResolution);
		assertEquals("{", Files.readString(path));
	}

	@Test
	void defaultsAreSane() {
		SpriteStreamConfig config = SpriteStreamConfig.defaults();
		assertEquals(64, config.baseResolution);
		assertEquals(256, config.animatedResolution);
		assertEquals(2048, config.maxResolution);
		assertEquals(2, config.configVersion);
	}

	@Test
	void fileFromBeforeVersioningGetsTheNewAnimatedDefault() {
		SpriteStreamConfig config = SpriteStreamConfig.fromJson("{\"animatedResolution\": 128, \"vramBudgetMiB\": 1024}");
		assertEquals(256, config.animatedResolution);
		assertEquals(1024, config.vramBudgetMiB);
		assertEquals(2, config.configVersion);
	}

	@Test
	void customAnimatedValueIsKept() {
		assertEquals(512, SpriteStreamConfig.fromJson("{\"animatedResolution\": 512}").animatedResolution);
		assertEquals(64, SpriteStreamConfig.fromJson("{\"animatedResolution\": 64}").animatedResolution);
	}

	@Test
	void currentVersionIsNotMigratedAgain() {
		// A user who sets 128 after upgrading keeps it.
		assertEquals(128, SpriteStreamConfig.fromJson("{\"configVersion\": 2, \"animatedResolution\": 128}").animatedResolution);
	}

	@Test
	void valuesAreClampedAndRoundedToPowersOfTwo() {
		SpriteStreamConfig config = SpriteStreamConfig.fromJson(
			"{\"baseResolution\": 100, \"maxResolution\": 99999, \"vramBudgetMiB\": 1, \"qualityBias\": 50, \"decodeThreads\": 0, \"otherAtlasResolution\": -5}"
		);
		assertEquals(64, config.baseResolution);
		assertEquals(4096, config.maxResolution);
		assertEquals(128, config.vramBudgetMiB);
		assertEquals(4.0F, config.qualityBias);
		assertEquals(1, config.decodeThreads);
		assertEquals(0, config.otherAtlasResolution);
	}

	@Test
	void emptyFileGivesDefaults() {
		assertEquals(64, SpriteStreamConfig.fromJson("").baseResolution);
	}
}
