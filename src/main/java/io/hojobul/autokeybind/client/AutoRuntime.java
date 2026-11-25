package io.hojobul.autokeybind.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.hojobul.autokeybind.AutoKeybind;
import io.hojobul.autokeybind.core.AutoAction;
import io.hojobul.autokeybind.core.AutoEngine;
import io.hojobul.autokeybind.core.AutoSettings;
import io.hojobul.autokeybind.mixin.KeyMappingAccessor;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Connects {@link AutoEngine} to the game: reads the toggle keys, feeds the engine a snapshot of the
 * player every tick, then holds buttons or adds clicks exactly as the engine says. The tick handler
 * runs before vanilla reads its key mappings, so a held button acts in the same tick.
 */
public final class AutoRuntime {
    public static final String STOP_MAPPING_ID = "key.autokeybind.auto_stop";

    private static AutoRuntime instance;

    public static AutoRuntime get() { return instance; }

    /** Registers the toggle keys, the tick handler and the HUD indicator. Call once at startup. */
    public static void register(AutoSettings settings, KeyMapping.Category category) {
        instance = new AutoRuntime(settings, category);
        ClientTickEvents.START_CLIENT_TICK.register(instance::onTick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(AutoKeybind.MOD_ID, "auto_status"),
                (graphics, delta) -> instance.drawHud(graphics, Minecraft.getInstance()));
    }

    private final AutoSettings settings;
    private final AutoEngine engine;
    private final Map<AutoAction, KeyMapping> toggleKeys = new EnumMap<>(AutoAction.class);
    private final KeyMapping stopKey;
    private final Map<AutoAction, Integer> clicksSent = new EnumMap<>(AutoAction.class);
    private Set<KeyMapping> heldByUs = Collections.newSetFromMap(new IdentityHashMap<>());
    private AutoEngine.StopReason lastStop;

