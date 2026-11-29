package dev.novaclient;

import com.mojang.blaze3d.platform.InputConstants;
import dev.novaclient.modules.BaseScoutModule;
import dev.novaclient.modules.ModuleManager;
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

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenuKey.consumeClick()) {
                client.gui.setScreen(new ModuleScreen());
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
        String scoutStatus = BaseScoutModule.globalHudStatus();
        String scoutNotification = BaseScoutModule.globalHudNotification();
        int hudBottom = scoutStatus.isEmpty() ? 27 : 42;
        graphics.fill(8, 8, 250, hudBottom, 0xB9101522);
        graphics.fill(8, 8, 10, hudBottom, 0xFF61D5FF);
        graphics.text(minecraft.font, "NOVA CLIENT", 16, 13, 0xFFFFFFFF, true);
        if (!scoutStatus.isEmpty()) {
            graphics.text(minecraft.font, scoutStatus, 16, 27, 0xFF8FE3FF, false);
        }
        if (!scoutNotification.isEmpty()) {
            graphics.fill(8, hudBottom + 4, 310, hudBottom + 20, 0xB9101522);
            graphics.text(minecraft.font, scoutNotification, 14, hudBottom + 9, 0xFFFFC56E, false);
        }
    }
}
