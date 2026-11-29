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

/** Small FPS HUD card with configurable anchoring and offsets. */
public final class FpsCounterModule implements ClientModule {
    private final ChoiceSetting position = new ChoiceSetting("position", "Bildschirmposition", "Oben links",
            List.of("Oben links", "Oben rechts", "Unten links", "Unten rechts"));
    private final NumberSetting offsetX = new NumberSetting("offset_x", "X-Versatz", 0, -800, 800, 2);
    private final NumberSetting offsetY = new NumberSetting("offset_y", "Y-Versatz", 38, -600, 600, 2);
    private final BooleanSetting background = new BooleanSetting("background", "Hintergrund", true);
    private final BooleanSetting showLabel = new BooleanSetting("show_label", "FPS-Label anzeigen", true);
    private volatile boolean active;

    @Override public String id() { return "fps_counter"; }
    @Override public String name() { return "FPS Counter"; }
    @Override public String description() { return "FPS-Anzeige mit frei wählbarer Bildschirmposition"; }
    @Override public List<ModuleSetting<?>> settings() { return List.of(position, offsetX, offsetY, background, showLabel); }
    @Override public void onEnable(ModuleContext context) { active = true; }
    @Override public void onDisable(ModuleContext context) { active = false; }

    public static void render(GuiGraphicsExtractor graphics) {
        FpsCounterModule module = Holder.INSTANCE;
        if (module == null || !module.active) return;
        Minecraft client = Minecraft.getInstance();
        String value = module.showLabel.value() ? "FPS  " + client.getFps() : Integer.toString(client.getFps());
        HudPanel.draw(graphics, "PERFORMANCE", List.of(value), module.position.value(),
                module.offsetX.value().intValue(), module.offsetY.value().intValue(), module.background.value());
    }

    private static final class Holder { private static FpsCounterModule INSTANCE; }
    public FpsCounterModule() { Holder.INSTANCE = this; }
}
