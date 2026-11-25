package io.hojobul.autokeybind.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A fake third-party mod for the game test: two mappings that share vanilla's inventory key (E) and
 * one unbound mapping. Like most real mods it polls {@code consumeClick()} on client ticks.
 */
public final class AgtMod implements ClientModInitializer {
    public static final Map<String, Integer> CLICKS = new LinkedHashMap<>();
    private static final String[] NAMES = {"key.agt.alpha", "key.agt.beta", "key.agt.gamma"};

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("agt", "main"));
        KeyMapping alpha = KeyMappingHelper.registerKeyMapping(new KeyMapping(NAMES[0], InputConstants.Type.KEYBOARD, InputConstants.KEY_E, category));
        KeyMapping beta = KeyMappingHelper.registerKeyMapping(new KeyMapping(NAMES[1], InputConstants.Type.KEYBOARD, InputConstants.KEY_E, category));
        KeyMapping gamma = KeyMappingHelper.registerKeyMapping(new KeyMapping(NAMES[2], InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category));

        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            for (KeyMapping m : new KeyMapping[]{alpha, beta, gamma}) {
                while (m.consumeClick()) CLICKS.merge(m.getName(), 1, Integer::sum);
            }
        });
    }

    public static int clicks(String mappingName) {
        return CLICKS.getOrDefault(mappingName, 0);
    }
}
