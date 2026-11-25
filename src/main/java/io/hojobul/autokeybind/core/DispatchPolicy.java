package io.hojobul.autokeybind.core;

/**
 * Decides whether a Ctrl/Alt/Shift combination may fire right now. In the game with no screen open
 * it always may. With a screen open it may only if the player turned the menu option on, the screen is
 * an inventory-like container screen (never chat, sign/book editors, controls screens or anything
 * with a focused text field), and a world is loaded.
 */
public final class DispatchPolicy {
    private DispatchPolicy() {}

    public static boolean allowed(boolean inWorld, boolean screenOpen, boolean menusEnabled,
                                  boolean containerScreen, boolean textInputFocused) {
        if (!screenOpen) return true;
        return menusEnabled && inWorld && containerScreen && !textInputFocused;
    }
}
