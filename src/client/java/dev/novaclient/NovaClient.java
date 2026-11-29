package dev.novaclient;

import com.mojang.blaze3d.platform.InputConstants;
import dev.novaclient.modules.BaseScoutModule;
import dev.novaclient.modules.ModuleManager;
import dev.novaclient.modules.FreecamModule;
import dev.novaclient.modules.FpsCounterModule;
import dev.novaclient.modules.CoordinatesModule;
import dev.novaclient.modules.CompassModule;
import dev.novaclient.ui.ModuleScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.logging.Logger;

public final class NovaClient implements ClientModInitializer {
    public static final String MOD_ID = "nova_client";
    public static final Logger LOGGER = Logger.getLogger("Nova Client");

    private static KeyMapping openMenuKey;
    private static KeyMapping toggleFreecamKey;
    private static KeyMapping freecamForwardKey;
    private static KeyMapping freecamBackKey;
    private static KeyMapping freecamLeftKey;
    private static KeyMapping freecamRightKey;
    private static KeyMapping freecamUpKey;
    private static KeyMapping freecamDownKey;

    @Override
    public void onInitializeClient() {
        ModuleManager.initialize();

        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "main")
        );
        openMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.nova_client.open_menu",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_RSHIFT,
                category
        ));
        toggleFreecamKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.nova_client.toggle_freecam",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_F6,
                category
        ));
        freecamForwardKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.nova_client.freecam_forward", InputConstants.Type.KEYBOARD, InputConstants.KEY_I, category));
        freecamBackKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.nova_client.freecam_back", InputConstants.Type.KEYBOARD, InputConstants.KEY_K, category));
        freecamLeftKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.nova_client.freecam_left", InputConstants.Type.KEYBOARD, InputConstants.KEY_J, category));
        freecamRightKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.nova_client.freecam_right", InputConstants.Type.KEYBOARD, InputConstants.KEY_L, category));
        freecamUpKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.nova_client.freecam_up", InputConstants.Type.KEYBOARD, InputConstants.KEY_U, category));
        freecamDownKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.nova_client.freecam_down", InputConstants.Type.KEYBOARD, InputConstants.KEY_O, category));
        FreecamModule.setMovementKeys(freecamForwardKey, freecamBackKey, freecamLeftKey,
                freecamRightKey, freecamUpKey, freecamDownKey);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenuKey.consumeClick()) {
                client.gui.setScreen(new ModuleScreen());
            }
            while (toggleFreecamKey.consumeClick()) {
                ModuleManager.toggleById("freecam");
            }
        });

        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(MOD_ID, "client_overlay"),
                NovaClient::renderHud
        );

        LOGGER.info("Nova Client initialized. Press Right Shift to open the menu.");
    }

    private static void renderHud(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        FpsCounterModule.render(graphics);
        CoordinatesModule.render(graphics);
        CompassModule.render(graphics);
        String scoutStatus = BaseScoutModule.globalHudStatus();
        String scoutNotification = BaseScoutModule.globalHudNotification();
        String freecamStatus = dev.novaclient.modules.FreecamModule.hudText();
        int hudBottom = 27 + (scoutStatus.isEmpty() ? 0 : 15) + (freecamStatus.isEmpty() ? 0 : 15);
        graphics.fill(8, 8, 250, hudBottom, 0xB9101522);
        graphics.fill(8, 8, 10, hudBottom, 0xFF61D5FF);
        graphics.text(minecraft.font, "NOVA CLIENT", 16, 13, 0xFFFFFFFF, true);
        if (!scoutStatus.isEmpty()) {
            graphics.text(minecraft.font, scoutStatus, 16, 27, 0xFF8FE3FF, false);
        }
        if (!freecamStatus.isEmpty()) {
            graphics.text(minecraft.font, freecamStatus, 16, scoutStatus.isEmpty() ? 27 : 42, 0xFFFFD98A, false);
        }
        if (!scoutNotification.isEmpty()) {
            graphics.fill(8, hudBottom + 4, 310, hudBottom + 20, 0xB9101522);
            graphics.text(minecraft.font, scoutNotification, 14, hudBottom + 9, 0xFFFFC56E, false);
        }
    }
}
