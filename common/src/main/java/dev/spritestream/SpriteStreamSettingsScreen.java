package dev.spritestream;

import java.io.IOException;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

/** Shared by Mod Menu and NeoForge. Only Save can modify the file or the active settings. */
public final class SpriteStreamSettingsScreen extends Screen {
	// Match OptionsList's wide row and paired 150-pixel options.
	private static final int ROW = 310;
	private static final int HALF = 150;
	private static final int WHITE = 0xffffffff;
	private static final int GRAY = 0xffaaaaaa;
	private static final int YELLOW = 0xffffff55;
	private static final int RED = 0xffff5555;
	private final @Nullable Screen parent;
	private final int textureLimit;
	private SpriteStreamConfig original;
	private SpriteStreamConfig draft;
	private String budgetText;
	private boolean budgetValid = true;
	private @Nullable String readError;
	private boolean saveFailed;
	private boolean advanced;
	private @Nullable PackCompatibility checkedPack;
	private boolean checkedShaders;
	private PackCompatibility.@Nullable Warning packWarning;
	private Component textureEstimate = Component.empty();
	private HeaderAndFooterLayout layout;
	private int left, top;
	private EditBox budget;
	private Button maximum;
	private Button mesh;
	private MeshShader.Format checkedFormat;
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

	private static MutableComponent label(String key, Object... args) {
		return Component.translatable("spritestream." + key, args);
	}

	private static Component option(String key, Object value) {
		return CommonComponents.optionNameValue(label(key), value instanceof Component c ? c : Component.literal(value.toString()));
	}

	private Button button(Component text, String tip, int x, int y, int w, Button.OnPress click) {
		return addRenderableWidget(Button.builder(text, click).bounds(x, top + y, w, 20)
			.tooltip(Tooltip.create(label(tip))).build());
	}

	@Override
	protected void init() {
		layout = new HeaderAndFooterLayout(this, 30, 46);
		layout.addTitleHeader(advanced ? label("advanced.title") : title, font);
		left = (width - ROW) / 2;
		top = layout.getHeaderHeight() + Math.clamp((layout.getContentHeight() - 156) / 2, 4, 16);
		if (readError != null) {
			layout.addToFooter(Button.builder(CommonComponents.GUI_BACK, b -> onClose()).width(200).build());
		} else {
			if (advanced) addAdvanced();
			else addStreaming();
			button(label(advanced ? "back" : "advanced"), "pages.tip", width / 2 - 100, 100, 200, b -> {
				advanced = !advanced;
				rebuildWidgets();
			});
			addActions();
			refresh();
		}
		layout.arrangeElements();
		layout.visitWidgets(this::addRenderableWidget);
	}

	private void addStreaming() {
		int right = left + ROW;
		button(Component.literal("-"), "less", right - HALF, 0, 20, b -> adjustBudget(-256));
		budget = addRenderableWidget(new EditBox(font, right - 125, top, 100, 20, label("budget")));
		budget.setCentered(true);
		budget.setMaxLength(9);
		budget.setValue(budgetText);
		budget.setResponder(text -> {
			budgetText = text;
			budgetValid = validBudget();
			if (budgetValid) {
				draft.vramBudgetMiB = Integer.parseInt(text);
			}
			refresh();
		});
		button(Component.literal("+"), "more", right - 20, 0, 20, b -> adjustBudget(256));

		addRenderableWidget(new SettingSlider(left, top + 25, ROW, true));
		button(option("minimum", draft.baseResolution + "×"), "minimum.tip", left, 50, HALF, b -> {
			draft.baseResolution = draft.baseResolution >= 256 ? 16 : draft.baseResolution * 2;
			draft.maxResolution = Math.max(draft.maxResolution, smallestTier());
			b.setMessage(option("minimum", draft.baseResolution + "×"));
			maximum.setMessage(option("maximum", draft.maxResolution + "×"));
			refresh();
		});
		maximum = button(option("maximum", draft.maxResolution + "×"), "maximum.tip", right - HALF, 50, HALF, b -> {
			draft.maxResolution = draft.maxResolution >= 4096 ? smallestTier() : Math.max(smallestTier(), draft.maxResolution * 2);
			b.setMessage(option("maximum", draft.maxResolution + "×"));
			refresh();
		});
		addRenderableWidget(new SettingSlider(left, top + 75, HALF, false));
		button(statsText(), "stats.tip", right - HALF, 75, HALF, b -> {
			draft.logStats = !draft.logStats;
			b.setMessage(statsText());
			refresh();
		});

	}

	private Component filterText() {
		return option("filter", label("filter." + draft.closeUpFilter.name()));
	}

	private static int nextStep(float current, int... steps) {
		for (int step : steps) if (current < step) return step;
		return steps[0];
	}

