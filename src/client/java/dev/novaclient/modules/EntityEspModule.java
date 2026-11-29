package dev.novaclient.modules;

import dev.novaclient.api.ClientModule;
import dev.novaclient.api.ModuleContext;
import dev.novaclient.api.settings.BooleanSetting;
import dev.novaclient.api.settings.ChoiceSetting;
import dev.novaclient.api.settings.ModuleSetting;
import dev.novaclient.api.settings.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobCategory;

import java.util.List;

/**
 * Client-side debug visualizer for entities already tracked by the client.
 * It emits gizmos during the per-frame extraction pass so the boxes are refreshed
 * for every rendered frame instead of once per 20 Hz client tick.
 */
public final class EntityEspModule implements ClientModule {
    private static final List<String> COLORS = List.of("Cyan", "Rot", "Grün", "Blau", "Gelb", "Violett", "Weiß");
    private static final List<String> STYLES = List.of("Wireframe", "Gefüllt");

    private final BooleanSetting players = new BooleanSetting("players", "Spieler", true);
    private final BooleanSetting hostileMobs = new BooleanSetting("hostile_mobs", "Feindliche Mobs", true);
    private final BooleanSetting passiveMobs = new BooleanSetting("passive_mobs", "Passive Mobs", true);
    // New id intentionally resets the old v0.2.0 Wireframe default for existing installs.
    private final ChoiceSetting boxStyle = new ChoiceSetting("box_render_style", "Darstellung", "Gefüllt", STYLES);
    private final BooleanSetting throughWalls = new BooleanSetting(
            "through_walls", "Durch Wände (nur mit Erlaubnis)", true
    );
    private final ChoiceSetting playerColor = new ChoiceSetting("player_color", "Spieler-Farbe", "Cyan", COLORS);
    private final ChoiceSetting hostileColor = new ChoiceSetting("hostile_color", "Feind-Farbe", "Rot", COLORS);
    private final ChoiceSetting passiveColor = new ChoiceSetting("passive_color", "Passive-Farbe", "Grün", COLORS);
    private final NumberSetting range = new NumberSetting("range", "Reichweite", 64.0, 8.0, 128.0, 8.0);
    private final NumberSetting lineWidth = new NumberSetting("line_width", "Linienbreite", 2.5, 1.0, 5.0, 0.5);

    private volatile boolean active;

    public EntityEspModule() {
        // END_EXTRACTION runs inside Minecraft's per-frame GizmoCollector scope.
        // Adding a gizmo here means it is collected for every rendered frame,
        // avoiding the one-frame-per-tick flicker from manually enqueueing a list.
        LevelExtractionEvents.END_EXTRACTION.register(context -> {
            if (active) {
                renderTrackedEntities(Minecraft.getInstance());
            }
        });
    }

    @Override
    public String id() {
        return "entity_esp";
    }

    @Override
    public String name() {
        return "Entity ESP";
    }

    @Override
    public String description() {
        return "Entity-Debugboxen für Singleplayer oder freigegebene Testwelten";
    }

    @Override
    public List<ModuleSetting<?>> settings() {
        // Keep the most-used render options on the first settings page.
        return List.of(
                players,
                hostileMobs,
                passiveMobs,
                boxStyle,
                throughWalls,
                playerColor,
                hostileColor,
                passiveColor,
                range,
                lineWidth
        );
    }

    @Override
    public void onEnable(ModuleContext context) {
        active = true;
    }

    @Override
    public void onDisable(ModuleContext context) {
        active = false;
    }

    private void renderTrackedEntities(Minecraft client) {
        if (client.level == null || client.player == null || client.gui.screen() != null) {
            return;
        }
        if (!players.value() && !hostileMobs.value() && !passiveMobs.value()) {
            return;
        }

        double maxDistanceSquared = range.value() * range.value();
        float width = lineWidth.value().floatValue();
        boolean filled = "Gefüllt".equals(boxStyle.value());

        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity == client.player || entity.isRemoved()) {
                continue;
            }
            if (entity.distanceToSqr(client.player) > maxDistanceSquared) {
                continue;
            }

            int color = colorFor(entity);
            if (color == 0) {
                continue;
            }

            // Use an intentionally visible fill alpha; the previous 0x32 fill
            // was very faint and could look like wireframe-only rendering.
            GizmoStyle style = filled
                    ? GizmoStyle.strokeAndFill(color, width, withAlpha(color, 0x88))
                    : GizmoStyle.stroke(color, width);

            GizmoProperties properties = Gizmos.cuboid(entity.getBoundingBox(), style);
            if (throughWalls.value()) {
                // This is the engine's explicit always-on-top debug-gizmo mode.
                // Use only in single-player or on servers that have authorized it.
                properties.setAlwaysOnTop();
            }
        }
    }

    private int colorFor(Entity entity) {
        if (entity instanceof AbstractClientPlayer) {
            return players.value() ? colorValue(playerColor.value()) : 0;
        }

        MobCategory category = entity.getType().getCategory();
        if (category == MobCategory.MONSTER) {
            return hostileMobs.value() ? colorValue(hostileColor.value()) : 0;
        }
        if (category != MobCategory.MISC && category.isFriendly()) {
            return passiveMobs.value() ? colorValue(passiveColor.value()) : 0;
        }
        return 0;
    }

    private static int colorValue(String name) {
        return switch (name) {
            case "Rot" -> 0xFFFF5555;
            case "Grün" -> 0xFF55FF75;
            case "Blau" -> 0xFF5599FF;
            case "Gelb" -> 0xFFFFCC44;
            case "Violett" -> 0xFFCC77FF;
            case "Weiß" -> 0xFFFFFFFF;
            case "Cyan" -> 0xFF39D5FF;
            default -> 0xFF39D5FF;
        };
    }

    private static int withAlpha(int argb, int alpha) {
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }
}
