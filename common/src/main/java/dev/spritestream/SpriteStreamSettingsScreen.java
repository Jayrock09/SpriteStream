package dev.spritestream;

import java.io.IOException;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Shared by Mod Menu and NeoForge. Only Save can modify the file or the active settings. */
public final class SpriteStreamSettingsScreen extends Screen {
	private static final int ACCENT = 0xff72ead2;
	private static final int MUTED = 0xffb6c7d1;
	private static final int WARN = 0xffffcc78;
	private final @Nullable Screen parent;
	private final int textureLimit;
	private SpriteStreamConfig original;
	private SpriteStreamConfig draft;
	private String budgetText;
	private boolean budgetValid = true;
	private @Nullable String readError;
	private boolean saveFailed;
	private boolean advanced;
	private int left, top, span;
	private EditBox budget;
	private Button maximum;
	private Button save;

	public SpriteStreamSettingsScreen(@Nullable Screen parent) {
		super(label("title"));
		this.parent = parent;
		textureLimit = PoolPage.textureLimit();
		try {
			original = SpriteStreamConfig.readForEditing(SpriteStreamConfig.path());
		} catch (IOException e) {
			readError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
			SpriteStreamMod.LOGGER.warn("Could not open SpriteStream settings", e);
			original = SpriteStreamMod.config;
		}
		draft = original.copy();
		budgetText = Integer.toString(draft.vramBudgetMiB);
	}

	private static Component label(String key, Object... args) {
		return Component.translatable("spritestream." + key, args);
	}

	private Button button(Component text, String tip, int x, int y, int w, Button.OnPress click) {
		return addRenderableWidget(Button.builder(text, click).bounds(x, top + y, w, 20)
			.tooltip(Tooltip.create(label(tip))).build());
	}

