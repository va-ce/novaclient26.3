package dev.novaclient.api.settings;

import java.util.Objects;
import java.util.function.Consumer;

/** Base class for settings that Nova Client can display and persist. */
public abstract class ModuleSetting<T> {
    private final String id;
    private final String name;
    private final T defaultValue;
    private final Consumer<T> onChanged;
    private T value;

    protected ModuleSetting(String id, String name, T defaultValue, Consumer<T> onChanged) {
        if (id == null || !id.matches("[a-z0-9_.-]+")) {
            throw new IllegalArgumentException("Invalid setting id: " + id);
        }
        this.id = id;
        this.name = Objects.requireNonNull(name, "name");
        this.defaultValue = Objects.requireNonNull(defaultValue, "defaultValue");
        this.onChanged = onChanged == null ? ignored -> { } : onChanged;
        this.value = defaultValue;
    }

    public final String id() {
        return id;
    }

    public final String name() {
        return name;
    }

    public final T value() {
        return value;
    }

    public final T defaultValue() {
        return defaultValue;
    }

    public final void setValue(T value) {
        this.value = normalize(Objects.requireNonNull(value, "value"));
        onChanged.accept(this.value);
    }

    protected abstract T normalize(T value);

    public abstract String serialize();

    public abstract void deserialize(String value);
}
