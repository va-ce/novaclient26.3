package dev.novaclient.ui;

import dev.novaclient.modules.ModuleManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.List;

/** Compact two-column module dashboard; mouse wheel pages through add-ons if needed. */
public final class ModuleScreen extends Screen {
    private static final int PANEL_WIDTH = 600;
    private static final int PANEL_HEIGHT = 430;
    private static final int PAGE_SIZE = 8;
    private final int requestedFirst;
    private int first;
    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;
    private List<ModuleManager.ModuleEntry> modules;

    public ModuleScreen() { this(0); }
    public ModuleScreen(int first) {
        super(Component.literal("Nova Client"));
        requestedFirst = Math.max(0, first);
    }

    @Override
    protected void init() {
        modules = ModuleManager.modules();
        panelWidth = Math.min(PANEL_WIDTH, Math.max(280, width - 16));
        panelHeight = Math.min(PANEL_HEIGHT, Math.max(300, height - 16));
        panelX = (width - panelWidth) / 2;
        panelY = (height - panelHeight) / 2;
        first = Math.min(requestedFirst, Math.max(0, modules.size() - PAGE_SIZE));

        addRenderableWidget(Button.builder(Component.literal("×"), button -> onClose())
                .bounds(panelX + panelWidth - 38, panelY + 13, 24, 20).build());

        int cardWidth = (panelWidth - 48) / 2;
        int visible = Math.min(PAGE_SIZE, Math.max(0, modules.size() - first));
        for (int local = 0; local < visible; local++) {
            int index = first + local;
            ModuleManager.ModuleEntry entry = modules.get(index);
            int col = local % 2;
            int row = local / 2;
            int cardX = panelX + 16 + col * (cardWidth + 16);
            int cardY = panelY + 76 + row * 78;
            addRenderableWidget(Button.builder(Component.literal(entry.enabled() ? "AN" : "AUS"), button -> {
                        ModuleManager.setEnabled(entry, !entry.enabled());
                        minecraft.gui.setScreen(new ModuleScreen(first));
                    })
                    .bounds(cardX + cardWidth - 132, cardY + 42, 52, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Settings"), button ->
                            minecraft.gui.setScreen(new ModuleSettingsScreen(entry)))
                    .bounds(cardX + cardWidth - 74, cardY + 42, 68, 20).build());
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        rounded(graphics, panelX, panelY, panelWidth, panelHeight, 0xF40C1727);
        graphics.fill(panelX + 2, panelY, panelX + panelWidth - 2, panelY + 3, 0xFF40D9D0);
        graphics.fill(panelX + 17, panelY + 57, panelX + panelWidth - 17, panelY + 58, 0xFF234456);
        int cardWidth = (panelWidth - 48) / 2;
        int visible = Math.min(PAGE_SIZE, Math.max(0, modules.size() - first));
        for (int local = 0; local < visible; local++) {
            int col = local % 2;
            int row = local / 2;
            int cardX = panelX + 16 + col * (cardWidth + 16);
            int cardY = panelY + 76 + row * 78;
            rounded(graphics, cardX, cardY, cardWidth, 70, 0xDD17283B);
            graphics.fill(cardX + 2, cardY + 4, cardX + 4, cardY + 66, 0xFF40D9D0);
            ModuleManager.ModuleEntry entry = modules.get(first + local);
            graphics.text(font, entry.module().name(), cardX + 12, cardY + 9, 0xFFF0FAFF, true);
            String description = entry.module().description();
            if (description.length() > 39) description = description.substring(0, 36) + "…";
            graphics.text(font, description, cardX + 12, cardY + 25, 0xFF9AB7C7, false);
            graphics.text(font, entry.external() ? "ADD-ON" : "NOVA MODULE",
                    cardX + 12, cardY + 48, entry.external() ? 0xFFFFCF78 : 0xFF54CFC8, false);
        }
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.text(font, "NOVA CLIENT", panelX + 18, panelY + 14, 0xFFFFFFFF, true);
        graphics.text(font, "MODULE DASHBOARD  •  CYAN / TURQUOISE THEME", panelX + 18, panelY + 34, 0xFF9AB8C8, false);
        graphics.text(font, "Module " + (modules.isEmpty() ? 0 : first + 1) + "–" + Math.min(modules.size(), first + PAGE_SIZE)
                        + " / " + modules.size() + "   •   Mausrad für weitere Add-ons",
                panelX + 18, panelY + panelHeight - 22, 0xFF9AB8C8, false);
        graphics.text(font, "Add-ons: " + ModuleManager.externalModuleCount(), panelX + panelWidth - 104,
                panelY + panelHeight - 22, 0xFF53D2CA, false);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX < panelX || mouseX > panelX + panelWidth || mouseY < panelY || mouseY > panelY + panelHeight) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        int next = Math.max(0, Math.min(Math.max(0, modules.size() - PAGE_SIZE), first + (scrollY < 0 ? 2 : -2)));
        if (next != first) minecraft.gui.setScreen(new ModuleScreen(next));
        return true;
    }

    static void rounded(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        graphics.fill(x + 3, y, x + width - 3, y + height, color);
        graphics.fill(x, y + 3, x + width, y + height - 3, color);
    }

    private static String compactPath(Path path) { return path == null ? "config/nova_client/modules" : path.toString(); }
    @Override public boolean isPauseScreen() { return false; }
}
