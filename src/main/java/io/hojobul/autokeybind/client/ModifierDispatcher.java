package io.hojobul.autokeybind.client;

import io.hojobul.autokeybind.core.DispatchPolicy;
import io.hojobul.autokeybind.core.KeyCandidate;
import io.hojobul.autokeybind.core.KeySpec;
import io.hojobul.autokeybind.mixin.KeyMappingAccessor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Makes "Ctrl/Alt/Shift + key" real, because vanilla {@link KeyMapping} only knows a single key.
 *
 * Safety rules (see {@link DispatchPolicy}):
 * <ul>
 *   <li>In the game with <b>no screen open</b> a combination always works.</li>
 *   <li>With a screen open it works only if the player enabled "modifier keys in menus" (off by
 *       default), the screen is an inventory-like container screen, no text field has focus and a
 *       world is loaded. Chat, sign/book editors, the controls screens, the creative search box and
 *       every other keyboard-capturing screen are therefore never affected.</li>
 *   <li>Only reacts to the exact combination (e.g. Ctrl without Alt/Shift) of a mapping that is
 *       still unbound in vanilla (a manual rebind always wins).</li>
 *   <li>The key event is swallowed only when such a combination matched. Releases are never
 *       swallowed.</li>
 * </ul>
 * A press inside a menu is a one-tick click: it reaches mods that poll their mapping on client ticks.
 * Mods that look at key events inside their own screens cannot see it, because the mapping stays
 * unbound for vanilla. A click nobody consumed within a tick is discarded so it cannot fire later.
 */
public final class ModifierDispatcher {
    private ModifierDispatcher() {}

    private static final Map<KeyMapping, Long> PENDING_MENU_CLICKS = new IdentityHashMap<>();
    private static long tickCounter;

    /** @return true if the event was consumed by a modifier binding and must not reach vanilla. */
    public static boolean onKey(Minecraft mc, int action, KeyEvent event) {
        AutoKeybindState state = AutoKeybindState.get();
        if (state == null || state.modifiers().isEmpty()) return false;

        boolean release = action == 0;
        boolean press = action == 1;
        Screen screen = mc.gui.screen();
        // Releases are always processed: a key held while a screen opens must not stay "down".
        boolean allowed = release || DispatchPolicy.allowed(
                mc.level != null && mc.player != null,
                screen != null,
                state.settings().modifiersInMenus(),
                screen != null && ScreenPolicy.isContainerScreen(screen),
                screen != null && ScreenPolicy.textInputFocused(screen));
        if (!allowed) return false;

        boolean consumed = false;
        for (Map.Entry<String, KeySpec> e : state.modifiers().all().entrySet()) {
            KeySpec spec = e.getValue();
            if (McKeys.scancodeOf(spec) != event.key()) continue;

            KeyMapping mapping = KeyMapping.get(e.getKey());
            if (mapping == null || !mapping.isUnbound()) continue;

            if (release) {
                mapping.setDown(false); // never cancel releases: vanilla clears its own state
            } else if (modifiersMatch(event, spec.modifier())) {
                if (press) {
                    KeyMappingAccessor acc = (KeyMappingAccessor) mapping;
                    acc.autokeybind$setClickCount(acc.autokeybind$getClickCount() + 1);
                    if (screen != null) PENDING_MENU_CLICKS.put(mapping, tickCounter);
                }
                mapping.setDown(true);
                consumed = true;
            }
        }
        return consumed;
    }

    /** Called at the end of every client tick: drops menu clicks that no mod picked up in time. */
    public static void onEndTick() {
        tickCounter++;
        if (PENDING_MENU_CLICKS.isEmpty()) return;
        Iterator<Map.Entry<KeyMapping, Long>> it = PENDING_MENU_CLICKS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<KeyMapping, Long> pending = it.next();
            if (tickCounter - pending.getValue() >= 2) {
                ((KeyMappingAccessor) pending.getKey()).autokeybind$setClickCount(0);
                it.remove();
            }
        }
    }

    static boolean modifiersMatch(KeyEvent event, KeyCandidate.Modifier modifier) {
        boolean ctrl = event.hasControlDown();
        boolean alt = event.hasAltDown();
        boolean shift = event.hasShiftDown();
        return switch (modifier) {
            case CTRL -> ctrl && !alt && !shift;
            case ALT -> alt && !ctrl && !shift;
            case SHIFT -> shift && !ctrl && !alt;
            case NONE -> false;
        };
    }
}
