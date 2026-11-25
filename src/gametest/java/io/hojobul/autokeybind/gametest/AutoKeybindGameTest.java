package io.hojobul.autokeybind.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import io.hojobul.autokeybind.client.AutoKeybindState;
import io.hojobul.autokeybind.client.AutoRuntime;
import io.hojobul.autokeybind.core.AutoAction;
import io.hojobul.autokeybind.core.AutoEngine;
import io.hojobul.autokeybind.core.AutoSettings;
import io.hojobul.autokeybind.core.KeyCandidate;
import io.hojobul.autokeybind.core.KeySpec;
import io.hojobul.autokeybind.core.PreviewRow;
import io.hojobul.autokeybind.mixin.KeyMappingAccessor;
import io.hojobul.autokeybind.ui.AutoActionsScreen;
import io.hojobul.autokeybind.ui.AutoKeybindScreen;
import io.hojobul.autokeybind.ui.MappingSelectScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.sdl.SDLKeyboard;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;

/**
 * Drives the real GUI in a real client: opens screens, presses buttons, takes screenshots, and
 * presses real key combinations through the keyboard handler to prove the mixin path works.
 */
public final class AutoKeybindGameTest implements FabricClientGameTest {
    private static final String ALPHA = "key.agt.alpha";
    private static final String BETA = "key.agt.beta";
    private static final String GAMMA = "key.agt.gamma";

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            ctx.waitTicks(20);
            AutoKeybindState state = AutoKeybindState.get();
            check(state.selection().isEmpty(), "nothing is selected by default");

