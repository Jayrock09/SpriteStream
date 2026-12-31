package dev.spritestream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.spritestream.IrisHookCheck.HookSet;
import java.io.IOException;
import java.util.List;
import java.util.function.Function;
import java.util.zip.ZipFile;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** Runs the hook pre-flight against the real Iris jars (paths passed in by Gradle). */
class IrisHookCheckTest {
	@Test
	void meshEncoderAndPipelineMatchBothPinnedLoaders() {
		for (String property : List.of("spritestream.iris112Jar", "spritestream.irisNeoForgeJar")) {
			var classes = jar(property);
			assertTrue(IrisHookCheck.meshLayout(classes));
			var modified = (Function<String, byte[]>) name -> {
				byte[] data = classes.apply(name);
				if (name.endsWith("XHFPTerrainVertex")) data[20] ^= 1;
				return data;
			};
			org.junit.jupiter.api.Assertions.assertFalse(IrisHookCheck.meshLayout(modified));
			assertEquals(HookSet.TEXTURE_BINDING, IrisHookCheck.choose(modified).set());
		}
	}

	/** Class files read straight from a jar, without putting Iris on the test classpath. */
	static Function<String, byte @Nullable []> jar(final String property) {
		String path = System.getProperty(property);
		Assumptions.assumeTrue(path != null, property + " not set (no such Iris jar configured)");
		return name -> {
			try (ZipFile zip = new ZipFile(path)) {
				var entry = zip.getEntry(name + ".class");
				if (entry == null) {
					return null;
				}
				try (var in = zip.getInputStream(entry)) {
					return in.readAllBytes();
				}
			} catch (IOException e) {
				return null;
			}
		};
	}

	@Test
	void iris112GetsTheTextureViewHooks() {
		IrisHookCheck.Result result = IrisHookCheck.choose(jar("spritestream.iris112Jar"));
		assertEquals(HookSet.TEXTURE_BINDING, result.set(), result.missing().toString());
	}

	@Test
	void irisNeoForgeGetsTheTextureViewHooks() {
		IrisHookCheck.Result result = IrisHookCheck.choose(jar("spritestream.irisNeoForgeJar"));
		assertEquals(HookSet.TEXTURE_BINDING, result.set(), result.missing().toString());
	}

	@Test
	void noIrisClassesMeansNoHooks() {
		IrisHookCheck.Result result = IrisHookCheck.choose(name -> null);
		assertEquals(HookSet.NONE, result.set());
		assertTrue(result.missing().size() >= 8, result.missing().toString());
		assertTrue(result.missing().stream().allMatch(m -> m.endsWith("(class not found)")), result.missing().toString());
	}

	@Test
	void aChangedSharedMethodTurnsEverythingOff() {
		Function<String, byte @Nullable []> iris = jar("spritestream.iris112Jar");
		// Pretend TransformPatcher is some other class: patchSodium is then missing.
		IrisHookCheck.Result result = IrisHookCheck.choose(
			name -> iris.apply(name.equals("net/irisshaders/iris/pipeline/transform/TransformPatcher") ? "net/irisshaders/iris/gl/sampler/GlSampler" : name)
		);
		assertEquals(HookSet.NONE, result.set());
		assertEquals(1, result.missing().size(), result.missing().toString());
		assertTrue(result.missing().get(0).startsWith("TransformPatcher.patchSodium"), result.missing().toString());
	}

	@Test
	void missingIrisApiOrFragmentTypeDisablesHooks() {
		Function<String, byte @Nullable []> iris = jar("spritestream.iris112Jar");
		for (String missing : List.of("api/v0/IrisApi", "pipeline/transform/PatchShaderType")) {
			IrisHookCheck.Result result = IrisHookCheck.choose(name -> name.endsWith("/" + missing) ? null : iris.apply(name));
			assertEquals(HookSet.NONE, result.set(), missing);
		}
	}

	@Test
	void theMixinListMatchesTheMixinClasses() {
		for (HookSet set : List.of(HookSet.TEXTURE_BINDING)) {
			for (String mixin : set.mixins()) {
				String resource = "dev/spritestream/mixin/" + mixin.replace('.', '/') + ".class";
				Assumptions.assumeTrue(System.getProperty("spritestream.iris112Jar") != null, "built without Iris hooks");
				assertTrue(IrisHookCheckTest.class.getClassLoader().getResource(resource) != null, resource);
			}
		}
		assertEquals(List.of(), HookSet.NONE.mixins());
	}
}
