package dev.spritestream.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TerrainBatchTest {
	@Test
	void irisTileCodeRoundTripsWithoutTouchingTangentLightOrSection() {
		for (int packed : new int[]{0x8100f0ab, 0xff01eff0}) {
			assertEquals(packed, TerrainBatch.encodeIris(packed, 7));
			for (int exponent = 1; exponent <= 15; exponent++) {
				for (int u = 1; u <= 3; u++) for (int v = 1; v <= 3; v++) {
					if (u * v == 1) continue;
					int bits = 7 | TerrainBatch.irisMaterial(exponent, (u - 1) | ((v - 1) << 4));
					int value = TerrainBatch.encodeIris(packed, bits);
					assertEquals(packed, value & ~0xfe0000);
					int code = (value >> 17) & 127;
					assertEquals(exponent, (code - 1) / 8 + 1);
					int pair = (code - 1) % 8 + 1;
					assertEquals(u, pair % 3 + 1);
					assertEquals(v, pair / 3 + 1);
				}
			}
		}
	}

	@Test
	void everyRotationAndReflectionKeepsItsRepeatCounts() {
		int valid = 0;
		for (int map = 0; map < 256; map++) {
			if (!TerrainBatch.orthogonal(map)) continue;
			valid++;
			boolean swapsAxes = ((map ^ (map >> 2)) & 3) == 2;
			for (int w = 1; w <= 16; w++) {
				for (int h = 1; h <= 16; h++) {
					int packed = TerrainBatch.repeats(map, w, h);
					assertEquals(swapsAxes ? h : w, (packed & 15) + 1);
					assertEquals(swapsAxes ? w : h, (packed >>> 4) + 1);
				}
			}
		}
		assertEquals(8, valid);
	}
}
