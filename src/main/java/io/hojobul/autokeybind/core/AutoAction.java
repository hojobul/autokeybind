package io.hojobul.autokeybind.core;

/** The automations: hold or repeat the attack / use buttons, and walk forward. */
public enum AutoAction {
    ATTACK("key.autokeybind.auto_attack", true),
    USE("key.autokeybind.auto_use", true),
    WALK("key.autokeybind.auto_walk", false);

    private final String toggleMappingId;
    private final boolean supportsClick;

    AutoAction(String toggleMappingId, boolean supportsClick) {
        this.toggleMappingId = toggleMappingId;
        this.supportsClick = supportsClick;
    }

    /** The key mapping that switches this automation on and off. */
    public String toggleMappingId() { return toggleMappingId; }

    /** Walking is always "hold forward"; attack and use can also be repeated at an interval. */
    public boolean supportsClick() { return supportsClick; }

    public enum Mode { HOLD, CLICK }
}