	@Override
	protected void init() {
		span = Math.min(366, width - 24);
		left = (width - span) / 2;
		top = (height - 226) / 2;
		if (readError != null) {
			addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> onClose())
				.bounds(left, top + 206, span, 20).build());
			return;
		}

		int right = left + span;
		int half = (span - 6) / 2;
		button(label(advanced ? "back" : "advanced"), "pages.tip", right - 142, 0, 142, b -> {
			advanced = !advanced;
			rebuildWidgets();
		});
		if (advanced) addAdvanced(right, half);
		else addStreaming(right, half);
		addActions(right);
		refresh();
	}

	private void addStreaming(int right, int half) {
		button(Component.literal("−"), "less", right - 132, 24, 24, b -> adjustBudget(-256));
		budget = addRenderableWidget(new EditBox(font, right - 104, top + 24, 76, 20, label("budget")));
		budget.setCentered(true);
		budget.setMaxLength(9);
		budget.setValue(budgetText);
		budget.setTooltip(Tooltip.create(label("budget.tip")));
		budget.setResponder(text -> {
			budgetText = text;
			budgetValid = validBudget();
			if (budgetValid) {
				draft.vramBudgetMiB = Integer.parseInt(text);
			}
			refresh();
		});
		button(Component.literal("+"), "more", right - 24, 24, 24, b -> adjustBudget(256));

		addRenderableWidget(new SettingSlider(left, top + 49, span, true));
		button(label("minimum", draft.baseResolution), "minimum.tip", left, 74, half, b -> {
			draft.baseResolution = draft.baseResolution >= 256 ? 16 : draft.baseResolution * 2;
			draft.maxResolution = Math.max(draft.maxResolution, smallestTier());
			b.setMessage(label("minimum", draft.baseResolution));
			maximum.setMessage(label("maximum", draft.maxResolution));
			refresh();
		});
		maximum = button(label("maximum", draft.maxResolution), "maximum.tip", right - half, 74, half, b -> {
			draft.maxResolution = draft.maxResolution >= 4096 ? smallestTier() : Math.max(smallestTier(), draft.maxResolution * 2);
			b.setMessage(label("maximum", draft.maxResolution));
			refresh();
		});
		addRenderableWidget(new SettingSlider(left, top + 99, half, false));
		button(statsText(), "stats.tip", right - half, 99, half, b -> {
			draft.logStats = !draft.logStats;
			b.setMessage(statsText());
			refresh();
		});

	}

	private Component filterText() {
		return label("filter", label("filter." + draft.closeUpFilter.name()));
	}

	private static int nextStep(float current, int... steps) {
		for (int step : steps) if (current < step) return step;
		return steps[0];
	}

	private void addAdvanced(int right, int half) {
		button(filterText(), "filter.tip", left, 24, span, b -> {
			var modes = SpriteStreamConfig.CloseUpFilter.values();
			draft.closeUpFilter = modes[(draft.closeUpFilter.ordinal() + 1) % modes.length];
			b.setMessage(filterText());
			refresh();
		});
		button(label("anisotropy", draft.anisotropy), "anisotropy.tip", left, 49, half, b -> {
			draft.anisotropy = nextStep(draft.anisotropy, 1, 2, 4, 8, 16);
			b.setMessage(label("anisotropy", draft.anisotropy));
			refresh();
		});
		button(label("animated", draft.animatedResolution), "animated.tip", right - half, 49, half, b -> {
			draft.animatedResolution = nextStep(draft.animatedResolution, 16, 32, 64, 128, 256, 512, 1024);
			b.setMessage(label("animated", draft.animatedResolution));
			refresh();
		});
		button(label("upload", draft.uploadMiBPerFrame), "upload.tip", left, 74, half, b -> {
			draft.uploadMiBPerFrame = nextStep(draft.uploadMiBPerFrame, 1, 4, 8, 16, 24, 32, 48, 64, 96, 128);
			b.setMessage(label("upload", draft.uploadMiBPerFrame));
			refresh();
		});
		button(label("hold", draft.evictDelaySeconds), "hold.tip", right - half, 74, half, b -> {
			draft.evictDelaySeconds = nextStep(draft.evictDelaySeconds, 0, 1, 2, 3, 5, 10, 15, 30, 60);
			b.setMessage(label("hold", draft.evictDelaySeconds));
			refresh();
		});
	}

	private void addActions(int right) {
		int third = (span - 12) / 3;
		button(label("defaults"), "defaults.tip", left, 206, third, b -> {
			SpriteStreamConfig defaults = SpriteStreamConfig.defaults();
			if (advanced) {
				draft.closeUpFilter = defaults.closeUpFilter;
				draft.anisotropy = defaults.anisotropy;
				draft.animatedResolution = defaults.animatedResolution;
				draft.uploadMiBPerFrame = defaults.uploadMiBPerFrame;
				draft.evictDelaySeconds = defaults.evictDelaySeconds;
			} else {
				draft.vramBudgetMiB = defaults.vramBudgetMiB;
				draft.baseResolution = defaults.baseResolution;
				draft.maxResolution = defaults.maxResolution;
				draft.qualityBias = defaults.qualityBias;
				draft.fadeSeconds = defaults.fadeSeconds;
				draft.logStats = defaults.logStats;
				budgetText = Integer.toString(draft.vramBudgetMiB);
				budgetValid = true;
			}
			rebuildWidgets();
		});
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
			.bounds(left + third + 6, top + 206, span - 2 * third - 12, 20).build());
		save = button(label("save"), "save.tip", right - third, 206, third, b -> {
			if (largeIncrease()) {
				minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
					if (confirmed) saveChanges();
					else minecraft.gui.setScreen(this);
				}, label("risk"), label("risk.detail"), label("save"), CommonComponents.GUI_CANCEL));
			} else {
				saveChanges();
			}
		});
	}

	private int smallestTier() {
		return Math.max(BlockGrid.CELL, draft.baseResolution * 2);
	}

	private Component statsText() {
		return label("stats", draft.logStats ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
	}

	private boolean validBudget() {
		if (!budgetText.matches("[0-9]{1,5}")) return false;
		int value = Integer.parseInt(budgetText);
		return value >= 128 && value <= 65536;
	}

	private void adjustBudget(int delta) {
		budget.setValue(Integer.toString(Math.clamp(draft.vramBudgetMiB + delta, 128, 65536)));
	}

	private boolean largeIncrease() {
		return (draft.vramBudgetMiB > 4096 && draft.vramBudgetMiB > original.vramBudgetMiB)
			|| (draft.animatedResolution > 256 && draft.animatedResolution > original.animatedResolution)
			|| (draft.baseResolution >= 128 && draft.baseResolution > original.baseResolution);
	}

	private static boolean requiresRestart(SpriteStreamConfig a, SpriteStreamConfig b) {
		return a.vramBudgetMiB != b.vramBudgetMiB || a.baseResolution != b.baseResolution || a.maxResolution != b.maxResolution
			|| a.anisotropy != b.anisotropy || a.animatedResolution != b.animatedResolution;
	}

	private void refresh() {
		if (!advanced) budget.setTextColor(budgetValid ? 0xffffffff : 0xffff8888);
		save.active = budgetValid && (requiresRestart(original, draft) || original.qualityBias != draft.qualityBias
			|| original.closeUpFilter != draft.closeUpFilter || original.uploadMiBPerFrame != draft.uploadMiBPerFrame
			|| original.evictDelaySeconds != draft.evictDelaySeconds
			|| original.fadeSeconds != draft.fadeSeconds || original.logStats != draft.logStats);
	}

	private void saveChanges() {
		try {
			SpriteStreamConfig.saveEdits(SpriteStreamConfig.path(), original, draft);
		} catch (IOException e) {
			SpriteStreamMod.LOGGER.warn("Cannot save SpriteStream settings", e);
			saveFailed = true;
			if (minecraft.gui.screen() != this) minecraft.gui.setScreen(this);
			return;
		}
		// The active pool and atlas must keep matching dimensions until the next launch.
		if (original.qualityBias != draft.qualityBias) SpriteStreamMod.config.qualityBias = draft.qualityBias;
		if (original.fadeSeconds != draft.fadeSeconds) SpriteStreamMod.config.fadeSeconds = draft.fadeSeconds;
		if (original.logStats != draft.logStats) SpriteStreamMod.config.logStats = draft.logStats;
		if (original.closeUpFilter != draft.closeUpFilter) SpriteStreamMod.config.closeUpFilter = draft.closeUpFilter;
		if (original.uploadMiBPerFrame != draft.uploadMiBPerFrame) SpriteStreamMod.config.uploadMiBPerFrame = draft.uploadMiBPerFrame;
		if (original.evictDelaySeconds != draft.evictDelaySeconds) SpriteStreamMod.config.evictDelaySeconds = draft.evictDelaySeconds;
		onClose();
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	private Component estimate(int planes) {
		if (!budgetValid) return Component.literal("—");
		long bytes = PoolLayout.estimateBytes(draft, planes, textureLimit);
		return bytes == 0 ? label("none") : Component.literal(Math.ceilDiv(bytes, 1L << 20) + " MiB");
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		int right = left + span;
		g.fill(left - 7, top - 6, right + 7, top + 232, 0xe2101820);
		g.fill(left - 7, top - 6, right + 7, top - 4, ACCENT);
		g.text(font, title, left, top + 6, ACCENT);
		if (readError != null) {
			g.centeredText(font, label("readError"), width / 2, top + 70, WARN);
			g.textWithWordWrap(font, Component.literal(readError), left, top + 90, span, 0xffffffff);
		} else {
			if (advanced) {
				g.centeredText(font, label("filter." + draft.closeUpFilter.name() + ".hint"), width / 2, top + 104, ACCENT);
			} else {
				g.text(font, label("budget"), left, top + 30, 0xffffffff);
			}
			g.fill(left, top + 125, right, top + 176, 0xff1d3039);
			g.centeredText(font, label("estimate"), width / 2, top + 131, ACCENT);
			g.centeredText(font, label("off", estimate(1)), left + span / 4, top + 145, 0xffffffff);
			g.centeredText(font, label("on", estimate(3)), right - span / 4, top + 145, 0xffffffff);
			g.centeredText(font, label("total"), width / 2, top + 159, MUTED);
			boolean pending = requiresRestart(original, SpriteStreamMod.config);
			g.centeredText(font, label(pending ? "pending" : "restart"), width / 2, top + 181, pending ? WARN : MUTED);
			String warning = saveFailed ? "writeError" : !budgetValid ? "budget.invalid" : largeIncrease() ? "large" : null;
			g.centeredText(font, label(warning == null ? "hint" : warning), width / 2, top + 193, warning == null ? MUTED : WARN);
		}
		super.extractRenderState(g);
	}

	private final class SettingSlider extends AbstractSliderButton {
		private final boolean distance;

		SettingSlider(int x, int y, int w, boolean distance) {
			super(x, y, w, 20, Component.empty(), distance ? (draft.qualityBias - 0.1) / 3.9 : draft.fadeSeconds / 5.0);
			this.distance = distance;
			setTooltip(Tooltip.create(label(distance ? "distance.tip" : "fade.tip")));
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(label(distance ? "distance" : "fade",
				String.format(Locale.ROOT, "%.2f", distance ? draft.qualityBias : draft.fadeSeconds)));
		}

		@Override
		protected void applyValue() {
			if (distance) draft.qualityBias = (2 + Math.round(value * 78)) / 20.0F;
			else draft.fadeSeconds = Math.round(value * 100) / 20.0F;
			refresh();
		}
	}
}
