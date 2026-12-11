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
echo "== SpriteLoader.loadAndStitch calls"
javap -cp "$cp" -p -c net.minecraft.client.renderer.texture.SpriteLoader 2>&1 | grep -E 'SpriteResourceLoader|location' | head -n 10
echo "== SpriteResourceLoader in every Minecraft jar (vanilla and NeoForge-patched)"
for jar in $(find "$HOME/.gradle" ./neoforge/build ./.gradle -name '*.jar' -size +10M 2>/dev/null | grep -v sources); do
	if unzip -l "$jar" 2>/dev/null | grep -q 'net/minecraft/client/renderer/texture/atlas/SpriteResourceLoader.class'; then
		echo "-- $jar"
		javap -cp "$jar" -p net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader 2>&1 | head -n 12
	fi
done
