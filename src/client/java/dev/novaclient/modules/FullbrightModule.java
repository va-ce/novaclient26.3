package dev.novaclient.modules;

import dev.novaclient.api.ClientModule;
import dev.novaclient.api.ModuleContext;
import dev.novaclient.api.settings.ModuleSetting;
import dev.novaclient.api.settings.NumberSetting;

import java.util.List;

/** Fullbright toggle backed by the Minecraft 26.3 lightmap render-state brightness. */
public final class FullbrightModule implements ClientModule {
    private static volatile boolean active;
    private static volatile float brightness = 1.0F;
    private static volatile boolean restoreVanillaBrightness;

    private final NumberSetting strength = new NumberSetting(
            "strength", "Helligkeit (%)", 100.0, 1.0, 100.0, 5.0,
            value -> brightness = value.floatValue() / 100.0F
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
        return "Lokale volle Helligkeit über die Lightmap";
    }

    @Override
    public List<ModuleSetting<?>> settings() {
        return List.of(strength);
    }

    @Override
    public void onEnable(ModuleContext context) {
        restoreVanillaBrightness = false;
        active = true;
    }

    @Override
    public void onDisable(ModuleContext context) {
        active = false;
        restoreVanillaBrightness = true;
    }

    public static boolean isActive() {
        return active;
    }

    public static float brightness() {
        return brightness;
    }

    /** Called once by the lightmap mixin after the module has just been disabled. */
    public static boolean consumeRestoreVanillaBrightness() {
        if (!restoreVanillaBrightness) return false;
        restoreVanillaBrightness = false;
        return true;
    }
}
