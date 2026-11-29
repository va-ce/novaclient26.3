package dev.novaclient.api.settings;

/** A button-like setting that runs a local action instead of storing a value. */
public final class ActionSetting extends ModuleSetting<String> {
    private final String buttonLabel;
    private final Runnable action;

    public ActionSetting(String id, String name, String buttonLabel, Runnable action) {
        super(id, name, "action", null);
        this.buttonLabel = buttonLabel == null || buttonLabel.isBlank() ? "Ausführen" : buttonLabel;
        this.action = action == null ? () -> { } : action;
    }

    public String buttonLabel() {
        return buttonLabel;
    }

    public void runAction() {
        action.run();
    }

    @Override
    protected String normalize(String value) {
        return "action";
    }

    @Override
    public String serialize() {
        return "action";
    }

    @Override
    public void deserialize(String value) {
        // Actions are not state and therefore are never deserialized.
    }
}
