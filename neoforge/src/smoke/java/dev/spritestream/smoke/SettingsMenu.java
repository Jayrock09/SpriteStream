package dev.spritestream.smoke;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.modlist.ModListScreen;

final class SettingsMenu {
	static Screen open(Minecraft client) {
		Screen menu = ModListScreen.create(client.gui.screen());
		client.gui.setScreen(menu);
		var container = ModList.get().getModContainerById("spritestream").orElseThrow();
		var factory = container.getCustomExtension(IConfigScreenFactory.class).orElseThrow();
		client.gui.setScreen(factory.createScreen(container, menu));
		return menu;
	}
}