	private Component meshText() {
		return option("mesh", label("mesh." + draft.meshMode.name()));
	}

	private void addAdvanced() {
		int second = left + ROW - HALF;
		button(filterText(), "filter.tip", left, 0, HALF, b -> {
			var modes = SpriteStreamConfig.CloseUpFilter.values();
			draft.closeUpFilter = modes[(draft.closeUpFilter.ordinal() + 1) % modes.length];
			b.setMessage(filterText());
			refresh();
		});
		mesh = button(meshText(), "mesh.tip", second, 0, HALF, b -> {
			var modes = SpriteStreamConfig.MeshMode.values();
			draft.meshMode = modes[(draft.meshMode.ordinal() + 1) % modes.length];
			b.setMessage(meshText());
			refresh();
		});
		button(option("anisotropy", draft.anisotropy + "×"), "anisotropy.tip", left, 25, HALF, b -> {
			draft.anisotropy = nextStep(draft.anisotropy, 1, 2, 4, 8, 16);
			b.setMessage(option("anisotropy", draft.anisotropy + "×"));
			refresh();
		});
		button(option("animated", draft.animatedResolution + "×"), "animated.tip", second, 25, HALF, b -> {
			draft.animatedResolution = nextStep(draft.animatedResolution, 16, 32, 64, 128, 256, 512, 1024);
			b.setMessage(option("animated", draft.animatedResolution + "×"));
			refresh();
		});
		button(option("upload", draft.uploadMiBPerFrame + " MiB"), "upload.tip", left, 50, HALF, b -> {
			draft.uploadMiBPerFrame = nextStep(draft.uploadMiBPerFrame, 1, 4, 8, 16, 24, 32, 48, 64, 96, 128);
			b.setMessage(option("upload", draft.uploadMiBPerFrame + " MiB"));
			refresh();
		});
		button(option("hold", draft.evictDelaySeconds + " s"), "hold.tip", second, 50, HALF, b -> {
			draft.evictDelaySeconds = nextStep(draft.evictDelaySeconds, 0, 1, 2, 3, 5, 10, 15, 30, 60);
			b.setMessage(option("hold", draft.evictDelaySeconds + " s"));
			refresh();
		});
	}

	private void addActions() {
		LinearLayout actions = layout.addToFooter(LinearLayout.horizontal().spacing(5), s -> s.paddingTop(14));
		actions.addChild(Button.builder(label("defaults"), b -> {
			SpriteStreamConfig defaults = SpriteStreamConfig.defaults();
			if (advanced) {
				draft.meshMode = defaults.meshMode;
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
		}).width(100).tooltip(Tooltip.create(label("defaults.tip"))).build());
		actions.addChild(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).width(100).build());
		save = actions.addChild(Button.builder(label("save"), b -> requestSave()).width(100).build());
	}

	private static MutableComponent packAdvice(PackCompatibility.Warning warning) {
		MutableComponent advice = label(warning.shaders() ? "pack.shaders" : "pack.plain",
			warning.resolution(), warning.capacity());
		advice.append(" ").append(label("pack.detail"));
		return advice.append(" ").append(warning.suggestedMiB() == 0
			? label("pack.device") : label("pack.suggest", warning.suggestedMiB()));
	}

