# SpriteStream

> [!WARNING]
> **AI was used to write the code for this project.** The idea, brainstorming, design and planning were all
> done by a human (Jayrock09). Only the coding was done with AI.

Development build targeting Minecraft 26.4.1, for **Fabric** and **NeoForge**. Requires **Sodium 0.9.4+**
(0.9.x). Optional: **Iris 1.12+** for shader packs, **Continuity** for connected textures.

The 26.4.1 build uses Iris 1.12.5, which is published for both loaders and both Minecraft 26.4 patch releases.
SpriteStream's Iris hook pre-flight is checked against both release jars. Full NeoForge shader-pack rendering still
needs an in-game test; the previous 26.4/26.3 builds remain separate.

Lets huge block texture packs (512x–2048x, including LabPBR packs with POM) run inside a fixed VRAM budget.

- Every block texture is stored in the atlas at a small **base resolution** (64x by default). Iris builds its
  `normals`/`specular` atlases at the same size, so those stay small too.
- A grid of rays cast through the screen every frame measures how many **screen pixels each block texture
  actually covers** (`screenHeight / (2 · depth · tan(fovY/2))` pixels per block). Zooming lowers the FOV,
  so zoomed-in distant blocks are upgraded the same way near ones are.
- Textures that need more than the base get a block in the **high-res pool**. The pool is one large texture
  per plane: colour, plus normal and specular while an Iris shader pack is active. A texture takes a
  power-of-two square sized to the resolution it needs, so resolutions share the space according to what is
  on screen. The pool is allocated once from `vramBudgetMiB` and never grows. When it is full, textures
  holding more than they currently need are evicted, or the request drops a step.
- Upgrades are decoded on background threads from the pack's original PNGs (`_n`/`_s` too), uploaded under a
  per-frame byte budget, and faded in over the base texture.
- **Without a shader pack:** Sodium's terrain shader is patched to sample the pool.
- **With an Iris shader pack:** every `texture`, `textureLod` and `textureGrad` call on `gtexture`, `normals`
  or `specular` in the pack's terrain programs is routed through the pool. Atlas UVs are kept, so POM code that
  walks UVs inside a tile keeps working. The pool is registered with Iris's own sampler system, so it binds
  on both Iris's OpenGL and Vulkan backends.

Previous versions were tested on Vulkan with Optimum Realism 512x and Stratum 1024x, without shaders and with
Bliss (POM on) and Alpha Piscium. The 26.4.1 port needs its own runtime and visual validation.

## Config (`config/spritestream.json`)

| Key | Default | Meaning |
|---|---|---|
| `baseResolution` | 64 | Always-resident resolution of block textures |
| `maxResolution` | 2048 | Largest pool block |
| `vramBudgetMiB` | 2560 | Total pool size, shared by all planes (3 planes with a shader pack, so each gets a third) |
| `qualityBias` | 1.0 | Texels per screen pixel to aim for (lower = less VRAM, softer) |
| `otherAtlasResolution` | 256 | Cap for item/particle/chest/etc. atlases (0 = off; GUI is never capped) |
| `animatedResolution` | 256 | Cap for animated textures (these are not streamed) |
| `probeColumns` / `probeRows` | 64 / 36 | Probe ray grid (jittered 4×4 over 16 frames) |
| `uploadMiBPerFrame` | 24 | Upload budget per frame |
| `evictDelaySeconds` | 3.0 | How long a texture keeps its resolution after it stops being needed |
| `fadeSeconds` | 0.25 | Fade-in time for upgrades |
| `preparePbrMapsAtLoad` | true | With Iris, shrink `_n`/`_s` maps while the pack loads so turning shaders on does not stall the game |
| `skipPbrMapsInBlockAtlas` | true | Don't decode `_n`/`_s` maps just for vanilla's block atlas (nothing draws them there); faster loading |
| `decodeThreads` | 3 | Background threads decoding upgrades |
| `logStats` | true | Write a pool status line to the log every few seconds |

## Known limits

- The pool is uncompressed RGBA8: the 26.4 render API has no BCn formats.
- Shader packs: `texelFetch` on the atlases and sampling in vertex/geometry shaders still read the base atlas;
  the shadow pass is not patched (it only needs cut-out alpha). An explicit `textureLod(..., 0)` is treated as
  "sharpest pool level".
- Turning a shader pack on or off rebuilds the pool once (it adds or drops the normal/specular planes).
- Connected/random textures (Continuity, OptiFine CTM format) are linked to their blocks by reading the pack's
  `optifine/ctm/**.properties` (`matchTiles`, `matchBlocks`, `tiles`); formats other than OptiFine CTM are not.
- Block items in hand and GUI, and entity textures, are not streamed.
- The whole pack is still decoded once at load to build the base atlas (with Iris, the `_n`/`_s` maps too, so
  that Iris's PBR atlas build is instant later). Stratum 2048x loads in about 24 s without Iris and about 46 s
  with Iris (RX 9070 PC, from a 17 GB zip).
- Animated textures (water, lava, fire, ...) are not streamed; they are capped at `animatedResolution`.
- The pool is allocated up front at `vramBudgetMiB`, whether or not it fills up. On cards with 8 GB or less,
  lower it (e.g. 1024–1536).

## Iris version

| Iris | Backend | What SpriteStream does |
|---|---|---|
| none | any | Streams through Sodium's terrain shader |
| 1.12+ | Vulkan or OpenGL | Streams with and without shader packs (samplers bound as texture views) |
| older than 1.12, or one whose code changed | any | Turns itself off and logs one line saying why; textures load as without the mod |

Iris 1.11 was made for 26.3 and does not run on 26.4, so its hooks were removed in the 26.4 port.

Before the Iris hooks are applied, SpriteStream reads the installed Iris's class files and checks that every
method it hooks or calls is there. If they don't fit (for example a future Iris that changed those internals),
it turns itself off instead of crashing the game. It never runs "half on", because Iris does not reload
resource packs when you toggle shaders, so a shader pack turned on later would be stuck with the 64x base
textures.

## Build / test

Needs JDK 25. The code shared by both loaders is in `common/`; `fabric/` and `neoforge/` each compile it into
their own jar. Sodium comes from CaffeineMC's maven and Iris from Modrinth, so nothing has to be set up by hand.

```
gradlew build                                              # both jars: fabric/build/libs and neoforge/build/libs
gradlew :fabric:runClient -PtestWorld="<world in run/saves>"  # automated A/B screenshots into run/spritestream-test
gradlew :fabric:runClient -Piris -PtestWorld="<world>"        # same, with Iris (shader pack set in run/config/iris.properties)
gradlew :fabric:runClient -Pbaseline -PtestWorld="<world>"    # SpriteStream disabled, for comparisons
gradlew :neoforge:runClient                                 # NeoForge dev client (-PtestWorld, -Pbaseline, -PsmokeTest work too)
gradlew :fabric:runClient -PsmokeTest                       # draws 120 frames, checks every mixin applies, then quits
gradlew :neoforge:runClient -PsmokeTest -Piris              # also loads the actual NeoForge Iris release
gradlew :fabric:runClient -PsmokeTest -Piris                # same check on Fabric with Iris
```

The test runs expect a world in `run/saves` and packs in `run/resourcepacks` / `run/shaderpacks`; those are
not part of the repository.

GitHub Actions builds both jars and runs the tests on every push, then starts each loader's client on a
software renderer with `-PsmokeTest`, so a mixin that no longer fits fails the check.

## License

LGPL-3.0-only. See `COPYING.LESSER` and `COPYING`.
