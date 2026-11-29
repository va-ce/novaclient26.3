package dev.novaclient.ui;

import dev.novaclient.modules.ModuleManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.List;

public final class ModuleScreen extends Screen {
    private static final int PANEL_WIDTH = 440;
    private static final int PANEL_HEIGHT = 300;
    private int panelX;
    private int panelY;
    private List<ModuleManager.ModuleEntry> modules;

    public ModuleScreen() {
        super(Component.literal("Nova Client"));
    }

    @Override
    protected void init() {
        modules = ModuleManager.modules();
        panelX = (width - PANEL_WIDTH) / 2;
        panelY = (height - PANEL_HEIGHT) / 2;

        addRenderableWidget(Button.builder(Component.literal("X"), button -> onClose())
                .bounds(panelX + PANEL_WIDTH - 38, panelY + 13, 24, 20).build());

        int visible = Math.min(modules.size(), 5);
        for (int index = 0; index < visible; index++) {
            ModuleManager.ModuleEntry entry = modules.get(index);
            int rowY = panelY + 78 + index * 39;

            addRenderableWidget(Button.builder(
                            Component.literal(entry.enabled() ? "AN" : "AUS"),
                            button -> {
                                ModuleManager.setEnabled(entry, !entry.enabled());
                                minecraft.gui.setScreen(new ModuleScreen());
                            })
                    .bounds(panelX + PANEL_WIDTH - 145, rowY, 55, 20).build());

            addRenderableWidget(Button.builder(Component.literal("Settings"), button ->
                            minecraft.gui.setScreen(new ModuleSettingsScreen(entry)))
                    .bounds(panelX + PANEL_WIDTH - 82, rowY, 72, 20).build());
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + PANEL_HEIGHT, 0xEA101725);
        graphics.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + 3, 0xFF61D5FF);
        graphics.fill(panelX + 16, panelY + 52, panelX + PANEL_WIDTH - 16, panelY + 53, 0xFF303C50);
        super.extractRenderState(graphics, mouseX, mouseY, delta);

        graphics.text(font, "NOVA CLIENT", panelX + 18, panelY + 16, 0xFFFFFFFF, true);
        graphics.text(font, "MODULE MANAGER", panelX + 18, panelY + 34, 0xFF8DA4BC, false);
        graphics.text(font, "MODULES", panelX + 18, panelY + 62, 0xFF61D5FF, true);

        if (modules.isEmpty()) {
            graphics.text(font, "Noch keine Module installiert.", panelX + 22, panelY + 112, 0xFFFFFFFF, false);
            graphics.text(font, "Lege kompatible .jar-Add-ons in diesen Ordner:", panelX + 22, panelY + 132, 0xFFB4C0D0, false);
            graphics.text(font, compactPath(ModuleManager.moduleDirectory()), panelX + 22, panelY + 151, 0xFF61D5FF, false);
        } else {
            int visible = Math.min(modules.size(), 5);
            for (int index = 0; index < visible; index++) {
                ModuleManager.ModuleEntry entry = modules.get(index);
                int rowY = panelY + 79 + index * 39;
                graphics.text(font, entry.module().name(), panelX + 20, rowY + 1, 0xFFFFFFFF, true);
                graphics.text(font, entry.module().description(), panelX + 20, rowY + 14, 0xFF9AAABD, false);
            }
            if (modules.size() > visible) {
                graphics.text(font, "+ " + (modules.size() - visible) + " weitere Module (UI-Limit: 5)",
                        panelX + 20, panelY + 275, 0xFF9AAABD, false);
            }
        }

        graphics.text(font, "Add-ons: " + ModuleManager.externalModuleCount(),
                panelX + 18, panelY + PANEL_HEIGHT - 19, 0xFF8DA4BC, false);
        graphics.text(font, "Right Shift: Menu", panelX + PANEL_WIDTH - 128,
                panelY + PANEL_HEIGHT - 19, 0xFF8DA4BC, false);
    }

    private static String compactPath(Path path) {
        if (path == null) return "config/nova_client/modules";
        return path.toString();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
