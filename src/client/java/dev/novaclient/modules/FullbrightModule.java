package dev.novaclient.modules;

import dev.novaclient.api.ClientModule;
import dev.novaclient.api.ModuleContext;
import dev.novaclient.api.settings.ModuleSetting;
import dev.novaclient.api.settings.NumberSetting;

import java.util.List;

/** Fullbright by feeding the vanilla night-vision lightmap path, not the gamma option. */
public final class FullbrightModule implements ClientModule {
    private static volatile boolean active;
    private static volatile float intensity = 1.0F;

    private final NumberSetting strength = new NumberSetting(
            "strength", "Night-Vision-Stärke (%)", 100.0, 25.0, 100.0, 5.0,
            value -> intensity = value.floatValue() / 100.0F
    );

    @Override
    public String id() {
        return "fullbright";
    }

    @Override
    public String name() {
        return "Fullbright";
    }

    @Override
    public String description() {
        return "Lokaler Night-Vision-Look über die native Lightmap";
    }

    @Override
    public List<ModuleSetting<?>> settings() {
        return List.of(strength);
    }

    @Override
    public void onEnable(ModuleContext context) {
        active = true;
    }

    @Override
    public void onDisable(ModuleContext context) {
        active = false;
    }

    public static boolean isActive() {
        return active;
    }

    public static float intensity() {
        return intensity;
    }
}
