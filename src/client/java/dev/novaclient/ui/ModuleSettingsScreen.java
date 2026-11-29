package dev.novaclient.ui;

import dev.novaclient.api.settings.BooleanSetting;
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
    private final ModuleManager.ModuleEntry entry;
    private int panelX;
    private int panelY;
    private List<ModuleSetting<?>> settings;

    public ModuleSettingsScreen(ModuleManager.ModuleEntry entry) {
        super(Component.literal("Module Settings"));
        this.entry = entry;
    }

    @Override
    protected void init() {
        settings = entry.settings();
        panelX = (width - PANEL_WIDTH) / 2;
        panelY = (height - PANEL_HEIGHT) / 2;

        addRenderableWidget(Button.builder(Component.literal("Zurück"), button ->
                        minecraft.gui.setScreen(new ModuleScreen()))
                .bounds(panelX + PANEL_WIDTH - 91, panelY + 13, 73, 20).build());

        int visible = Math.min(settings.size(), 5);
        for (int index = 0; index < visible; index++) {
            ModuleSetting<?> setting = settings.get(index);
            int rowY = panelY + 83 + index * 38;

            if (setting instanceof BooleanSetting boolSetting) {
                addRenderableWidget(Button.builder(
                                Component.literal(boolSetting.value() ? "AN" : "AUS"),
                                button -> {
                                    boolSetting.setValue(!boolSetting.value());
                                    ModuleManager.saveState();
                                    minecraft.gui.setScreen(new ModuleSettingsScreen(entry));
                                })
                        .bounds(panelX + PANEL_WIDTH - 91, rowY, 73, 20).build());
            } else if (setting instanceof NumberSetting numberSetting) {
                addRenderableWidget(Button.builder(Component.literal("-"), button -> {
                            numberSetting.increment(-1);
                            ModuleManager.saveState();
                            minecraft.gui.setScreen(new ModuleSettingsScreen(entry));
                        }).bounds(panelX + PANEL_WIDTH - 91, rowY, 22, 20).build());
                addRenderableWidget(Button.builder(Component.literal("+"), button -> {
                            numberSetting.increment(1);
                            ModuleManager.saveState();
                            minecraft.gui.setScreen(new ModuleSettingsScreen(entry));
                        }).bounds(panelX + PANEL_WIDTH - 43, rowY, 25, 20).build());
            }
        }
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

        int visible = Math.min(settings.size(), 5);
        for (int index = 0; index < visible; index++) {
            ModuleSetting<?> setting = settings.get(index);
            int rowY = panelY + 87 + index * 38;
            graphics.text(font, setting.name(), panelX + 20, rowY, 0xFFFFFFFF, true);
            if (setting instanceof NumberSetting numberSetting) {
                String value = String.format(Locale.ROOT, "%.2f", numberSetting.value());
                graphics.text(font, value, panelX + PANEL_WIDTH - 62, rowY + 5, 0xFF61D5FF, false);
            }
        }

        if (settings.size() > visible) {
            graphics.text(font, "+ " + (settings.size() - visible) + " weitere Einstellungen (UI-Limit: 5)",
                    panelX + 20, panelY + 275, 0xFF9AAABD, false);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