            // 1. The button on the vanilla controls screen
            ctx.setScreen(() -> new ControlsScreen(null, Minecraft.getInstance().options));
            ctx.waitTicks(5);
            ctx.takeScreenshot("01-controls-button");
            ctx.clickScreenButton("autokeybind.title");
            ctx.waitTicks(5);
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof AutoKeybindScreen), "controls button opens AutoKeybind");
            ctx.takeScreenshot("02-main-empty");

            // 2. Conflict overview: E is used by vanilla inventory + Alpha + Beta
            ctx.clickScreenButton("autokeybind.button.conflicts");
            ctx.waitTicks(3);
            ctx.takeScreenshot("03-conflicts");
            ctx.clickScreenButton("autokeybind.conflicts.select_all");
            ctx.waitTicks(2);
            check(state.selection().selectedMappingIds().equals(Set.of(ALPHA, BETA)),
                    "conflict screen selects the conflicting mod mappings only: " + state.selection().selectedMappingIds());
            check(ctx.computeOnClient(mc -> io.hojobul.autokeybind.core.ConflictAnalyzer.find(state.scan())).stream().noneMatch(g -> g.mappings().stream()
                            .allMatch(m -> m.owner().kind() == io.hojobul.autokeybind.core.Attribution.Kind.VANILLA)),
                    "vanilla-only key sharing is not reported");
            ctx.takeScreenshot("04-conflicts-selected");
            ctx.clickScreenButton("gui.done");
            ctx.waitTicks(3);

            // 3. Preview and apply
            ctx.clickScreenButton("autokeybind.button.preview");
            ctx.waitTicks(3);
            ctx.takeScreenshot("05-preview");
            List<PreviewRow> rows = state.preview();
            check(rows.size() == 2, "two rows previewed: " + rows);
            KeySpec alphaPlan = plan(rows, ALPHA).proposed();
            KeySpec betaPlan = plan(rows, BETA).proposed();
            check(!alphaPlan.equals(betaPlan), "the two mappings never get the same key: " + alphaPlan + " / " + betaPlan);
            check(alphaPlan.keyName().equals(betaPlan.keyName()),
                    "both share the mnemonic letter and differ by modifier: " + alphaPlan + " / " + betaPlan);
            check(alphaPlan.modifier() != KeyCandidate.Modifier.NONE || betaPlan.modifier() != KeyCandidate.Modifier.NONE,
                    "at least one needs a modifier");

            ctx.clickScreenButton("autokeybind.button.apply");
            ctx.waitTicks(3);
            ctx.takeScreenshot("06-apply-confirm");
            ctx.clickScreenButton("gui.yes");
            ctx.waitTicks(3);
            ctx.takeScreenshot("07-applied");
            check(state.backup().hasBackup(), "a backup snapshot was written");
            checkApplied(state, ALPHA, alphaPlan);
            checkApplied(state, BETA, betaPlan);
            check(boundTo("key.inventory").equals("key.keyboard.e"), "vanilla inventory key is untouched");

            // 4. Real key presses through the keyboard handler: each combo must reach only its own mapping
            ctx.setScreen(() -> null);
            ctx.waitTicks(3);
            for (String[] pair : new String[][]{{ALPHA, BETA}, {BETA, ALPHA}}) {
                KeySpec spec = pair[0].equals(ALPHA) ? alphaPlan : betaPlan;
                if (spec.modifier() == KeyCandidate.Modifier.NONE) continue; // plain keys are vanilla's job
                int own = AgtMod.clicks(pair[0]);
                int other = AgtMod.clicks(pair[1]);
                press(ctx, spec);
                ctx.waitTicks(4);
                check(AgtMod.clicks(pair[0]) == own + 1, spec + " fires " + pair[0] + " once, clicks=" + AgtMod.clicks(pair[0]));
                check(AgtMod.clicks(pair[1]) == other, spec + " does not fire " + pair[1]);
            }

            // 5. Menu option: off by default, then on for the inventory but never for chat
            String comboName = alphaPlan.modifier() != KeyCandidate.Modifier.NONE ? ALPHA : BETA;
            KeySpec combo = comboName.equals(ALPHA) ? alphaPlan : betaPlan;
            check(!state.settings().modifiersInMenus(), "menu modifier keys are off by default");
            ctx.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
            ctx.waitTicks(3);
            int b0 = AgtMod.clicks(comboName);
            press(ctx, combo);
            ctx.waitTicks(4);
            check(AgtMod.clicks(comboName) == b0, "option off: nothing fires inside the inventory");

            state.settings().setModifiersInMenus(true);
            press(ctx, combo);
            ctx.waitTicks(4);
            check(AgtMod.clicks(comboName) == b0 + 1, "option on: fires once inside the inventory, clicks=" + AgtMod.clicks(comboName));
            ctx.waitTicks(6);
            check(AgtMod.clicks(comboName) == b0 + 1, "a menu click does not repeat later");

            ctx.setScreen(() -> null);
            ctx.waitTicks(2);
            ctx.getInput().pressKey(o -> o.keyChat);
            ctx.waitTicks(4);
            check(ctx.computeOnClient(mc -> mc.gui.screen() != null), "chat opened");
            press(ctx, combo);
            ctx.waitTicks(4);
            check(AgtMod.clicks(comboName) == b0 + 1, "chat never fires a modifier combo");
            ctx.setScreen(() -> null);
            state.settings().setModifiersInMenus(false);
            ctx.waitTicks(2);

            // 6. Save a preset of this layout, restore, then load the preset back
            ctx.setScreen(() -> new AutoKeybindScreen(null));
            ctx.waitTicks(3);
            ctx.clickScreenButton("autokeybind.button.presets");
            ctx.waitTicks(3);
            ctx.takeScreenshot("08-presets-empty");
            ctx.clickScreenButton("autokeybind.presets.save");
            ctx.waitTicks(3);
            ctx.takeScreenshot("09-preset-saved");
            check(state.presets().all().size() == 1, "one preset saved");
            check(state.presets().all().getFirst().entries().size() == 2, "preset holds the two selected mappings");
            ctx.clickScreenButton("gui.done");
            ctx.waitTicks(3);

            ctx.clickScreenButton("autokeybind.button.restore");
            ctx.waitTicks(2);
            ctx.clickScreenButton("gui.yes");
            ctx.waitTicks(3);
            ctx.takeScreenshot("10-restored");
            check(boundTo(ALPHA).equals("key.keyboard.e") && boundTo(BETA).equals("key.keyboard.e"), "restore puts both back on E");
            check(state.modifiers().get(BETA).isEmpty(), "the stored Ctrl combo is gone after restore");

            ctx.runOnClient(mc -> state.showPresetPreview(state.presets().all().getFirst()));
            ctx.setScreen(() -> new AutoKeybindScreen(null));
            ctx.waitTicks(3);
            ctx.takeScreenshot("11-preset-preview");
            check(state.preview().stream().allMatch(r -> r.status() == PreviewRow.Status.PRESET), "preset rows: " + state.preview());
            ctx.clickScreenButton("autokeybind.button.apply");
            ctx.waitTicks(2);
            ctx.clickScreenButton("gui.yes");
            ctx.waitTicks(3);
            checkApplied(state, ALPHA, alphaPlan);
            checkApplied(state, BETA, betaPlan);
            ctx.clickScreenButton("autokeybind.button.restore");
            ctx.waitTicks(2);
            ctx.clickScreenButton("gui.yes");
            ctx.waitTicks(3);
            check(boundTo(ALPHA).equals("key.keyboard.e"), "second restore reaches the defaults again");

            // 7. Lock and preferred letter
            state.settings().setLocked(ALPHA, true);
            state.settings().setPreferredLetter(BETA, "Y");
            state.selection().clear();
            state.selection().toggleMapping(ALPHA);
            state.selection().toggleMapping(BETA);
            state.selection().toggleMapping(GAMMA);
            state.clearPreview();
            ctx.setScreen(() -> new AutoKeybindScreen(null));
            ctx.waitTicks(3);
            ctx.clickScreenButton("autokeybind.button.preview");
            ctx.waitTicks(3);
            ctx.takeScreenshot("12-preview-lock-letter");
            List<PreviewRow> locked = state.preview();
            check(plan(locked, ALPHA).status() == PreviewRow.Status.LOCKED, "alpha is locked: " + locked);
            check(plan(locked, BETA).proposed().equals(KeySpec.plain("key.keyboard.y")), "beta gets its preferred letter Y: " + plan(locked, BETA));
            state.selection().clear();
            ctx.runOnClient(mc -> state.selection().selectCategory(state.categories().stream()
                    .filter(c -> c.mappings().stream().anyMatch(m -> m.id().equals(ALPHA))).findFirst().orElseThrow()));
            ctx.setScreen(() -> new MappingSelectScreen(null));
            ctx.waitTicks(3);
            ctx.takeScreenshot("13-mapping-select");

            // cleanup so the next section starts clean
            state.settings().setLocked(ALPHA, false);
            state.settings().setPreferredLetter(BETA, null);
            state.selection().clear();
            state.clearPreview();
            ctx.setScreen(() -> null);

            runAutoActions(ctx, world, state);
        }
    }

    // ---------------------------------------------------------------------------------------- auto actions

    private static boolean enabled(ClientGameTestContext ctx, AutoAction action) {
        return ctx.computeOnClient(mc -> AutoRuntime.get().isEnabled(action));
    }

    private static boolean held(ClientGameTestContext ctx, java.util.function.Function<net.minecraft.client.Options, KeyMapping> key) {
        return ctx.computeOnClient(mc -> key.apply(mc.options).isDown());
    }

    private static double[] position(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getZ()});
    }

    /** Presses whatever the mapping is bound to right now (a plain key or a Ctrl/Alt/Shift combo). */
    private static void pressMapping(ClientGameTestContext ctx, AutoKeybindState state, String mappingId) {
        KeySpec spec = ctx.computeOnClient(mc -> state.keys().current(mappingId).orElseThrow());
        check(!spec.isUnbound(), mappingId + " is bound");
        press(ctx, spec);
        ctx.waitTicks(2);
    }

    private static void runAutoActions(ClientGameTestContext ctx, TestSingleplayerContext world, AutoKeybindState state) {
        world.getServer().runCommand("gamemode survival @a"); // automations are for survival play
        ctx.waitTicks(5);

        // 1. Settings screen, "Suggest Keys" previews letters for the four toggle keys, Apply binds them
        ctx.setScreen(() -> new AutoKeybindScreen(null));
        ctx.waitTicks(3);
        ctx.takeScreenshot("14-main-with-auto-button");
        ctx.clickScreenButton("autokeybind.button.auto");
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof AutoActionsScreen), "Auto Actions screen opens");
        ctx.takeScreenshot("15-auto-actions-screen");
        ctx.clickScreenButton("autokeybind.auto.suggest");
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof AutoKeybindScreen), "Suggest Keys returns to the main screen");
        check(state.preview().size() == 4, "four toggle keys previewed: " + state.preview());
        check(ctx.computeOnClient(mc -> ((AutoKeybindScreen) mc.gui.screen()).displayedRowCount()) == 5,
                "the table shows the new preview (header + 4 rows) when returning to the same screen");
        check(state.preview().stream().allMatch(PreviewRow::isChange), "all four are new assignments: " + state.preview());
        ctx.takeScreenshot("16-auto-suggest-preview");
        ctx.clickScreenButton("autokeybind.button.apply");
        ctx.waitTicks(2);
        ctx.clickScreenButton("gui.yes");
        ctx.waitTicks(3);
        for (String id : AutoRuntime.mappingIds()) {
            check(!ctx.computeOnClient(mc -> state.keys().current(id).orElseThrow()).isUnbound(), id + " got a key");
        }
        state.selection().clear();
        state.clearPreview();
        ctx.setScreen(() -> null);
        ctx.waitTicks(3);

        // 2. Auto Walk: really moves the player, shows the HUD, stops when a screen opens and does not resume
        double[] start = position(ctx);
        pressMapping(ctx, state, AutoAction.WALK.toggleMappingId());
        check(enabled(ctx, AutoAction.WALK), "walk switched on by its key");
        ctx.waitTicks(20);
        ctx.takeScreenshot("17-auto-walk-hud");
        double[] end = position(ctx);
        double moved = Math.hypot(end[0] - start[0], end[1] - start[1]);
        check(moved > 2.0, "auto walk moved the player, moved=" + moved);

        ctx.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
        ctx.waitTicks(3);
        check(!enabled(ctx, AutoAction.WALK), "opening a screen stops walking");
        check(ctx.computeOnClient(mc -> AutoRuntime.get().lastStop()) == AutoEngine.StopReason.SCREEN, "reason is SCREEN");
        ctx.setScreen(() -> null);
        ctx.waitTicks(10);
        check(!enabled(ctx, AutoAction.WALK) && !held(ctx, o -> o.keyUp), "closing the screen does not resume walking");

        // 3. Damage stops everything and never restarts by itself
        pressMapping(ctx, state, AutoAction.WALK.toggleMappingId());
        check(enabled(ctx, AutoAction.WALK), "walk on again");
        world.getServer().runCommand("effect give @a minecraft:instant_damage 1 0"); // 3 hearts, stays above the low-health stop
        ctx.waitTicks(6);
        check(!enabled(ctx, AutoAction.WALK), "taking damage stops walking");
        check(ctx.computeOnClient(mc -> AutoRuntime.get().lastStop()) == AutoEngine.StopReason.DAMAGE, "reason is DAMAGE");
        ctx.takeScreenshot("18-auto-stopped");
        world.getServer().runCommand("effect give @a minecraft:instant_health 1 10");
        ctx.waitTicks(10);

        // 4. Hold mode holds the real button and releases it again
        ctx.runOnClient(mc -> state.auto().setMode(AutoAction.ATTACK, AutoAction.Mode.HOLD));
        pressMapping(ctx, state, AutoAction.ATTACK.toggleMappingId());
        check(enabled(ctx, AutoAction.ATTACK), "attack on");
        check(held(ctx, o -> o.keyAttack), "hold mode holds the attack button");
        pressMapping(ctx, state, AutoAction.ATTACK.toggleMappingId());
        ctx.waitTicks(2);
        check(!enabled(ctx, AutoAction.ATTACK) && !held(ctx, o -> o.keyAttack), "toggling off releases the button");

        // 5. Click mode sends clicks at the interval and vanilla consumes every one
        ctx.runOnClient(mc -> {
            state.auto().setMode(AutoAction.ATTACK, AutoAction.Mode.CLICK);
            state.auto().setIntervalTicks(AutoAction.ATTACK, 5);
        });
        int clicksBefore = ctx.computeOnClient(mc -> AutoRuntime.get().clicksSent(AutoAction.ATTACK));
        pressMapping(ctx, state, AutoAction.ATTACK.toggleMappingId());
        ctx.waitTicks(30);
        pressMapping(ctx, state, AutoAction.ATTACK.toggleMappingId());
        ctx.waitTicks(3);
        int sent = ctx.computeOnClient(mc -> AutoRuntime.get().clicksSent(AutoAction.ATTACK)) - clicksBefore;
        check(sent >= 5 && sent <= 9, "click mode sent about one click per 5 ticks, sent=" + sent);
        check(!held(ctx, o -> o.keyAttack), "click mode does not hold the button");
        check(ctx.computeOnClient(mc -> ((KeyMappingAccessor) mc.options.keyAttack).autokeybind$getClickCount()) == 0,
                "vanilla consumed every click");

        // 6. The stop key switches everything off at once
        pressMapping(ctx, state, AutoAction.WALK.toggleMappingId());
        pressMapping(ctx, state, AutoAction.USE.toggleMappingId());
        check(enabled(ctx, AutoAction.WALK) && enabled(ctx, AutoAction.USE), "walk and use are both on");
        pressMapping(ctx, state, AutoRuntime.STOP_MAPPING_ID);
        check(!enabled(ctx, AutoAction.WALK) && !enabled(ctx, AutoAction.USE), "the stop key stops everything");
        check(!held(ctx, o -> o.keyUp) && !held(ctx, o -> o.keyUse), "no button is left held");

        // cleanup: back to the defaults so a rerun starts clean
        ctx.runOnClient(mc -> {
            state.auto().setMode(AutoAction.ATTACK, AutoAction.Mode.HOLD);
            state.auto().setIntervalTicks(AutoAction.ATTACK, AutoSettings.DEFAULT_INTERVAL);
        });
    }

    /**
     * Sends a press and a release through the real {@code KeyboardHandler.keyPress} with SDL modifier
     * bits set, exactly like an SDL key event. (The test harness' own pressKey always sends
     * modifiers = 0, so it cannot express Ctrl+G.)
     */
    private static void press(ClientGameTestContext ctx, KeySpec spec) {
        int scancode = InputConstants.getKey(spec.keyName()).getValue();
        int modifiers = switch (spec.modifier()) {
            case CTRL -> 0xC0;
            case ALT -> 0x300;
            case SHIFT -> 0x3;
            case NONE -> 0;
        };
        ctx.runOnClient(mc -> {
            try {
                Method keyPress = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, KeyEvent.class);
                keyPress.setAccessible(true);
                KeyEvent event = new KeyEvent(scancode, SDLKeyboard.SDL_GetKeyFromScancode(scancode, (short) 0, false), modifiers);
                keyPress.invoke(mc.keyboardHandler, mc.getWindow().handle(), 1, event);
                keyPress.invoke(mc.keyboardHandler, mc.getWindow().handle(), 0, event);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("could not send key event", e);
            }
        });
    }

    /** A plain key lives in vanilla's options; a combo leaves the mapping unbound and sits in the modifier store. */
    private static void checkApplied(AutoKeybindState state, String mappingName, KeySpec spec) {
        if (spec.modifier() == KeyCandidate.Modifier.NONE) {
            check(boundTo(mappingName).equals(spec.keyName()), mappingName + " should be " + spec + " but is " + boundTo(mappingName));
            check(state.modifiers().get(mappingName).isEmpty(), mappingName + " has no stored combo");
        } else {
            check(boundTo(mappingName).equals("key.keyboard.unknown"), mappingName + " stays unbound in vanilla options");
            check(state.modifiers().get(mappingName).orElseThrow().equals(spec), mappingName + " combo stored as " + spec);
        }
    }

    private static PreviewRow plan(List<PreviewRow> rows, String id) {
        return rows.stream().filter(r -> r.info().id().equals(id)).findFirst().orElseThrow(() -> new AssertionError("no row for " + id));
    }

    private static String boundTo(String mappingName) {
        KeyMapping m = KeyMapping.get(mappingName);
        if (m == null) throw new AssertionError("no such mapping: " + mappingName);
        return m.saveString();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