    private AutoRuntime(AutoSettings settings, KeyMapping.Category category) {
        this.settings = settings;
        this.engine = new AutoEngine(settings);
        for (AutoAction action : AutoAction.values()) {
            toggleKeys.put(action, KeyMappingHelper.registerKeyMapping(new KeyMapping(
                    action.toggleMappingId(), InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category)));
        }
        stopKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                STOP_MAPPING_ID, InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category));
    }

    /** Mapping ids of every key this feature registers, in the order they are suggested. */
    public static List<String> mappingIds() {
        List<String> ids = new ArrayList<>();
        for (AutoAction a : AutoAction.values()) ids.add(a.toggleMappingId());
        ids.add(STOP_MAPPING_ID);
        return ids;
    }

    public boolean isEnabled(AutoAction action) { return engine.isEnabled(action); }

    public boolean anyEnabled() { return engine.anyEnabled(); }

    /** Why the automations last stopped on their own, or null. */
    public AutoEngine.StopReason lastStop() { return lastStop; }

    /** How many clicks have been sent for an action since the game started (for tests and diagnostics). */
    public int clicksSent(AutoAction action) { return clicksSent.getOrDefault(action, 0); }

    // ------------------------------------------------------------------ tick

    private void onTick(Minecraft mc) {
        AutoEngine.World world = snapshot(mc);

        for (AutoAction action : AutoAction.values()) {
            KeyMapping key = toggleKeys.get(action);
            while (key.consumeClick()) {
                AutoEngine.Toggle result = engine.toggle(action, world);
                if (result.wasRefused()) {
                    say(mc, Component.translatable("autokeybind.auto.msg.refused", reasonText(result.refused())));
                } else {
                    lastStop = null;
                    say(mc, Component.translatable(result.enabled() ? "autokeybind.auto.msg.on" : "autokeybind.auto.msg.off",
                            shortName(action)));
                }
            }
        }
        while (stopKey.consumeClick()) {
            List<AutoEngine.Stop> stopped = engine.stopAll(AutoEngine.StopReason.STOP_ALL);
            if (!stopped.isEmpty()) announceStop(mc, AutoEngine.StopReason.STOP_ALL);
        }

        AutoEngine.Tick tick = engine.tick(world);
        if (!tick.stopped().isEmpty()) {
            lastStop = tick.stopped().getFirst().reason();
            announceStop(mc, lastStop);
        }
        apply(mc, tick);
    }

    private static AutoEngine.World snapshot(Minecraft mc) {
        LocalPlayer player = mc.player;
        boolean screenOpen = mc.gui.screen() != null;
        if (mc.level == null || player == null) return new AutoEngine.World(false, screenOpen, false, 0, false, 0);
        return new AutoEngine.World(true, screenOpen, player.isAlive() && !player.isDeadOrDying(), player.getHealth(),
                player.isInLava() || player.isOnFire(), player.fallDistance);
    }

    private void apply(Minecraft mc, AutoEngine.Tick tick) {
        Set<KeyMapping> desired = Collections.newSetFromMap(new IdentityHashMap<>());
        for (AutoAction action : tick.hold()) {
            desired.add(mappingOf(mc, action));
            if (action == AutoAction.WALK && settings.sprintWhileWalking()) desired.add(mc.options.keySprint);
        }
        for (KeyMapping m : heldByUs) {
            if (!desired.contains(m)) release(m);
        }
        for (KeyMapping m : desired) m.setDown(true);
        heldByUs = desired;

        for (AutoAction action : tick.click()) {
            KeyMappingAccessor accessor = (KeyMappingAccessor) mappingOf(mc, action);
            accessor.autokeybind$setClickCount(accessor.autokeybind$getClickCount() + 1);
            clicksSent.merge(action, 1, Integer::sum);
        }
    }

    /**
     * Gives a mapping back to the player. A keyboard key the player is really holding stays down.
     * Vanilla's {@code KeyMapping.setAll()} cannot be used here: it skips mouse buttons, and attack
     * and use are mouse buttons by default, so they would stay "down" after the automation ends.
     * A mouse button held by hand at that moment counts as released until it is pressed again.
     */
    private static void release(KeyMapping mapping) {
        boolean physicallyDown = false;
        try {
            InputConstants.Key key = InputConstants.getKey(mapping.saveString());
            if (key.getType() == InputConstants.Type.KEYBOARD && !mapping.isUnbound()) {
                physicallyDown = InputConstants.isKeyDown(key.getValue());
            }
        } catch (IllegalArgumentException ignored) {
            // unknown key name: treat as not held
        }
        mapping.setDown(physicallyDown);
    }

    private static KeyMapping mappingOf(Minecraft mc, AutoAction action) {
        return switch (action) {
            case ATTACK -> mc.options.keyAttack;
            case USE -> mc.options.keyUse;
            case WALK -> mc.options.keyUp;
        };
    }

    // ------------------------------------------------------------------ messages and HUD

    private void announceStop(Minecraft mc, AutoEngine.StopReason reason) {
        say(mc, Component.translatable("autokeybind.auto.msg.stopped", reasonText(reason)));
    }

    private static void say(Minecraft mc, Component message) {
        if (mc.player != null) mc.player.sendOverlayMessage(message);
    }

    static Component reasonText(AutoEngine.StopReason reason) {
        return Component.translatable("autokeybind.auto.reason." + reason.name().toLowerCase(Locale.ROOT));
    }

    static Component shortName(AutoAction action) {
        return Component.translatable("autokeybind.auto.short." + action.name().toLowerCase(Locale.ROOT));
    }

    private void drawHud(net.minecraft.client.gui.GuiGraphicsExtractor graphics, Minecraft mc) {
        if (!settings.showHud() || !engine.anyEnabled()) return;
        List<String> parts = new ArrayList<>();
        for (AutoAction action : AutoAction.values()) {
            if (!engine.isEnabled(action)) continue;
            String name = shortName(action).getString();
            if (action.supportsClick() && settings.mode(action) == AutoAction.Mode.CLICK) {
                parts.add(Component.translatable("autokeybind.auto.hud.click", name, settings.intervalTicks(action)).getString());
            } else if (action.supportsClick()) {
                parts.add(Component.translatable("autokeybind.auto.hud.hold", name).getString());
            } else {
                parts.add(name);
            }
        }
        String text = Component.translatable("autokeybind.auto.hud", String.join(", ", parts)).getString();
        int x = (mc.getWindow().getGuiScaledWidth() - mc.font.width(text)) / 2;
        graphics.text(mc.font, text, x, 3, 0xFFFFAA00);
    }
}
