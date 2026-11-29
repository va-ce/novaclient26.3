package dev.novaclient.modules;

import dev.novaclient.api.ClientModule;
import dev.novaclient.api.ModuleContext;
import dev.novaclient.api.settings.BooleanSetting;
import dev.novaclient.api.settings.ChoiceSetting;
import dev.novaclient.api.settings.ModuleSetting;
import dev.novaclient.api.settings.NumberSetting;
import dev.novaclient.modules.hud.HudPanel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;
import java.util.Locale;

/** Compass HUD based on local player yaw (0 degrees faces south in Minecraft). */
public final class CompassModule implements ClientModule {
    private static final String[] DIRECTIONS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
    private final ChoiceSetting position = new ChoiceSetting("position", "Bildschirmposition", "Unten rechts",
            List.of("Oben links", "Oben rechts", "Unten links", "Unten rechts"));
    private final NumberSetting offsetX = new NumberSetting("offset_x", "X-Versatz", 0, -800, 800, 2);
    private final NumberSetting offsetY = new NumberSetting("offset_y", "Y-Versatz", 0, -600, 600, 2);
    private final BooleanSetting showDegrees = new BooleanSetting("show_degrees", "Gradzahl anzeigen", true);
    private final BooleanSetting showAxis = new BooleanSetting("show_axis", "Achsenrichtung anzeigen", true);
    private final BooleanSetting background = new BooleanSetting("background", "Hintergrund", true);
    private volatile boolean active;

    @Override public String id() { return "compass"; }
    @Override public String name() { return "Compass"; }
    @Override public String description() { return "Kompassrichtung und Blickwinkel"; }
    @Override public List<ModuleSetting<?>> settings() { return List.of(position, offsetX, offsetY, showDegrees, showAxis, background); }
    @Override public void onEnable(ModuleContext context) { active = true; }
    @Override public void onDisable(ModuleContext context) { active = false; }

    public static void render(GuiGraphicsExtractor graphics) {
        CompassModule module = Holder.INSTANCE;
        Minecraft client = Minecraft.getInstance();
        if (module == null || !module.active || client.player == null) return;
        float yaw = client.player.getYRot();
        double normalized = ((yaw % 360.0) + 360.0) % 360.0;
        int index = ((int) Math.floor((normalized + 22.5) / 45.0)) & 7;
        String heading = DIRECTIONS[index];
        String line = heading;
        if (module.showDegrees.value()) line += String.format(Locale.ROOT, "  %.0f°", normalized);
        if (module.showAxis.value()) {
            double radians = Math.toRadians(yaw);
            line += String.format(Locale.ROOT, "  X%s Z%s", axis(-Math.sin(radians)), axis(Math.cos(radians)));
        }
        HudPanel.draw(graphics, "COMPASS", List.of(line), module.position.value(), module.offsetX.value().intValue(),
                module.offsetY.value().intValue(), module.background.value());
    }

    private static String axis(double value) { return value > 0.35 ? "+" : value < -0.35 ? "−" : "·"; }
    private static final class Holder { private static CompassModule INSTANCE; }
    public CompassModule() { Holder.INSTANCE = this; }
}
