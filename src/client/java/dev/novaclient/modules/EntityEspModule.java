package dev.novaclient.modules;

import dev.novaclient.api.ClientModule;
import dev.novaclient.api.ModuleContext;
import dev.novaclient.api.settings.BooleanSetting;
import dev.novaclient.api.settings.ChoiceSetting;
import dev.novaclient.api.settings.ModuleSetting;
import dev.novaclient.api.settings.NumberSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.SimpleGizmoCollector;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobCategory;

import java.util.List;

/**
 * Local debug visualizer for entities already tracked by the client.
 * Boxes use the normal depth-tested gizmo layer; they are not forced on top of blocks.
 */
public final class EntityEspModule implements ClientModule {
    private static final List<String> COLORS = List.of("Cyan", "Rot", "Grün", "Blau", "Gelb", "Violett", "Weiß");
    private static final List<String> STYLES = List.of("Wireframe", "Gefüllt");

    private final BooleanSetting players = new BooleanSetting("players", "Spieler", true);
    private final BooleanSetting hostileMobs = new BooleanSetting("hostile_mobs", "Feindliche Mobs", true);
    private final BooleanSetting passiveMobs = new BooleanSetting("passive_mobs", "Passive Mobs", true);
    private final ChoiceSetting playerColor = new ChoiceSetting("player_color", "Spieler-Farbe", "Cyan", COLORS);
    private final ChoiceSetting hostileColor = new ChoiceSetting("hostile_color", "Feind-Farbe", "Rot", COLORS);
    private final ChoiceSetting passiveColor = new ChoiceSetting("passive_color", "Passive-Farbe", "Grün", COLORS);
    private final ChoiceSetting boxStyle = new ChoiceSetting("box_style", "Box-Stil", "Wireframe", STYLES);
    private final NumberSetting range = new NumberSetting("range", "Reichweite", 64.0, 8.0, 128.0, 8.0);
    private final NumberSetting lineWidth = new NumberSetting("line_width", "Linienbreite", 2.5, 1.0, 5.0, 0.5);

    private volatile boolean active;

    public EntityEspModule() {
        // Register once; the active guard keeps the listener idle while the module is disabled.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (active) {
                renderTrackedEntities(client);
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
        return "Debug-Boxen für lokal geladene Entities (depth-tested)";
    }

    @Override
    public List<ModuleSetting<?>> settings() {
        return List.of(
                players,
                hostileMobs,
                passiveMobs,
                playerColor,
                hostileColor,
                passiveColor,
                boxStyle,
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
        if (client.level == null || client.player == null) {
            return;
        }
        if (!players.value() && !hostileMobs.value() && !passiveMobs.value()) {
            return;
        }

        double maxDistanceSquared = range.value() * range.value();
        float width = lineWidth.value().floatValue();
        boolean filled = "Gefüllt".equals(boxStyle.value());
        SimpleGizmoCollector collector = new SimpleGizmoCollector();

        try (Gizmos.TemporaryCollection ignored = Gizmos.withCollector(collector)) {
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

                GizmoStyle style = filled
                        ? GizmoStyle.strokeAndFill(color, width, withAlpha(color, 0x32))
                        : GizmoStyle.stroke(color, width);
                Gizmos.cuboid(entity.getBoundingBox(), style);
            }
        }

        List<SimpleGizmoCollector.GizmoInstance> gizmos = collector.drainGizmos();
        if (!gizmos.isEmpty()) {
            // Adds debug gizmos from the client main thread. No always-on-top flag is applied.
            client.levelRenderer.addMainThreadGizmos(gizmos);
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