	private void requestSave() {
		refresh();
		boolean confirmPack = packWarning != null && (original.vramBudgetMiB != draft.vramBudgetMiB
			|| original.maxResolution != draft.maxResolution || original.baseResolution != draft.baseResolution);
		boolean risk = largeIncrease();
		if (!confirmPack && !risk) {
			saveChanges();
			return;
		}
		MutableComponent message = confirmPack ? packAdvice(packWarning) : label("risk.detail");
		if (confirmPack && risk) message.append("\n\n").append(label("risk.detail"));
		minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
			if (confirmed) saveChanges();
			else minecraft.gui.setScreen(this);
		}, label(risk ? "risk" : "pack.title"), message,
			label(confirmPack ? "pack.anyway" : "save"), confirmPack ? label("pack.adjust") : CommonComponents.GUI_CANCEL));
	}

	private int smallestTier() {
		return Math.max(BlockGrid.CELL, draft.baseResolution * 2);
	}

	private Component statsText() {
		return option("stats", draft.logStats ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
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
		return a.meshMode != b.meshMode || a.vramBudgetMiB != b.vramBudgetMiB || a.baseResolution != b.baseResolution || a.maxResolution != b.maxResolution
			|| a.anisotropy != b.anisotropy || a.animatedResolution != b.animatedResolution;
	}

	private Component textureEstimate() {
		if (!budgetValid || checkedPack == null) return label("pack.unavailable");
		if (packWarning != null) {
			String key = switch (packWarning.capacity()) {
				case 0 -> "pack.noFit";
				case 1 -> "pack.one";
				default -> "pack.low";
			};
			return label(key, packWarning.resolution(), packWarning.capacity(), label(checkedShaders ? "on" : "off"));
		}
		var estimate = checkedPack.estimate(draft, checkedShaders, textureLimit);
		if (estimate == null) return label("pack.base");
		return label(estimate.textures() == 1 ? "pack.single" : "pack.estimate",
			estimate.textures(), estimate.resolution(), label(checkedShaders ? "on" : "off"));
	}

	private void refresh() {
		checkedPack = StreamManager.activePack();
		checkedShaders = SpriteStreamMod.isIrisPackActive();
		checkedFormat = MeshShader.selectedFormat();
		packWarning = budgetValid && checkedPack != null ? checkedPack.assess(draft, checkedShaders, textureLimit) : null;
		textureEstimate = textureEstimate();
		MutableComponent saveTip = label("save.tip");
		if (packWarning != null) saveTip.append("\n\n").append(packAdvice(packWarning));
		save.setTooltip(Tooltip.create(saveTip));
		if (advanced) {
			var tip = label("mesh.tip");
			if (checkedShaders && SpriteStreamMod.config.meshMode != SpriteStreamConfig.MeshMode.OFF) {
				tip.append("\n\n").append(label(checkedFormat == MeshShader.Format.IRIS ? "mesh.iris" : "mesh.fallback"));
			}
			mesh.setTooltip(Tooltip.create(tip));
		} else {
			budget.setTextColor(!budgetValid ? RED : packWarning != null ? YELLOW : WHITE);
			budget.setTooltip(Tooltip.create(packWarning == null ? label("budget.tip") : packAdvice(packWarning)));
		}
		save.active = budgetValid && (requiresRestart(original, draft) || original.qualityBias != draft.qualityBias
			|| original.closeUpFilter != draft.closeUpFilter || original.uploadMiBPerFrame != draft.uploadMiBPerFrame
			|| original.evictDelaySeconds != draft.evictDelaySeconds
			|| original.fadeSeconds != draft.fadeSeconds || original.logStats != draft.logStats);
	}

	@Override
	public void tick() {
		super.tick();
		if (readError == null && (StreamManager.activePack() != checkedPack || SpriteStreamMod.isIrisPackActive() != checkedShaders
				|| checkedFormat != MeshShader.selectedFormat())) {
			refresh();
		}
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
		extractMenuBackgroundTexture(g, minecraft.level == null ? MENU_LIST_BACKGROUND : INWORLD_MENU_LIST_BACKGROUND,
			0, layout.getHeaderHeight(), 0, 0, width, layout.getContentHeight());
		extractListSeparators(g, layout, 2);
		if (readError != null) {
			g.centeredText(font, label("readError"), width / 2, top + 45, RED);
			g.textWithWordWrap(font, Component.literal(readError), left, top + 65, ROW, WHITE);
		} else {
			if (advanced) {
				g.centeredText(font, label("filter." + draft.closeUpFilter.name() + ".hint"), width / 2, top + 80, GRAY);
			} else {
				g.centeredText(font, label("budget"), left + HALF / 2, top + 6, WHITE);
			}
			int infoY = top + 126 + Math.clamp((layout.getContentHeight() - 164) / 3, 0, 12);
			g.centeredText(font, label("estimate.only"), width / 2, infoY, WHITE);
			g.centeredText(font, option("off", estimate(1)), width / 2 - 80, infoY + 12, WHITE);
			g.centeredText(font, option("on", estimate(3)), width / 2 + 80, infoY + 12, WHITE);
			int estimateColor = packWarning == null ? WHITE : packWarning.capacity() == 0 ? RED : YELLOW;
			g.centeredText(font, textureEstimate, width / 2, infoY + 24, estimateColor);
			boolean pending = requiresRestart(original, SpriteStreamMod.config);
			String warning = saveFailed ? "writeError" : !budgetValid ? "budget.invalid" : largeIncrease() ? "large" : null;
			String status = warning != null ? warning : pending ? "pending" : "restart";
			int color = saveFailed || !budgetValid ? RED : warning != null || pending ? YELLOW : GRAY;
			g.centeredText(font, label(status), width / 2, height - layout.getFooterHeight() + 6, color);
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
			setMessage(option(distance ? "distance" : "fade",
				String.format(Locale.ROOT, distance ? "%.2f×" : "%.2f s", distance ? draft.qualityBias : draft.fadeSeconds)));
		}

		@Override
		protected void applyValue() {
			if (distance) draft.qualityBias = (2 + Math.round(value * 78)) / 20.0F;
			else draft.fadeSeconds = Math.round(value * 100) / 20.0F;
			refresh();
		}
	}
}
