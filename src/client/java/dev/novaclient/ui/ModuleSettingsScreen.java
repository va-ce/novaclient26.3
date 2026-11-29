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

/** One scrollable settings surface, replacing the old multi-page settings navigation. */
public final class ModuleSettingsScreen extends Screen {
    private static final int PANEL_WIDTH = 570;
    private static final int PANEL_HEIGHT = 420;
    private static final int ROW_HEIGHT = 37;
    private static final int VISIBLE_ROWS = 8;

    private final ModuleManager.ModuleEntry entry;
    private final int requestedFirst;
    private int first;
    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;
    private List<ModuleSetting<?>> settings;

    public ModuleSettingsScreen(ModuleManager.ModuleEntry entry) { this(entry, 0); }
    public ModuleSettingsScreen(ModuleManager.ModuleEntry entry, int first) {
        super(Component.literal("Nova Module Settings"));
        this.entry = entry;
        this.requestedFirst = Math.max(0, first);
    }

    @Override
    protected void init() {
        settings = entry.settings();
        panelWidth = Math.min(PANEL_WIDTH, Math.max(300, width - 16));
        panelHeight = Math.min(PANEL_HEIGHT, Math.max(310, height - 16));
        panelX = (width - panelWidth) / 2;
        panelY = (height - panelHeight) / 2;
        first = Math.min(requestedFirst, Math.max(0, settings.size() - VISIBLE_ROWS));

        addRenderableWidget(Button.builder(Component.literal("Zurück"), button -> minecraft.gui.setScreen(new ModuleScreen()))
                .bounds(panelX + panelWidth - 94, panelY + 13, 76, 20).build());

        int end = Math.min(settings.size(), first + VISIBLE_ROWS);
        for (int index = first; index < end; index++) {
            ModuleSetting<?> setting = settings.get(index);
            int rowY = panelY + 76 + (index - first) * ROW_HEIGHT;
            if (setting instanceof ActionSetting actionSetting) {
                addRenderableWidget(Button.builder(Component.literal(actionSetting.buttonLabel()), button -> actionSetting.runAction())
                        .bounds(panelX + panelWidth - 154, rowY, 136, 21).build());
            } else if (setting instanceof BooleanSetting boolSetting) {
                addRenderableWidget(Button.builder(Component.literal(boolSetting.value() ? "AN" : "AUS"), button -> {
                            boolSetting.setValue(!boolSetting.value()); refresh();
                        }).bounds(panelX + panelWidth - 94, rowY, 76, 21).build());
            } else if (setting instanceof NumberSetting numberSetting) {
                addRenderableWidget(Button.builder(Component.literal("−"), button -> {
                            numberSetting.increment(-1); refresh();
                        }).bounds(panelX + panelWidth - 130, rowY, 25, 21).build());
                addRenderableWidget(Button.builder(Component.literal("+"), button -> {
                            numberSetting.increment(1); refresh();
                        }).bounds(panelX + panelWidth - 43, rowY, 25, 21).build());
            } else if (setting instanceof ChoiceSetting choiceSetting) {
                addRenderableWidget(Button.builder(Component.literal(choiceSetting.value()), button -> {
                            choiceSetting.cycle(); refresh();
                        }).bounds(panelX + panelWidth - 154, rowY, 136, 21).build());
            }
        }
    }

    private void refresh() {
        ModuleManager.saveState();
        minecraft.gui.setScreen(new ModuleSettingsScreen(entry, first));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX < panelX || mouseX > panelX + panelWidth || mouseY < panelY || mouseY > panelY + panelHeight) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        int next = Math.max(0, Math.min(Math.max(0, settings.size() - VISIBLE_ROWS), first + (scrollY < 0 ? 1 : -1)));
        if (next != first) minecraft.gui.setScreen(new ModuleSettingsScreen(entry, next));
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        ModuleScreen.rounded(graphics, panelX, panelY, panelWidth, panelHeight, 0xF40C1727);
        graphics.fill(panelX + 2, panelY, panelX + panelWidth - 2, panelY + 3, 0xFF40D9D0);
        graphics.fill(panelX + 16, panelY + 56, panelX + panelWidth - 16, panelY + 57, 0xFF234456);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.text(font, "MODULE SETTINGS", panelX + 18, panelY + 14, 0xFFFFFFFF, true);
        graphics.text(font, entry.module().name(), panelX + 18, panelY + 34, 0xFF9AB8C8, false);

        if (settings.isEmpty()) {
            graphics.text(font, "Dieses Modul hat keine Einstellungen.", panelX + 22, panelY + 112, 0xFFF0FAFF, false);
            return;
        }
        int end = Math.min(settings.size(), first + VISIBLE_ROWS);
        for (int index = first; index < end; index++) {
            ModuleSetting<?> setting = settings.get(index);
            int rowY = panelY + 81 + (index - first) * ROW_HEIGHT;
            graphics.text(font, setting.name(), panelX + 20, rowY, 0xFFEAF7FC, true);
            if (setting instanceof NumberSetting numberSetting) {
                graphics.text(font, String.format(Locale.ROOT, "%.1f", numberSetting.value()),
                        panelX + panelWidth - 94, rowY + 5, 0xFF55D8D1, false);
            }
            graphics.fill(panelX + 17, rowY + 26, panelX + panelWidth - 17, rowY + 27, 0x442C6573);
        }
        graphics.text(font, "Einstellungen " + (first + 1) + "–" + end + " / " + settings.size()
                        + "   •   Mausrad zum Scrollen",
                panelX + 18, panelY + panelHeight - 22, 0xFF9AB8C8, false);
    }

    @Override public boolean isPauseScreen() { return false; }
}
