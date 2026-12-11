#!/usr/bin/env bash
# Prints the signatures of the game methods SpriteStream hooks or calls, straight from the 26.4 jars Gradle
# downloaded, so a moved or renamed method shows up before anyone launches the game.
set -u
mc=$(find "$HOME/.gradle" . -path '*minecraft*' -name '*.jar' -size +10M 2>/dev/null | grep -i -v sources | grep -E 'merged|client|minecraft-' | head -n 1)
# Mojang's own libraries (the render API lives in one of them).
libs=$(find "$HOME/.gradle/caches" -path '*com.mojang*' -name '*.jar' 2>/dev/null | grep -v sources | tr '\n' ':')
cp="$mc:$libs"
echo "minecraft jar: $mc"
show() {
	echo "== $1"
	javap -cp "$cp" -p "$1" 2>&1 | grep -E "${2:-.}" | head -n 40
}
show net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader
show com.mojang.renderpearl.api.commands.CommandEncoder 'write|copy|Texture|Buffer|submit|fence|Fence|interface'
show com.mojang.renderpearl.api.buffers.GpuBuffer 'map|class|interface|USAGE'
show com.mojang.renderpearl.api.device.GpuDevice 'create|interface'
show com.mojang.blaze3d.systems.RenderSystem 'Device|device|Sampler|Thread|static'
show com.mojang.renderpearl.api.device.DeviceInfo '.'
echo "== Screenshot.takeScreenshot body"
javap -cp "$cp" -p -c net.minecraft.client.Screenshot 2>&1 | grep -E 'invoke|Method|static void' | head -n 40
echo "== SpriteLoader.loadAndStitch calls"
javap -cp "$cp" -p -c net.minecraft.client.renderer.texture.SpriteLoader 2>&1 | grep -E 'SpriteResourceLoader|location' | head -n 10
