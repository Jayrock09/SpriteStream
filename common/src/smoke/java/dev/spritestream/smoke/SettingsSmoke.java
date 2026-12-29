package dev.spritestream.smoke;

import dev.spritestream.SpriteStreamConfig;
import dev.spritestream.SpriteStreamMod;
import dev.spritestream.SpriteStreamSettingsScreen;
import java.nio.file.Files;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

/** Exercises the loader's actual factory and native widgets in an isolated smoke directory. */
public final class SettingsSmoke implements Runnable {
	private final Minecraft game = Minecraft.getInstance();
	private Screen parent;
	private int frames;

	private <T extends AbstractWidget> T widget(Class<T> type, String prefix) {
		return game.gui.screen().children().stream().filter(type::isInstance).map(type::cast)
			.filter(w -> w.getMessage().getString().startsWith(prefix)).findFirst()
			.orElseThrow(() -> new AssertionError("Missing widget " + prefix));
	}

	private void click(AbstractWidget widget) {
		if (!widget.active) throw new AssertionError("Inactive " + widget.getMessage());
		var mouse = new MouseButtonEvent(widget.getX() + widget.getWidth() / 2.0, widget.getY() + 9, new MouseButtonInfo(0, 0));
		widget.onClick(mouse, false);
		widget.onRelease(mouse);
	}

	@Override
	public void run() {
		try {
			switch (++frames) {
				case 1 -> {
					if (!game.gameDirectory.getCanonicalFile().getName().equals("smoke-settings")) throw new AssertionError("Wrong test directory");
					parent = SettingsMenu.open(game);
				}
				case 12 -> {
					if (!(game.gui.screen() instanceof SpriteStreamSettingsScreen)) throw new AssertionError("Wrong screen");
					Screenshot.grab(game.gameDirectory, "settings.png", game.gameRenderer.mainRenderTarget(), 1, message -> {});
				}
				case 24 -> {
					var path = SpriteStreamConfig.path();
					var original = Files.readString(path);
					widget(EditBox.class, "").setValue("0");
					if (widget(Button.class, "Save").active) throw new AssertionError("Invalid budget accepted");
					widget(EditBox.class, "").setValue("8192");
					click(widget(Button.class, "Save"));
					if (!(game.gui.screen() instanceof net.minecraft.client.gui.screens.ConfirmScreen)) throw new AssertionError("Missing warning");
					click(widget(Button.class, "Cancel"));
					if (!Files.readString(path).equals(original)) throw new AssertionError("Warning changed config");
					click(widget(Button.class, "Defaults"));
					click(widget(Button.class, "Cancel"));
					if (game.gui.screen() != parent || !Files.readString(path).equals(original)) throw new AssertionError("Cancel");
					parent.onClose();
					parent = SettingsMenu.open(game);
					var active = SpriteStreamMod.config.copy();
					int budget = 384;
					widget(EditBox.class, "").setValue(String.valueOf(budget));
					click(widget(AbstractSliderButton.class, "Detail distance"));
					click(widget(Button.class, "Minimum"));
					click(widget(Button.class, "Save"));
					if (game.gui.screen() != parent) throw new AssertionError("Save or return failed");
					var saved = SpriteStreamConfig.readForEditing(path);
					if (saved.baseResolution == active.baseResolution || saved.vramBudgetMiB != budget ||
						saved.qualityBias != SpriteStreamMod.config.qualityBias || saved.qualityBias == active.qualityBias ||
						active.baseResolution != SpriteStreamMod.config.baseResolution || active.vramBudgetMiB != SpriteStreamMod.config.vramBudgetMiB) {
						throw new AssertionError("Incorrect saved or live values");
					}
					parent.onClose();
					parent = SettingsMenu.open(game);
					if (!widget(EditBox.class, "").getValue().equals(String.valueOf(budget))) throw new AssertionError("Reopen");
					game.gui.screen().onClose();
					SpriteStreamMod.LOGGER.info("[SpriteStream] Smoke test: settings passed");
					game.stop();
				}
			}
		} catch (Exception | AssertionError e) {
			SpriteStreamMod.LOGGER.error("Settings test failed", e);
			game.stop();
		}
	}
}
