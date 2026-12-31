package dev.spritestream;

import org.jspecify.annotations.Nullable;

/** Counts original block sizes once per stitched atlas. No pack names, files or pixels are retained. */
final class PackCompatibility {
	// Advisory headroom for several nearby blocks, not a requirement for loading a pack.
	private static final int NEARBY_TEXTURES = 8;
	private final int[] counts = new int[Integer.SIZE];

	void recordSource(int largestSide) {
		if (largestSide >= BlockGrid.CELL) {
			counts[Integer.numberOfTrailingZeros(Integer.highestOneBit(largestSide))]++;
		}
	}

	/** A zero suggested budget means raising the budget alone cannot clear the warning. */
	record Warning(int resolution, int capacity, int suggestedMiB, boolean shaders) {}

	record Estimate(int resolution, int textures) {}

	/** Highest requested tier in the active packs, even if the GPU cannot fit it. */
	@Nullable Estimate estimate(SpriteStreamConfig config, boolean shaders, int textureLimit) {
		return findTier(config, layout(config, config.vramBudgetMiB, shaders ? 3 : 1, textureLimit), false);
	}

	@Nullable Warning assess(SpriteStreamConfig config, boolean shaders, int textureLimit) {
		int planes = shaders ? 3 : 1;
		PoolLayout layout = layout(config, config.vramBudgetMiB, planes, textureLimit);
		Estimate limited = findTier(config, layout, true);
		if (limited == null) return null;

		// Only offer an example that clears every constrained tier on this GPU.
		int suggestion = 0;
		if (findTier(config, layout(config, 65536, planes, textureLimit), true) == null) {
			for (int mib = (config.vramBudgetMiB / 128 + 1) * 128; mib <= 65536; mib += 128) {
				if (findTier(config, layout(config, mib, planes, textureLimit), true) == null) {
					suggestion = mib;
					break;
				}
			}
		}
		return new Warning(limited.resolution(), limited.textures(), suggestion, shaders);
	}

	private static @Nullable PoolLayout layout(SpriteStreamConfig config, int mib, int planes, int limit) {
		return PoolLayout.compute((long) mib << 20, planes, config.maxResolution, config.baseResolution, limit);
	}

	private @Nullable Estimate findTier(SpriteStreamConfig config, @Nullable PoolLayout layout, boolean limitedOnly) {
		int eligible = 0;
		for (int bit = counts.length - 2; bit >= Integer.numberOfTrailingZeros(BlockGrid.CELL); bit--) {
			int tier = 1 << bit;
			if (tier <= config.baseResolution) break;
			eligible += counts[bit];
			// Sources above Maximum compete at Maximum, including in mixed-resolution packs.
			if (tier > config.maxResolution || eligible == 0) continue;
			int slots = capacity(layout, tier);
			if (!limitedOnly || slots < Math.min(eligible, NEARBY_TEXTURES)) {
				return new Estimate(tier, Math.min(eligible, slots));
			}
		}
		return null;
	}

	private static int capacity(@Nullable PoolLayout layout, int tier) {
		if (layout == null || tier > layout.maxResolution()) return 0;
		int cells = (layout.width() / BlockGrid.CELL) * (layout.height() / BlockGrid.CELL);
		return ResolutionMath.assignmentCells(cells) / BlockGrid.cellsFor(tier);
	}
}
