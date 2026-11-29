package dev.novaclient.api.settings;

import java.util.function.Consumer;

public final class BooleanSetting extends ModuleSetting<Boolean> {
    public BooleanSetting(String id, String name, boolean defaultValue) {
        this(id, name, defaultValue, null);
    }

    public BooleanSetting(String id, String name, boolean defaultValue, Consumer<Boolean> onChanged) {
        super(id, name, defaultValue, onChanged);
    }

    @Override
    protected Boolean normalize(Boolean value) {
        return value;
    }

    @Override
    public String serialize() {
        return Boolean.toString(value());
    }

    @Override
    public void deserialize(String value) {
        setValue(Boolean.parseBoolean(value));
    }
}
