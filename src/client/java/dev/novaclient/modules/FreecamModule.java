package dev.novaclient.modules;

import dev.novaclient.api.ClientModule;
import dev.novaclient.api.ModuleContext;
import dev.novaclient.api.settings.ActionSetting;
import dev.novaclient.api.settings.BooleanSetting;
import dev.novaclient.api.settings.ModuleSetting;
import dev.novaclient.api.settings.NumberSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;

/**
 * Local, client-only debug camera. The player remains stationary while the camera entity
 * uses the normal configurable WASD / jump / sneak bindings. No movement packets are sent.
 */
public final class FreecamModule implements ClientModule {
    private static volatile FreecamModule instance;

    private final NumberSetting horizontalSpeed = new NumberSetting(
            "horizontal_speed", "Horizontale Geschwindigkeit", 0.65, 0.10, 3.0, 0.05);
    private final NumberSetting verticalSpeed = new NumberSetting(
            "vertical_speed", "Vertikale Geschwindigkeit", 0.55, 0.10, 3.0, 0.05);
    private final BooleanSetting showPosition = new BooleanSetting(
            "show_position", "Kameraposition im HUD", true);
    private final ActionSetting keybindHelp = new ActionSetting(
            "keybind_help", "Umschalten: F6", "Tastenbelegung", this::showKeybindHelp);

    private volatile boolean active;
    private NovaFreecamCamera camera;
    private LocalPlayer controlledPlayer;
    private ClientInput originalPlayerInput;
    private ClientInput dummyPlayerInput;
    private volatile String hudText = "";

    public FreecamModule() {
        instance = this;
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    @Override public String id() { return "freecam"; }
    @Override public String name() { return "Freecam"; }
    @Override public String description() {
        return "Lokale Debug-Kamera mit normalen, frei belegbaren Minecraft-Bewegungstasten";
    }

    @Override
    public List<ModuleSetting<?>> settings() {
        return List.of(keybindHelp, horizontalSpeed, verticalSpeed, showPosition);
    }

    @Override
    public void onEnable(ModuleContext context) {
        active = true;
        attachCamera(Minecraft.getInstance());
    }

    @Override
    public void onDisable(ModuleContext context) {
        active = false;
        detachCamera(Minecraft.getInstance());
        hudText = "";
    }

    /** Called by EntityTurnMixin so mouse-look rotates the detached camera instead of the player. */
    public static boolean redirectMouseTurn(double xDelta, double yDelta) {
        FreecamModule current = instance;
        if (current == null || !current.active || current.camera == null) return false;
        current.camera.turn(xDelta, yDelta);
        return true;
    }

    public static String hudText() {
        FreecamModule current = instance;
        return current != null && current.active ? current.hudText : "";
    }

    private void tick(Minecraft client) {
        if (!active) return;

        if (client.player == null || client.level == null) {
            detachCamera(client);
            hudText = "";
            return;
        }

        if (camera == null || controlledPlayer != client.player || camera.level() != client.level) {
            detachCamera(client);
            attachCamera(client);
        }
        if (camera == null) return;

        // Keep the real LocalPlayer detached from the movement keys. Some vanilla client
        // paths refresh its input reference while a screen/world transition is in progress.
        if (controlledPlayer != null && dummyPlayerInput != null
                && controlledPlayer.input != dummyPlayerInput) {
            controlledPlayer.input = dummyPlayerInput;
        }

        camera.setMovementSpeeds(horizontalSpeed.value(), verticalSpeed.value());
        if (client.getCameraEntity() != camera) client.setCameraEntity(camera);

        if (showPosition.value()) {
            hudText = String.format(Locale.ROOT, "FREECAM %.1f / %.1f / %.1f",
                    camera.getX(), camera.getY(), camera.getZ());
        } else {
            hudText = "FREECAM";
        }
    }

    private void attachCamera(Minecraft client) {
        if (!active || client.player == null || client.level == null) return;

        controlledPlayer = client.player;
        originalPlayerInput = controlledPlayer.input;
        dummyPlayerInput = new ClientInput();
        // Do not let WASD / jump / sneak move the real player while the detached camera uses
        // the same controls independently through its own KeyboardInput instance.
        dummyPlayerInput.keyPresses = new Input(false, false, false, false, false, false, false);
        controlledPlayer.input = dummyPlayerInput;

        NovaFreecamCamera newCamera = new NovaFreecamCamera(client.level, client.options,
                () -> active && client.gui.screen() == null);
        newCamera.copyPosition(controlledPlayer);
        newCamera.setMovementSpeeds(horizontalSpeed.value(), verticalSpeed.value());
        newCamera.spawn();
        camera = newCamera;
        client.setCameraEntity(newCamera);
    }

    private void detachCamera(Minecraft client) {
        NovaFreecamCamera oldCamera = camera;
        LocalPlayer oldPlayer = controlledPlayer;

        if (oldCamera != null) {
            if (client.getCameraEntity() == oldCamera && oldPlayer != null) {
                client.setCameraEntity(oldPlayer);
            }
            oldCamera.despawn();
        }

        if (oldPlayer != null && originalPlayerInput != null) {
            oldPlayer.input = originalPlayerInput;
        }

        camera = null;
        controlledPlayer = null;
        originalPlayerInput = null;
        dummyPlayerInput = null;
    }

    private void showKeybindHelp() {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            client.player.sendOverlayMessage(Component.literal(
                    "Freecam umschalten: F6 (Standard). Taste ändern unter Optionen > Steuerung > Tastenbelegung > Nova Client > Freecam umschalten. "
                            + "Bewegung: normale Vorwärts/Rückwärts/Links/Rechts-, Springen- und Schleichen-Tasten. Sprint: schneller fliegen."));
        }
    }
}
