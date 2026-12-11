#!/usr/bin/env bash
# Prints the signatures of the game methods SpriteStream hooks, straight from the 26.4 jars Gradle downloaded,
# so a moved or renamed method shows up before anyone launches the game.
set -u
jar=$(find "$HOME/.gradle" . -path '*minecraft*' -name '*.jar' -size +10M 2>/dev/null | grep -i -v sources | grep -E 'merged|client|minecraft-' | head -n 1)
echo "jar: $jar"
[ -z "$jar" ] && exit 0
for cls in \
	net.minecraft.client.renderer.GameRenderer \
	net.minecraft.client.renderer.ShaderManager\$Configs \
	net.minecraft.client.renderer.texture.SpriteLoader \
	net.minecraft.client.renderer.texture.TextureAtlas \
	net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader \
	net.minecraft.client.Screenshot; do
	echo "== $cls"
	javap -cp "$jar" -p "$cls" 2>&1 | grep -E 'update|getShader|loadAndStitch|create|upload|grab|takeScreenshot|class ' | head -n 25
done
echo "== SpriteLoader.loadAndStitch calls"
javap -cp "$jar" -p -c net.minecraft.client.renderer.texture.SpriteLoader 2>&1 | grep -E 'SpriteResourceLoader|location' | head -n 10
