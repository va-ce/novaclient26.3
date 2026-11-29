package dev.novaclient.api.settings;

import java.util.function.Consumer;

public final class NumberSetting extends ModuleSetting<Double> {
    private final double minimum;
    private final double maximum;
    private final double step;

    public NumberSetting(String id, String name, double defaultValue,
                         double minimum, double maximum, double step) {
        this(id, name, defaultValue, minimum, maximum, step, null);
    }

    public NumberSetting(String id, String name, double defaultValue,
                         double minimum, double maximum, double step,
                         Consumer<Double> onChanged) {
        super(id, name, defaultValue, onChanged);
        if (!Double.isFinite(minimum) || !Double.isFinite(maximum) || minimum > maximum) {
            throw new IllegalArgumentException("Invalid number range");
        }
        if (!Double.isFinite(step) || step <= 0.0) {
            throw new IllegalArgumentException("Step must be a positive finite number");
        }
        this.minimum = minimum;
        this.maximum = maximum;
        this.step = step;
        setValue(defaultValue);
    }

    public double minimum() {
        return minimum;
    }

    public double maximum() {
        return maximum;
    }

    public double step() {
        return step;
    }

    public void increment(int direction) {
        setValue(value() + step * direction);
    }

    @Override
    protected Double normalize(Double value) {
        if (!Double.isFinite(value)) {
            return defaultValue();
        }
        return Math.max(minimum, Math.min(maximum, value));
    }

    @Override
    public String serialize() {
        return Double.toString(value());
    }

    @Override
    public void deserialize(String value) {
        try {
            double parsed = Double.parseDouble(value);
            setValue(Double.isFinite(parsed) ? parsed : defaultValue());
        } catch (NumberFormatException ignored) {
            setValue(defaultValue());
        }
    }
}
