package dev.novaclient.api;

import dev.novaclient.api.settings.ModuleSetting;

import java.util.List;

/**
 * Public entry point implemented by third-party Nova Client add-ons.
 * Add-ons must be client-only and provide this interface through Java ServiceLoader.
 */
public interface ClientModule {
    /** Stable id, e.g. "example-hud". Use lowercase letters, digits, '-' and '_'. */
    String id();

    /** Human-readable module name shown in the overlay. */
    String name();

    /** Short description shown in the overlay. */
    String description();

    /** Settings shown by the built-in settings screen. */
    default List<ModuleSetting<?>> settings() {
        return List.of();
    }

    /** Called when the user turns this module on. */
    default void onEnable(ModuleContext context) throws Exception {
    }

    /** Called when the user turns this module off. */
    default void onDisable(ModuleContext context) throws Exception {
    }
}
