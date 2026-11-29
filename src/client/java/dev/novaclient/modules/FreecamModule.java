package dev.novaclient.modules;

import dev.novaclient.api.ClientModule;
import dev.novaclient.api.ModuleContext;
import dev.novaclient.api.settings.BooleanSetting;
import dev.novaclient.api.settings.ModuleSetting;
import dev.novaclient.api.settings.NumberSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * A local camera for singleplayer and explicitly authorized debug sessions.
 * It does not move the player, send movement packets, force-load chunks, or bypass server rules.
 */
public final class FreecamModule implements ClientModule {
    private static volatile FreecamModule instance;
    private static volatile KeyMapping forwardKey;
    private static volatile KeyMapping backKey;
    private static volatile KeyMapping leftKey;
    private static volatile KeyMapping rightKey;
    private static volatile KeyMapping upKey;
    private static volatile KeyMapping downKey;
    private final NumberSetting horizontalSpeed = new NumberSetting("horizontal_speed", "Horizontale Geschwindigkeit", 0.65, 0.10, 3.0, 0.05);
    private final NumberSetting verticalSpeed = new NumberSetting("vertical_speed", "Vertikale Geschwindigkeit", 0.55, 0.10, 3.0, 0.05);
    private final NumberSetting maxDistance = new NumberSetting("max_distance", "Maximale Distanz zum Spieler", 32.0, 8.0, 64.0, 4.0);
    private final BooleanSetting showPosition = new BooleanSetting("show_position", "Kameraposition im HUD", true);

    private volatile boolean active;
    private ArmorStand camera;
    private volatile String hudText = "";

    public FreecamModule() {
        instance = this;
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    @Override public String id() { return "freecam"; }
    @Override public String name() { return "Freecam"; }
    @Override public String description() { return "Lokale Debug-Kamera innerhalb bereits geladener Weltbereiche"; }
    @Override public List<ModuleSetting<?>> settings() {
        return List.of(horizontalSpeed, verticalSpeed, maxDistance, showPosition);
    }

    @Override
    public void onEnable(ModuleContext context) {
        active = true;
        attachCamera(Minecraft.getInstance());
    }

    @Override
    public void onDisable(ModuleContext context) {
        active = false;
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && client.getCameraEntity() != client.player) {
            client.setCameraEntity(client.player);
        }
        camera = null;
        hudText = "";
    }

    public static void setMovementKeys(KeyMapping forward, KeyMapping back, KeyMapping left,
                                       KeyMapping right, KeyMapping up, KeyMapping down) {
        forwardKey = forward;
        backKey = back;
        leftKey = left;
        rightKey = right;
        upKey = up;
        downKey = down;
    }

    private void tick(Minecraft client) {
        if (!active) return;
        if (client.player == null || client.level == null) {
            camera = null;
            hudText = "";
            return;
        }

        if (camera == null || camera.level() != client.level) attachCamera(client);
        if (camera == null) return;
        if (client.getCameraEntity() != camera) client.setCameraEntity(camera);

        // Keep the camera orientation coupled to the normal mouse-look input. The player itself
        // remains at its server-controlled position; only this local camera proxy is translated.
        camera.setYRot(client.player.getYRot());
        camera.setXRot(client.player.getXRot());

        float yaw = (float) Math.toRadians(camera.getYRot());
        // Separate, rebindable keys prevent camera navigation from also moving the actual player.
        // Defaults are I/K (forward/back), J/L (strafe), U/O (up/down).
        boolean acceptInput = client.gui.screen() == null;
        double forward = acceptInput && isDown(forwardKey) ? 1.0 : 0.0;
        forward -= acceptInput && isDown(backKey) ? 1.0 : 0.0;
        double strafe = acceptInput && isDown(rightKey) ? 1.0 : 0.0;
        strafe -= acceptInput && isDown(leftKey) ? 1.0 : 0.0;
        double vertical = acceptInput && isDown(upKey) ? 1.0 : 0.0;
        vertical -= acceptInput && isDown(downKey) ? 1.0 : 0.0;

        double dx = (-Math.sin(yaw) * forward + Math.cos(yaw) * strafe) * horizontalSpeed.value();
        double dz = (Math.cos(yaw) * forward + Math.sin(yaw) * strafe) * horizontalSpeed.value();
        double dy = vertical * verticalSpeed.value();
        Vec3 movement = new Vec3(dx, dy, dz);
        if (movement.lengthSqr() > 1.0) movement = movement.normalize();

        Vec3 origin = client.player.position().add(0.0, client.player.getEyeHeight() - camera.getEyeHeight(), 0.0);
        Vec3 proposed = camera.position().add(movement);
        Vec3 relative = proposed.subtract(origin);
        double allowedDistance = maxDistance.value();
        if (relative.lengthSqr() > allowedDistance * allowedDistance) {
            proposed = origin.add(relative.normalize().scale(allowedDistance));
        }
        camera.setPos(proposed);
        if (showPosition.value()) {
            hudText = String.format(java.util.Locale.ROOT, "FREECAM %.1f / %.1f / %.1f",
                    proposed.x, proposed.y, proposed.z);
        } else {
            hudText = "FREECAM";
        }
    }

    private static boolean isDown(KeyMapping mapping) {
        return mapping != null && mapping.isDown();
    }

    private void attachCamera(Minecraft client) {
        if (client.player == null || client.level == null) return;
        double cameraBaseY = client.player.getY();
        ArmorStand proxy = new ArmorStand(client.level, client.player.getX(), cameraBaseY, client.player.getZ());
        cameraBaseY += client.player.getEyeHeight() - proxy.getEyeHeight();
        proxy.setPos(client.player.getX(), cameraBaseY, client.player.getZ());
        proxy.setInvisible(true);
        proxy.setNoGravity(true);
        proxy.setPermanentlyInvulnerable(true);
        proxy.setSilent(true);
        proxy.setYRot(client.player.getYRot());
        proxy.setXRot(client.player.getXRot());
        camera = proxy;
        client.setCameraEntity(proxy);
    }

    public static String hudText() {
        FreecamModule current = instance;
        return current != null && current.active ? current.hudText : "";
    }
}
