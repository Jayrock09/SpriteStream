package dev.spritestream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.spritestream.IrisHookCheck.HookSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Which Iris versions stream, and with which hooks. */
class IrisCompatTest {
	private static final IrisHookCheck.Result MODERN = new IrisHookCheck.Result(HookSet.TEXTURE_BINDING, List.of());
	private static final IrisHookCheck.Result BROKEN = new IrisHookCheck.Result(HookSet.NONE, List.of("TransformPatcher.patchSodium(...)"));

	private static IrisCompat.Decision decide(final String version, final IrisHookCheck.Result check) {
		return IrisCompat.decide(version, true, check);
	}

	@Test
	void noIrisStreamsWithoutHooks() {
		IrisCompat.Decision decision = IrisCompat.decide(null, true, new IrisHookCheck.Result(HookSet.NONE, List.of()));
		assertTrue(decision.stream());
		assertEquals(HookSet.NONE, decision.hooks());
		assertNull(decision.whyOff());
	}

	@Test
	void iris112UsesTextureViews() {
		IrisCompat.Decision decision = decide("1.12.3+26.4", MODERN);
		assertTrue(decision.stream());
		assertEquals(HookSet.TEXTURE_BINDING, decision.hooks());
	}

	@Test
	void iris112PreReleaseStreams() {
		assertTrue(decide("1.12.4-snapshot+mc26.4-local", MODERN).stream());
	}

	@Test
	void olderIrisIsOff() {
		for (String version : List.of("1.11.7+mc26.3", "1.10.4+mc26.3")) {
			IrisCompat.Decision decision = decide(version, MODERN);
			assertFalse(decision.stream(), version);
			assertTrue(decision.whyOff().contains("older than 1.12"), decision.whyOff());
		}
	}

	@Test
	void anyIrisMissingHookedCodeIsOff() {
		for (String version : List.of("1.12.0+mc26.3", "1.12.3+26.4", "1.13.0+mc26.4", "2.0.0")) {
			IrisCompat.Decision decision = decide(version, BROKEN);
			assertFalse(decision.stream(), version);
			assertTrue(decision.whyOff().contains("TransformPatcher.patchSodium"), decision.whyOff());
		}
	}

	@Test
	void futureIrisWithTheCurrentApiStreams() {
		assertTrue(decide("1.13.0+mc26.4", MODERN).stream());
	}

	@Test
	void jarWithoutHooksIsOffWhenIrisIsInstalled() {
		IrisCompat.Decision decision = IrisCompat.decide("1.12.3+26.4", false, MODERN);
		assertFalse(decision.stream());
	}

	@Test
	void shaderPacksNeedTheTextureViewHooks() {
		assertTrue(IrisCompat.shaderPacksPossible(HookSet.TEXTURE_BINDING));
		assertFalse(IrisCompat.shaderPacksPossible(HookSet.NONE));
	}
}
