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
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Position and axis-direction HUD. All values come from the local player's known position and yaw. */
public final class CoordinatesModule implements ClientModule {
    private final ChoiceSetting position = new ChoiceSetting("position", "Bildschirmposition", "Unten links",
            List.of("Oben links", "Oben rechts", "Unten links", "Unten rechts"));
    private final NumberSetting offsetX = new NumberSetting("offset_x", "X-Versatz", 0, -800, 800, 2);
    private final NumberSetting offsetY = new NumberSetting("offset_y", "Y-Versatz", 0, -600, 600, 2);
    private final BooleanSetting showDecimals = new BooleanSetting("show_decimals", "Dezimalstellen anzeigen", true);
    private final BooleanSetting showChunk = new BooleanSetting("show_chunk", "Chunk-Koordinaten anzeigen", true);
    private final BooleanSetting showAxisDirection = new BooleanSetting("show_axis_direction", "X/Z-Richtung anzeigen", true);
    private final BooleanSetting showDimension = new BooleanSetting("show_dimension", "Dimension anzeigen", false);
    private final BooleanSetting background = new BooleanSetting("background", "Hintergrund", true);
    private volatile boolean active;

    @Override public String id() { return "coordinates"; }
    @Override public String name() { return "Coordinates"; }
    @Override public String description() { return "Position, Chunk und X/Z-Richtung des Spielers"; }
    @Override public List<ModuleSetting<?>> settings() {
        return List.of(position, offsetX, offsetY, showDecimals, showChunk, showAxisDirection, showDimension, background);
    }
    @Override public void onEnable(ModuleContext context) { active = true; }
    @Override public void onDisable(ModuleContext context) { active = false; }

    public static void render(GuiGraphicsExtractor graphics) {
        CoordinatesModule module = Holder.INSTANCE;
        Minecraft client = Minecraft.getInstance();
        Player player = client.player;
        if (module == null || !module.active || player == null || client.level == null) return;
        List<String> lines = new ArrayList<>();
        if (module.showDecimals.value()) {
            lines.add(String.format(Locale.ROOT, "X %.1f   Y %.1f   Z %.1f", player.getX(), player.getY(), player.getZ()));
        } else {
            lines.add(String.format(Locale.ROOT, "X %d   Y %d   Z %d", player.getBlockX(), player.getBlockY(), player.getBlockZ()));
        }
        if (module.showChunk.value()) {
            lines.add("Chunk " + player.chunkPosition().x() + " / " + player.chunkPosition().z());
        }
        if (module.showAxisDirection.value()) {
            double yaw = Math.toRadians(player.getYRot());
            double dx = -Math.sin(yaw);
            double dz = Math.cos(yaw);
            lines.add("Forward: X " + axis(dx) + "  Z " + axis(dz));
        }
        if (module.showDimension.value()) lines.add(client.level.dimension().identifier().toString());
        HudPanel.draw(graphics, "COORDINATES", lines, module.position.value(), module.offsetX.value().intValue(),
                module.offsetY.value().intValue(), module.background.value());
    }

    private static String axis(double value) { return value > 0.35 ? "+" : value < -0.35 ? "−" : "·"; }
    private static final class Holder { private static CoordinatesModule INSTANCE; }
    public CoordinatesModule() { Holder.INSTANCE = this; }
}
