package dev.spritestream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DevWorldGuardTest {
	@Test
	void markerOnlyAllowsItsOwnSave(@TempDir Path saves) throws IOException {
		Path original = Files.createDirectory(saves.resolve("original"));
		Path copy = Files.createDirectory(saves.resolve("copy"));
		assertFalse(DevWorldGuard.isDisposable(copy));
		Files.createFile(copy.resolve(".spritestream-disposable"));
		assertTrue(DevWorldGuard.isDisposable(copy));
		assertFalse(DevWorldGuard.isDisposable(original));
		Files.createDirectory(original.resolve(".spritestream-disposable"));
		assertFalse(DevWorldGuard.isDisposable(original));
	}

	@Test
	void labelsAndSceneNamesArePortableFileNames() {
		assertTrue(DevWorldGuard.validName("survey"));
		assertTrue(DevWorldGuard.validName("night-48_test"));
		for (String invalid : new String[] {"", ".", "..", "a/b", "a\\b", "a:b", "COM1", "nul", "a".repeat(65)}) {
			assertFalse(DevWorldGuard.validName(invalid), invalid);
		}
	}
}
