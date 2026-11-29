package dev.novaclient.modules.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/** Small rounded, anchored HUD card shared by Nova's HUD modules. */
public final class HudPanel {
    private static final int BACKGROUND = 0xD9101B2B;
    private static final int ACCENT = 0xFF42D8D0;
    private static final int TEXT = 0xFFF1FAFF;
    private static final int MUTED = 0xFF9AB8C8;

    private HudPanel() { }

    public static void draw(GuiGraphicsExtractor graphics, String title, List<String> lines,
                            String position, int offsetX, int offsetY, boolean background) {
        if (lines == null || lines.isEmpty()) return;
        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;
        int contentWidth = font.width(title);
        for (String line : lines) contentWidth = Math.max(contentWidth, font.width(line));
        int width = Math.min(graphics.guiWidth() - 12, Math.max(76, contentWidth + 22));
        int height = 12 + lines.size() * 11 + 6;
        boolean right = position != null && position.endsWith("rechts");
        boolean bottom = position != null && position.startsWith("Unten");
        int x = right ? graphics.guiWidth() - width - 8 : 8;
        int y = bottom ? graphics.guiHeight() - height - 8 : 8;
        x = Math.max(4, Math.min(graphics.guiWidth() - width - 4, x + offsetX));
        y = Math.max(4, Math.min(graphics.guiHeight() - height - 4, y + offsetY));

        if (background) {
            // Pixel-rounded card corners; avoids a texture dependency and works on every GUI scale.
            graphics.fill(x + 2, y, x + width - 2, y + height, BACKGROUND);
            graphics.fill(x, y + 2, x + width, y + height - 2, BACKGROUND);
            graphics.fill(x + 2, y + 2, x + 5, y + height - 2, ACCENT);
        } else {
            graphics.fill(x + 2, y, x + width - 2, y + 2, ACCENT);
        }
        graphics.text(font, title, x + 10, y + 5, ACCENT, true);
        int lineY = y + 18;
        for (String line : lines) {
            graphics.text(font, line, x + 10, lineY, TEXT, true);
            lineY += 11;
        }
    }

    public static int textColor() { return TEXT; }
    public static int mutedColor() { return MUTED; }
}
