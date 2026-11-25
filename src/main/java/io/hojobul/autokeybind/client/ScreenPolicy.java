package io.hojobul.autokeybind.client;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;

/** Minecraft-side facts that {@link io.hojobul.autokeybind.core.DispatchPolicy} needs about a screen. */
final class ScreenPolicy {
    private ScreenPolicy() {}

    /** Inventory-like screens only. The creative inventory is excluded because its search box takes typing. */
    static boolean isContainerScreen(Screen screen) {
        return screen instanceof AbstractContainerScreen<?> && !(screen instanceof CreativeModeInventoryScreen);
    }

    /** True if keyboard focus currently sits in a text field (anvil name box, search box, ...). */
    static boolean textInputFocused(Screen screen) {
        GuiEventListener focus = screen.getFocused();
        while (focus != null) {
            if (focus instanceof EditBox || focus instanceof MultiLineEditBox) return true;
            focus = focus instanceof ContainerEventHandler container ? container.getFocused() : null;
        }
        return false;
    }
}
