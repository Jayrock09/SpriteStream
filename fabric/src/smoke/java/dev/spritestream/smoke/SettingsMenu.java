package dev.spritestream.smoke;

import com.terraformersmc.modmenu.gui.ModsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

final class SettingsMenu {
	static Screen open(Minecraft client) {
		ModsScreen menu = new ModsScreen(client.gui.screen());
		client.gui.setScreen(menu);
		if (!menu.getModHasConfigScreen("spritestream")) throw new AssertionError("No Mod Menu button");
		menu.safelyOpenConfigScreen("spritestream");
		return menu;
	}
}
