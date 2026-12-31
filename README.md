# SpriteStream

> [!WARNING]
> **AI was used to write the code for this project.** The idea, brainstorming, design and planning were all
> done by a human (Jayrock09). Only the coding was done with AI.

[Download SpriteStream 0.2.0](https://github.com/Jayrock09/SpriteStream/releases/tag/v0.2.0%2B26.4.1)
for Minecraft **26.4.1**. Choose the **Fabric** or **NeoForge** JAR to match your loader.
Use Java 25 and Sodium 0.9.4. Iris 1.12.5 adds shader pack support. Continuity is optional.

The 26.4.1 build checks Iris 1.12.5 on both loaders. The Windows Vulkan startup checks passed with
Sodium alone and with Iris installed. Both loaders registered the test texture and allocated the GPU pool.
Fabric also passed startup with Iris and Continuity together. Connected-texture visuals still need an in-world check.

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
Bliss (POM on) and Alpha Piscium. In-world rendering, shader packs and performance still need validation on 26.4.1.

## Config (`config/spritestream.json`)

On **NeoForge**, open **Mods → SpriteStream → Config**. On **Fabric**, install
[Mod Menu](https://modrinth.com/mod/modmenu), open **Mods**, select **SpriteStream** and click
its configure button. Mod Menu is optional for gameplay.

- **Pool Budget** limits the high-resolution pool in MiB. Type a value or use the 256 MiB steps.
  The two estimates show alternative allocations with shaders off and on. Each includes mipmaps and
  respects the GPU's maximum texture dimensions. Total game VRAM also includes the base atlases,
  framebuffers, shader resources, other mods and driver overhead. Leave headroom for them.
- **Detail Distance** uses `qualityBias`. At 2× the same texture tier is requested roughly twice as
  far away as at 1×, subject to zoom, field of view, screen size, render distance and available memory.
- **Minimum** sets the always-loaded base resolution for eligible block textures. Increasing it from
  64× to 128× can quadruple the base atlas pixel count outside the pool. **Maximum** caps streamed
  detail. Its lowest option is 128× or double the minimum, whichever is higher. Neither setting
  upscales smaller source images.

Both pages show the estimated number of distinct block textures that can fit at once at the
highest resolution requested by the active packs and Maximum setting. The count updates as you
edit the budget and uses the current shader mode. A wall can share one texture while a block
with different sides can use several. Other texture sizes competing for space can reduce the count.

**Low pool capacity** appears in yellow when fewer than eight textures fit at a detail level
and the active packs have more eligible block textures at that level than will fit. Red means
none fit at that level. The estimate accounts for Maximum, the active shader mode, GPU texture
limits and the space SpriteStream reserves for fragmentation. Actual demand changes with the view.
Small pools can still work by showing less detail.

Hover over **Pool Budget** for advice. When saving a limited budget or resolution change, choose
**Adjust Settings** to keep editing or **Save Anyway** to accept the trade-off. A suggested budget
is an example that clears the warning. Check your available VRAM before increasing the budget.

Open **Filtering & Speed...** to adjust streamed block colours up close. **Texture Streaming...**
returns to the main page without discarding edits.

| Close-up Filter | Appearance |
|---|---|
| Sharp (default) | Keeps crisp centres and blends edges to reduce shimmer. Preserves the previous look. |
| Off | Samples a single texel. Try this first if a 128× or 256× pack looks blurry. Edges can shimmer in motion. |
| Smooth | Uses bilinear blending for softer transitions between texture pixels. |
| Auto | Uses Off through 256× and Smooth from 512×, based on each texture's current streamed resolution. |

These modes work without a shader pack. Distant mipmaps, normal and specular maps, and shader pack
temporal anti-aliasing (TAA) are unaffected. **Anisotropy** helps angled surfaces stay clear.
**Animated** caps eligible animated texture frames outside the pool. **Upload** limits texture
transfers per frame. **Detail hold** sets how long recent views influence streaming priority.

**Save** keeps edits from both pages. **Restart Minecraft** to apply starred controls (budget,
resolutions and anisotropy). Other changes apply on save. **Defaults** resets only the current
page. **Cancel** or **Esc** discards edits on both pages. Hover or focus a control for more information.

First launch creates the file. Saving updates only changed fields and retains unknown settings.
If the file is invalid, newer than this build, or changed while the screen was open, the editor
refuses to overwrite it. Manual JSON edits take effect at startup.

| Key | Default | Meaning |
|---|---|---|
| `baseResolution` | 64 | Always-resident resolution of block textures |
| `maxResolution` | 2048 | Largest pool block |
| `vramBudgetMiB` | 2560 | Pool limit shared by all planes (three with a shader pack). Actual allocation depends on texture size limits and alignment. |
| `qualityBias` | 1.0 | Target texels per screen pixel. Lower values request less detail while keeping the same pool allocation. |
| `meshMode` | `TILED` | Terrain face merging. Options are `TILED`, `STRETCH` and `OFF`. Restart after changes. |
| `closeUpFilter` | `SHARP` | Streamed colour magnification. Options are `SHARP`, `OFF`, `SMOOTH` and `AUTO`. |
| `anisotropy` | 16 | Maximum anisotropic filtering for streamed colour. 1 disables it. Limited by the GPU. |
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

## Block Mesh

In **Filtering & Speed → Block Mesh**, choose a mode and restart Minecraft.

* **Tiled** (default) combines matching faces within a 16³ section. It repeats the current sprite once per
  block, keeping rotations, reflections and the gradients used for mipmaps and streamed detail.
* **Stretch** spreads one sprite across a matching rectangle up to 4×4. It can ignore differences in
  rotation within the rectangle. Lighting changes and section boundaries can split a surface.
* **Off** keeps Sodium's individual faces and SpriteStream's normal streaming.

No pack-specific files or block list are required. The renderer reads the active atlas after each reload.
It looks for full UVs on square power-of-two sprites, equal block states, material, tint, light and
ambient occlusion. Animated, translucent, cropped and irregular faces keep their original geometry.
A pack can mix eligible and ineligible faces. The normal base atlas and pool limits still apply.

Block Mesh requires **Sodium 0.9.4**. Remove the separate GrassSpan prototype to use SpriteStream's
controls. The optional Iris mesh integration checks the **Iris 1.12.5** Fabric and NeoForge layouts.

| Rendering path | Block Mesh behavior |
| --- | --- |
| Sodium alone or verified Iris with shaders disabled | Tiled up to 16×16 with the standard Sodium shaders. Stretch up to 4×4. |
| Verified Iris with compatible active shaders | Tiled up to 3×3. Stretch up to 4×4. |
| Other Iris builds, unknown formats or incompatible shader programs | Individual faces. Texture streaming follows its own compatibility checks. |

With shaders enabled, hover over **Block Mesh** to check the current pipeline. Simple terrain programs
that pass through atlas coordinates and sample the texture directly can merge. Every active solid,
cutout and shadow program must be compatible. Programs with moving vertices, parallax offsets,
indirect atlas sampling or extra geometry stages keep individual faces. This includes the tested
Bliss Unstable pack. Changing shader packs rechecks compatibility automatically. Changing the
Block Mesh setting itself requires a restart.

The smaller Tiled limit with shaders leaves Iris lighting, alpha and tangent data intact. Mesh merging
can reduce terrain vertex and index counts. It leaves the texture pool budget unchanged and can add
chunk building and shader work. Use `-Dspritestream.debug=mesh` to log pipeline selection and
sampled eligible face and output quad counts. These counts do not measure FPS.

## Known limits

- The pool is uncompressed RGBA8: the 26.4 render API has no BCn formats.
- Shader packs: `texelFetch` on the atlases and sampling in vertex/geometry shaders still read the base atlas;
  shadows use the base atlas for cut-out alpha, including on tiled faces. An explicit `textureLod(..., 0)` is treated as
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

SpriteStream checks the Iris streaming hooks before applying them. If the required methods have
changed, streaming stays off for the session. Iris can switch shaders without a resource reload,
so the base atlas must remain usable by either rendering path. Block Mesh has its own stricter
compatibility check described above.

## Build and test

Use JDK 25 and the Gradle wrapper. Run `./gradlew build` (`gradlew.bat build` on Windows).
The Fabric and NeoForge JARs are in `fabric/build/libs` and `neoforge/build/libs`. Each compiles the
shared sources in `common/`. The shared unit tests run under `:fabric:test`. Gradle resolves Sodium and
both Iris JARs automatically.

Run one client at a time. These checks open a temporary client under each loader's `build/smoke`,
load a generated 512×512 stone texture, audit mixins after 120 frames and close without opening a world.

```sh
./gradlew :fabric:runClient -PsmokeTest
./gradlew :fabric:runClient -PsmokeTest -Piris
./gradlew :neoforge:runClient -PsmokeTest
./gradlew :neoforge:runClient -PsmokeTest -Piris
```

Add `-Pbaseline` to verify streaming stays off and no pool is allocated. The GitHub workflow builds both
loaders and runs the four startup checks with software rendering. It does not distribute JARs.

Add `-PtestSettings` to a smoke run to exercise the loader's configuration menu, validation,
Cancel, Save and reopening. It uses a disposable config under `build/smoke-settings` and includes
Mod Menu on Fabric. To check a local resource pack, place its ZIP in that loader's
`build/smoke-settings/resourcepacks` folder and add e.g. `-PsmokePack=Stratum512.zip -PsmokeSize=512`.
The check verifies which pack supplied stone and its original pixel dimensions (256, 512, 1024 or 2048).
Use `-PsmokeSize=256` alone with the smoke flags to generate a 256× test texture.
Use `-Pmodmenu` to include Mod Menu in a normal Fabric development launch.

### In-game checks

Start `:fabric:runClient` or `:neoforge:runClient` without `-PsmokeTest` for normal play in
`fabric/run` or `neoforge/run`. Use `-Piris` for Iris and `-Pcontinuity` for Continuity on Fabric.
Place test packs in the corresponding `resourcepacks` and `shaderpacks` directories.

**The screenshot harness changes blocks and freezes time.** Use a disposable world copy in the loader's
`run/saves` directory and create an empty file named `.spritestream-disposable` inside that copy.
Then add `-PtestWorld="Name of copy"`. Screenshots go to `run/spritestream-test` under that loader.

On Windows, run `tools/bench.sh` from Git Bash. It copies the seed world from `run-server/bench`, settings
and selected packs from `fabric/run` into a fresh `fabric/run/benchmarks/bench-*` directory. Each copy
uses additional disk space. Start with `tools/bench.sh survey vanilla off`, then set `SPOTS` to the
printed run directory's `spritestream-bench/spots.txt` for comparable runs.

## License

LGPL-3.0-only. See `COPYING.LESSER` and `COPYING`.
