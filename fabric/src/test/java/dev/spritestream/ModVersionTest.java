package dev.spritestream;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.spritestream.platform.ModVersion;
import java.util.List;
import net.fabricmc.loader.api.Version;
import org.junit.jupiter.api.Test;

/** The loader-free version comparison orders versions the same way Fabric Loader does. */
class ModVersionTest {
	@Test
	void agreesWithFabricLoader() throws Exception {
		List<String> versions = List.of(
			"1.11.7+mc26.3", "1.12.0-alpha", "1.12.0-beta.1", "1.12.0-snapshot+mc26.4-local", "1.12.0",
			"1.12.0+mc26.4", "1.12.3+mc26.4", "1.12.4-snapshot+mc26.4-build.7", "1.12.4+mc26.4", "1.13.0", "2.0.0"
		);
		for (String a : versions) {
			for (String b : versions) {
				int ours = Integer.signum(ModVersion.parse(a).compareTo(ModVersion.parse(b)));
				int fabric = Integer.signum(Version.parse(a).compareTo(Version.parse(b)));
				assertEquals(fabric, ours, a + " vs " + b);
			}
		}
	}
}
