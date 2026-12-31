# Changelog

## 0.2.0+26.4.1

### Block Mesh
- Tiled merges matching terrain faces and repeats the resource pack texture once per block. Stretch is optional. Choose Off to keep individual faces.
- Supports Sodium 0.9.4 and the verified Iris 1.12.5 builds. With an active shader pack, compatible terrain and shadow programs can merge. Complex shaders such as Bliss keep individual faces and retain texture streaming.
- Switching shader packs rechecks compatibility. Hover over Block Mesh under Filtering & Speed to see whether the current shaders allow merging. Changing the mesh mode requires a restart.
- Mesh merging can reduce terrain buffer use. The configured texture budget stays the same.

### Settings
- Both settings pages show an estimated full-detail texture count for the active resource packs and shader mode. Many blocks can share the same texture.
- Active resource packs now trigger a warning if the SpriteStream pool can hold very few high-detail textures. Players can adjust settings or save anyway.
- Filtering & speed adds sharp, unfiltered, smooth and automatic close-up sampling. Auto keeps 256× and lower tiers crisp and smooths larger tiers.
- Adjust anisotropy, animated texture resolution, uploads per frame and how long recently seen textures keep priority. Starred settings require restarting Minecraft.
- Configure SpriteStream through NeoForge's Mods list or Fabric's optional Mod Menu.
- Preview estimated pool VRAM with shaders on and off. Large budget or minimum resolution increases require confirmation.
- Detail distance, fade and logging apply on Save. Restart Minecraft for pool budget and resolution changes.
- The editor preserves unknown settings and checks for external edits before saving.

### Minecraft 26.4.1 and NeoForge
- This build targets Minecraft 26.4.1, Fabric API 0.170.1, Sodium 0.9.4 and Iris 1.12.5.
- Both loaders passed in-world checks with Iris on Vulkan, including a test shader with solid, cutout and shadow programs. NeoForge uses its own Iris dependency.
- Iris 1.11 support removed: it was made for 26.3 and doesn't run on 26.4.

### Fixes
- Disabled streaming now skips atlas resizing, GPU pool allocation and terrain shader changes together.
- NeoForge sprites with custom constructors use the original loader.
- The screenshot and benchmark tools require disposable saves. Each benchmark gets its own directory.
- Automated checks load a generated 512×512 block texture on both loaders, with and without Iris.
- A texture that failed to decode leaked the memory of the levels already decoded.
- A config file that couldn't be read (a typo in the JSON, for example) was overwritten with the defaults. It is
  now left alone and the defaults are used for that session.

## 0.1.0-beta.1+26.3 — first public beta

First release.

### Streaming
- Block textures are kept at a 64x base resolution; textures covering pixels on screen are streamed in at the
  resolution those pixels need (up to 2048x), inside a fixed VRAM pool (`vramBudgetMiB`, default 2560 MiB).
- Screen-space probe measures pixels per block, so zooming upgrades distant blocks.
- Background decoding with a per-frame upload budget and fade-in.
- Sharp magnification: close-up texels stay crisp with anti-aliased edges instead of a bilinear blur.

### Shader packs (Iris 1.11+)
- Normal and specular (LabPBR) maps stream alongside colour while a shader pack is active.
- Terrain shaders are patched so `texture`/`textureLod`/`textureGrad` reads (including ones inside helper
  functions, as in Bliss) go through the pool; POM keeps working.
- Iris's PBR maps are shrunk during resource loading, so enabling a shader pack does not stall the game.
- LabPBR-aware mipmaps for specular maps: emissive textures glow only where the texture says so and keep glowing
  on the small textures used far away; metal IDs are no longer averaged into wrong values.

### Compatibility
- Connected/random textures (Continuity, OptiFine CTM format, including Continuity's renamed tiles) stream.
- Entity textures in the block atlas, animated textures and the non-block atlases are capped instead of streamed.
- Iris 1.11.x (current public release) and 1.12+ are both supported. The hook set is picked at startup from
  what the installed Iris actually has: 1.12 binds the pool as texture views (Vulkan and OpenGL), 1.11 as
  OpenGL texture names (Iris 1.11 runs shader packs on OpenGL only; on Vulkan SpriteStream streams without
  shaders).
- Safe fallback: with an unsupported Iris (older than 1.11, or one whose internals changed) SpriteStream turns
  itself off with one clear log line instead of crashing.

### Performance
- The screen probe casts a fixed number of rays per second instead of per frame: with shaders off, frame rates
  went from ~235–510 to ~1200–1860 fps in testing (1440p, Optimum Realism 1024x); with shader packs it frees
  0.8–1.5 ms of render-thread time per frame.
- Patched shaders remember the last sprite per pixel, skipping repeated lookups in POM loops (+7% on close-ups
  with Bliss).
- Zooming in (spyglass, zoom mods) no longer makes the probe expensive (6.9 → 1.7 ms per frame).
- No more ~1 s freeze the first time an item appears with a shader pack on: item and chest PBR maps are
  prepared while the pack loads.

### Loading
- PBR packs: `_n`/`_s` maps are no longer decoded at full size just to fill vanilla's block atlas
  (`skipPbrMapsInBlockAtlas`), which shortens loading and lowers RAM use.
