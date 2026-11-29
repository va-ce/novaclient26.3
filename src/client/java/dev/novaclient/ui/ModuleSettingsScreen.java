package dev.novaclient.ui;

import dev.novaclient.api.settings.ActionSetting;
import dev.novaclient.api.settings.BooleanSetting;
import dev.novaclient.api.settings.ChoiceSetting;
import dev.novaclient.api.settings.ModuleSetting;
import dev.novaclient.api.settings.NumberSetting;
import dev.novaclient.modules.ModuleManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

public final class ModuleSettingsScreen extends Screen {
    private static final int PANEL_WIDTH = 440;
    private static final int PANEL_HEIGHT = 300;
    private static final int SETTINGS_PER_PAGE = 5;

    private final ModuleManager.ModuleEntry entry;
    private final int requestedPage;
    private int page;
    private int pageCount;
    private int panelX;
    private int panelY;
    private List<ModuleSetting<?>> settings;

    public ModuleSettingsScreen(ModuleManager.ModuleEntry entry) {
        this(entry, 0);
    }

    public ModuleSettingsScreen(ModuleManager.ModuleEntry entry, int page) {
        super(Component.literal("Module Settings"));
        this.entry = entry;
        this.requestedPage = Math.max(0, page);
    }

    @Override
    protected void init() {
        settings = entry.settings();
        pageCount = Math.max(1, (settings.size() + SETTINGS_PER_PAGE - 1) / SETTINGS_PER_PAGE);
        page = Math.min(requestedPage, pageCount - 1);
        panelX = (width - PANEL_WIDTH) / 2;
        panelY = (height - PANEL_HEIGHT) / 2;

        addRenderableWidget(Button.builder(Component.literal("Zurück"), button ->
                        minecraft.gui.setScreen(new ModuleScreen()))
                .bounds(panelX + PANEL_WIDTH - 91, panelY + 13, 73, 20).build());

        int start = page * SETTINGS_PER_PAGE;
        int end = Math.min(settings.size(), start + SETTINGS_PER_PAGE);
        for (int index = start; index < end; index++) {
            ModuleSetting<?> setting = settings.get(index);
            int rowY = panelY + 78 + (index - start) * 38;

            if (setting instanceof ActionSetting actionSetting) {
                addRenderableWidget(Button.builder(Component.literal(actionSetting.buttonLabel()), button ->
                                actionSetting.runAction())
                        .bounds(panelX + PANEL_WIDTH - 139, rowY, 121, 20).build());
            } else if (setting instanceof BooleanSetting boolSetting) {
                addRenderableWidget(Button.builder(
                                Component.literal(boolSetting.value() ? "AN" : "AUS"),
                                button -> {
                                    boolSetting.setValue(!boolSetting.value());
                                    refresh();
                                })
                        .bounds(panelX + PANEL_WIDTH - 94, rowY, 76, 20).build());
            } else if (setting instanceof NumberSetting numberSetting) {
                addRenderableWidget(Button.builder(Component.literal("−"), button -> {
                            numberSetting.increment(-1);
                            refresh();
                        }).bounds(panelX + PANEL_WIDTH - 126, rowY, 25, 20).build());
                addRenderableWidget(Button.builder(Component.literal("+"), button -> {
                            numberSetting.increment(1);
                            refresh();
                        }).bounds(panelX + PANEL_WIDTH - 43, rowY, 25, 20).build());
            } else if (setting instanceof ChoiceSetting choiceSetting) {
                addRenderableWidget(Button.builder(Component.literal(choiceSetting.value()), button -> {
                            choiceSetting.cycle();
                            refresh();
                        }).bounds(panelX + PANEL_WIDTH - 139, rowY, 121, 20).build());
            }
        }

        if (pageCount > 1) {
            addRenderableWidget(Button.builder(Component.literal("‹"), button ->
                            minecraft.gui.setScreen(new ModuleSettingsScreen(entry, page - 1)))
                    .bounds(panelX + PANEL_WIDTH - 122, panelY + PANEL_HEIGHT - 30, 42, 20)
                    .build());
            addRenderableWidget(Button.builder(Component.literal("›"), button ->
                            minecraft.gui.setScreen(new ModuleSettingsScreen(entry, page + 1)))
                    .bounds(panelX + PANEL_WIDTH - 72, panelY + PANEL_HEIGHT - 30, 42, 20)
                    .build());
        }
    }

    private void refresh() {
        ModuleManager.saveState();
        minecraft.gui.setScreen(new ModuleSettingsScreen(entry, page));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + PANEL_HEIGHT, 0xEA101725);
        graphics.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + 3, 0xFF61D5FF);
        graphics.fill(panelX + 16, panelY + 52, panelX + PANEL_WIDTH - 16, panelY + 53, 0xFF303C50);
        super.extractRenderState(graphics, mouseX, mouseY, delta);

        graphics.text(font, "MODULE SETTINGS", panelX + 18, panelY + 16, 0xFFFFFFFF, true);
        graphics.text(font, entry.module().name(), panelX + 18, panelY + 34, 0xFF8DA4BC, false);

        if (settings.isEmpty()) {
            graphics.text(font, "Dieses Modul hat keine Einstellungen.",
                    panelX + 22, panelY + 112, 0xFFB4C0D0, false);
            return;
        }

        int start = page * SETTINGS_PER_PAGE;
        int end = Math.min(settings.size(), start + SETTINGS_PER_PAGE);
        for (int index = start; index < end; index++) {
            ModuleSetting<?> setting = settings.get(index);
            int rowY = panelY + 83 + (index - start) * 38;
            graphics.text(font, setting.name(), panelX + 20, rowY, 0xFFFFFFFF, true);
            if (setting instanceof NumberSetting numberSetting) {
                String value = String.format(Locale.ROOT, "%.1f", numberSetting.value());
                graphics.text(font, value, panelX + PANEL_WIDTH - 91, rowY + 5, 0xFF61D5FF, false);
            }
        }

        graphics.text(font, "Seite " + (page + 1) + "/" + pageCount,
                panelX + 20, panelY + PANEL_HEIGHT - 22, 0xFF8DA4BC, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
