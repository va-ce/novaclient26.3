package dev.novaclient.api.settings;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** A persisted setting whose value is selected from a fixed list of options. */
public final class ChoiceSetting extends ModuleSetting<String> {
    private final List<String> options;

    public ChoiceSetting(String id, String name, String defaultValue, List<String> options) {
        this(id, name, defaultValue, options, null);
    }

    public ChoiceSetting(String id, String name, String defaultValue,
                         List<String> options, Consumer<String> onChanged) {
        super(id, name, defaultValue, onChanged);
        this.options = List.copyOf(Objects.requireNonNull(options, "options"));
        if (this.options.isEmpty() || !this.options.contains(defaultValue)) {
            throw new IllegalArgumentException("The default value must be one of the available options");
        }
    }

    public List<String> options() {
        return options;
    }

    public void cycle() {
        int currentIndex = options.indexOf(value());
        setValue(options.get((currentIndex + 1) % options.size()));
    }

    @Override
    protected String normalize(String value) {
        return options.contains(value) ? value : defaultValue();
    }

    @Override
    public String serialize() {
        return value();
    }

    @Override
    public void deserialize(String value) {
        setValue(value);
    }
}
