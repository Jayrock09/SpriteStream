package dev.spritestream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class PackCompatibilityTest {
	private static final int GPU_LIMIT = 16384;
	private final SpriteStreamConfig draft = SpriteStreamConfig.defaults();
	private final PackCompatibility pack = new PackCompatibility();

	private void add(int size, int count) {
		for (int i = 0; i < count; i++) pack.recordSource(size);
	}

	@Test
	void keepsEstimateWhenTheWarningClears() {
		add(2048, 812);
		draft.vramBudgetMiB = 128;
		assertEquals(new PackCompatibility.Estimate(2048, 5), pack.estimate(draft, false, GPU_LIMIT));
		draft.vramBudgetMiB = 1024;
		for (boolean shaders : new boolean[]{false, true}) {
			assertNull(pack.assess(draft, shaders, GPU_LIMIT));
			assertEquals(new PackCompatibility.Estimate(2048, shaders ? 13 : 40), pack.estimate(draft, shaders, GPU_LIMIT));
		}
		assertEquals(new PackCompatibility.Estimate(2048, 0), pack.estimate(draft, false, 1024));
	}

	@Test
	void countsOnlyEligibleTexturesAtHighestRequestedTier() {
		draft.vramBudgetMiB = 1024;
		assertNull(pack.estimate(draft, false, GPU_LIMIT));
		add(256, 20);
		add(512, 4);
		add(2048, 1);
		assertEquals(new PackCompatibility.Estimate(2048, 1), pack.estimate(draft, false, GPU_LIMIT));
		draft.maxResolution = 512;
		assertEquals(new PackCompatibility.Estimate(512, 5), pack.estimate(draft, false, GPU_LIMIT));
		draft.maxResolution = 256;
		assertEquals(new PackCompatibility.Estimate(256, 25), pack.estimate(draft, false, GPU_LIMIT));
	}

	@Test
	void skipsTexturesAlreadyCoveredByTheBaseAtlas() {
		add(256, 20);
		draft.baseResolution = 256;
		assertNull(pack.estimate(draft, false, GPU_LIMIT));
		draft.baseResolution = 128;
		assertEquals(new PackCompatibility.Estimate(256, 20), pack.estimate(draft, false, GPU_LIMIT));
	}

	@Test
	void matchesActualTierAssignmentsWithAndWithoutShaders() {
		add(2048, 800);
		for (boolean shaders : new boolean[]{false, true}) {
			draft.vramBudgetMiB = 128;
			var warning = pack.assess(draft, shaders, GPU_LIMIT);
			assertNotNull(warning);
			assertEquals(shaders, warning.shaders());
			assertEquals(2048, warning.resolution());
			assertEquals(shaders ? 1 : 5, warning.capacity());
			var layout = PoolLayout.compute(128L << 20, shaders ? 3 : 1, 2048, 64, GPU_LIMIT);
			int cells = new BlockGrid(layout.width(), layout.height()).totalCells();
			int[] requested = new int[20];
			Arrays.fill(requested, 2048);
			int[] fitted = ResolutionMath.fit(requested, ResolutionMath.assignmentCells(cells));
			assertEquals(warning.capacity(), Arrays.stream(fitted).filter(size -> size == 2048).count());
			assertEquals(128, draft.vramBudgetMiB);
			assertEquals(shaders ? 768 : 256, warning.suggestedMiB());
			draft.vramBudgetMiB = warning.suggestedMiB();
			assertNull(pack.assess(draft, shaders, GPU_LIMIT));
		}
	}

	@Test
	void ignoresEmptyPacksAndOutliersThatFit() {
		draft.vramBudgetMiB = 128;
		assertNull(pack.assess(draft, false, GPU_LIMIT));
		add(64, 400);
		add(512, 800);
		add(2048, 1);
		assertNull(pack.assess(draft, true, GPU_LIMIT));
		add(2048, 4);
		assertNull(pack.assess(draft, false, GPU_LIMIT));
		add(2048, 1);
		assertNotNull(pack.assess(draft, false, GPU_LIMIT));
	}

	@Test
	void honorsTheDraftMaximumAndMixedSourceSizes() {
		add(4096, 4);
		add(3072, 4);
		draft.vramBudgetMiB = 128;
		assertEquals(2048, pack.assess(draft, false, GPU_LIMIT).resolution());
		draft.maxResolution = 1024;
		assertNull(pack.assess(draft, false, GPU_LIMIT));
		assertNotNull(pack.assess(draft, true, GPU_LIMIT));
		draft.maxResolution = 512;
		assertNull(pack.assess(draft, true, GPU_LIMIT));
	}

	@Test
	void warnsWhenNoFullTextureFitsAndChecksSuggestedSize() {
		add(4096, 90);
		draft.maxResolution = 4096;
		draft.vramBudgetMiB = 128;
		var warning = pack.assess(draft, true, GPU_LIMIT);
		assertEquals(0, warning.capacity());
		assertTrue(warning.suggestedMiB() > 128);
		draft.vramBudgetMiB = warning.suggestedMiB();
		assertNull(pack.assess(draft, true, GPU_LIMIT));
	}

	@Test
	void doesNotRecommendMoreVramWhenGpuDimensionsAreTheLimit() {
		add(2048, 500);
		draft.vramBudgetMiB = 128;
		assertEquals(0, pack.assess(draft, false, 4096).suggestedMiB());
		assertEquals(0, pack.assess(draft, false, 1024).capacity());
		assertEquals(0, pack.assess(draft, false, 64).suggestedMiB());
		draft.baseResolution = 256;
		draft.maxResolution = 512;
		assertNull(pack.assess(draft, false, 4096));
	}
}
