package dev.novaclient.example;

import dev.novaclient.api.ClientModule;
import dev.novaclient.api.ModuleContext;
import dev.novaclient.api.settings.BooleanSetting;
import dev.novaclient.api.settings.NumberSetting;

import java.util.List;

/** Example external module. It demonstrates the public API without changing gameplay. */
public final class WelcomeModule implements ClientModule {
    private final BooleanSetting showWelcome = new BooleanSetting(
            "show_welcome", "Show welcome message", true
    );
    private final NumberSetting opacity = new NumberSetting(
            "opacity", "Opacity", 0.75, 0.0, 1.0, 0.05
    );

    @Override
    public String id() {
        return "welcome-demo";
    }

    @Override
    public String name() {
        return "Welcome Demo";
    }

    @Override
    public String description() {
        return "Example add-on showing how the module API works";
    }

    @Override
    public List<dev.novaclient.api.settings.ModuleSetting<?>> settings() {
        return List.of(showWelcome, opacity);
    }

    @Override
    public void onEnable(ModuleContext context) {
        context.logger().info("Welcome Demo enabled; opacity=" + opacity.value()
                + ", showWelcome=" + showWelcome.value());
    }

    @Override
    public void onDisable(ModuleContext context) {
        context.logger().info("Welcome Demo disabled");
    }
}
