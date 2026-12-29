package dev.spritestream.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.spritestream.SpriteStreamSettingsScreen;

/** Loaded only when Mod Menu is installed. */
public final class SpriteStreamModMenu implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return SpriteStreamSettingsScreen::new;
	}
}
