package io.hojobul.autokeybind;

import io.hojobul.autokeybind.client.AutoKeybindState;
import io.hojobul.autokeybind.client.AutoRuntime;
import io.hojobul.autokeybind.client.ModifierDispatcher;
import io.hojobul.autokeybind.ui.AutoKeybindScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.platform.InputConstants;

/**
 * Client-only entry point. Two ways to open the GUI: a small "AutoKeybind" button on Minecraft's
 * Controls / Key Binds screens, and a dedicated key mapping (unbound by default).
 */
public final class AutoKeybindClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        AutoKeybindState.init(FabricLoader.getInstance().getConfigDir());

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(AutoKeybind.MOD_ID, "main"));
        KeyMapping openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.autokeybind.open", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category));
        AutoRuntime.register(AutoKeybindState.get().auto(), category);

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            ModifierDispatcher.onEndTick();
            while (openKey.consumeClick()) {
                if (mc.gui.screen() == null) mc.gui.setScreen(new AutoKeybindScreen(null));
            }
        });

        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (screen instanceof ControlsScreen || screen instanceof KeyBindsScreen) {
                Screen current = screen;
                Screens.getWidgets(screen).add(Button.builder(Component.translatable("autokeybind.title"),
                        b -> mc.gui.setScreen(new AutoKeybindScreen(current))).bounds(6, 6, 100, 20).build());
            }
        });

        AutoKeybind.LOG.info("AutoKeybind loaded.");
    }
}
