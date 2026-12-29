package dev.spritestream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class IrisLibrariesTest {
	@TempDir
	Path temp;

	private Path archive(final String... entries) throws IOException {
		Path jar = Files.createTempFile(temp, "iris-", ".jar");
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
			for (int i = 0; i < entries.length; i++) {
				out.putNextEntry(new ZipEntry(entries[i]));
				out.write(i);
				out.closeEntry();
			}
		}
		return jar;
	}

	@Test
	void isolatesEachExtractionAndPreservesLibraryOrder() throws IOException {
		Path jar = archive("other.jar", "META-INF/jars/z-1.2+build.jar", "META-INF/jars/readme.txt", "META-INF/jars/a.jar");
		List<Path> first = IrisTransformTest.extractLibraries(jar, temp);
		List<Path> second = IrisTransformTest.extractLibraries(jar, temp);
		assertEquals(2, first.size());
		assertEquals(2, second.size());
		assertNotEquals(first.getFirst().getParent(), second.getFirst().getParent());
		assertEquals(1, Files.readAllBytes(first.get(0))[0]);
		assertEquals(3, Files.readAllBytes(first.get(1))[0]);
	}

	@Test
	void rejectsPathsAndInvalidNames() throws IOException {
		for (String name : List.of("sub/lib.jar", "sub\\lib.jar", "bad:name.jar", ".jar")) {
			Path jar = archive("META-INF/jars/" + name);
			assertThrows(IOException.class, () -> IrisTransformTest.extractLibraries(jar, temp), name);
		}
	}

	@Test
	void rejectsCaseInsensitiveDuplicatesOnEveryPlatform() throws IOException {
		Path jar = archive("META-INF/jars/lib.jar", "META-INF/jars/Lib.jar");
		assertThrows(IOException.class, () -> IrisTransformTest.extractLibraries(jar, temp));
	}
}
