package dev.novaclient.ui;

import dev.novaclient.modules.BaseScoutModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Small paged viewer for locally stored Base Scout observations. */
public final class BaseScoutHistoryScreen extends Screen {
    private static final int PANEL_WIDTH = 520;
    private static final int PANEL_HEIGHT = 320;
    private static final int ROWS_PER_PAGE = 8;

    private final BaseScoutModule module;
    private int page;
    private int pageCount;
    private int panelX;
    private int panelY;
    private List<String> lines;

    public BaseScoutHistoryScreen(BaseScoutModule module) {
        super(Component.literal("Base Scout History"));
        this.module = module;
    }

    @Override
    protected void init() {
        lines = module.historyLines();
        pageCount = Math.max(1, (lines.size() + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE);
        page = Math.max(0, Math.min(page, pageCount - 1));
        panelX = (width - PANEL_WIDTH) / 2;
        panelY = (height - PANEL_HEIGHT) / 2;

        addRenderableWidget(Button.builder(Component.literal("Zurück"), button ->
                        minecraft.gui.setScreen(new ModuleScreen()))
                .bounds(panelX + PANEL_WIDTH - 92, panelY + 12, 74, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Historie löschen"), button -> {
                    module.clearHistory();
                    minecraft.gui.setScreen(new BaseScoutHistoryScreen(module));
                })
                .bounds(panelX + 18, panelY + PANEL_HEIGHT - 32, 132, 20).build());

        if (pageCount > 1) {
            addRenderableWidget(Button.builder(Component.literal("‹"), button -> {
                        page--;
                        minecraft.gui.setScreen(this);
                    })
                    .bounds(panelX + PANEL_WIDTH - 116, panelY + PANEL_HEIGHT - 32, 42, 20).build());
            addRenderableWidget(Button.builder(Component.literal("›"), button -> {
                        page++;
                        minecraft.gui.setScreen(this);
                    })
                    .bounds(panelX + PANEL_WIDTH - 66, panelY + PANEL_HEIGHT - 32, 42, 20).build());
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + PANEL_HEIGHT, 0xEA101725);
        graphics.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + 3, 0xFF61D5FF);
        graphics.fill(panelX + 16, panelY + 48, panelX + PANEL_WIDTH - 16, panelY + 49, 0xFF303C50);
        super.extractRenderState(graphics, mouseX, mouseY, delta);

        graphics.text(font, "BASE SCOUT HISTORY", panelX + 18, panelY + 14, 0xFFFFFFFF, true);
        graphics.text(font, "Lokale Beobachtungen: " + lines.size(), panelX + 18, panelY + 31,
                0xFF8DA4BC, false);

        if (lines.isEmpty()) {
            graphics.text(font, "Noch keine Funde gespeichert.", panelX + 22, panelY + 86,
                    0xFFB4C0D0, false);
        } else {
            int start = page * ROWS_PER_PAGE;
            int end = Math.min(lines.size(), start + ROWS_PER_PAGE);
            for (int index = start; index < end; index++) {
                int y = panelY + 63 + (index - start) * 25;
                String line = lines.get(index);
                if (line.length() > 76) line = line.substring(0, 73) + "...";
                graphics.text(font, line, panelX + 20, y, 0xFFE5EDF5, false);
            }
        }

        graphics.text(font, "Seite " + (page + 1) + "/" + pageCount,
                panelX + PANEL_WIDTH - 176, panelY + PANEL_HEIGHT - 24, 0xFF8DA4BC, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
