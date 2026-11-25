package io.hojobul.autokeybind.ui;

import io.hojobul.autokeybind.client.AutoKeybindState;
import io.hojobul.autokeybind.client.AutoRuntime;
import io.hojobul.autokeybind.core.AutoAction;
import io.hojobul.autokeybind.core.AutoSettings;
import io.hojobul.autokeybind.core.PreviewRow;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Settings of the automations (hold or repeat attack/use, walk forward) and their safety stops.
 * The automations themselves are switched on and off with keys while playing: they stop whenever a
 * screen opens, so they cannot be started from here.
 */
public final class AutoActionsScreen extends ToggleListScreen {
    /** Suggested first letters for the toggle keys; the usual collision order still applies. */
    private static final Map<String, String> SUGGESTED_LETTERS = Map.of(
            AutoAction.ATTACK.toggleMappingId(), "K",
            AutoAction.USE.toggleMappingId(), "U",
            AutoAction.WALK.toggleMappingId(), "H",
            AutoRuntime.STOP_MAPPING_ID, "Z");

    private final AutoKeybindState state = AutoKeybindState.get();
    private final AutoSettings auto = this.state.auto();
    private final Screen parent;

    public AutoActionsScreen(Screen parent) {
        super(parent, Component.translatable("autokeybind.auto.title"));
        this.parent = parent;
    }

    @Override
    protected int rowWidth() { return 520; }

    @Override
    protected List<Item> items() {
        List<Item> items = new ArrayList<>();
        items.add(Item.note(Component.translatable("autokeybind.auto.help1")));
        items.add(Item.note(Component.translatable("autokeybind.auto.help2")));

        for (AutoAction action : AutoAction.values()) {
            items.add(Item.heading(Component.translatable("autokeybind.auto.action." + action.name().toLowerCase(Locale.ROOT))));
            if (action.supportsClick()) {
                items.add(new Item(() -> Component.translatable("autokeybind.auto.mode."
                        + this.auto.mode(action).name().toLowerCase(Locale.ROOT)), () -> {
                    this.auto.toggleMode(action);
                    this.state.saveAuto();
                }));
                items.add(new Item(() -> {
                    int ticks = this.auto.intervalTicks(action);
                    String seconds = String.format(Locale.ROOT, "%.2f", ticks / 20.0);
                    return Component.translatable(this.auto.mode(action) == AutoAction.Mode.CLICK
                            ? "autokeybind.auto.interval" : "autokeybind.auto.interval_unused", ticks, seconds);
                }, () -> {
                    this.auto.cycleInterval(action);
                    this.state.saveAuto();
                }));
            } else {
                items.add(new Item(() -> Component.translatable("autokeybind.auto.sprint",
                        onOff(this.auto.sprintWhileWalking())), () -> {
                    this.auto.setSprintWhileWalking(!this.auto.sprintWhileWalking());
                    this.state.saveAuto();
                }));
            }
        }

        items.add(Item.heading(Component.translatable("autokeybind.auto.safety")));
        items.add(new Item(() -> Component.translatable("autokeybind.auto.stop_damage", onOff(this.auto.stopOnDamage())), () -> {
            this.auto.setStopOnDamage(!this.auto.stopOnDamage());
            this.state.saveAuto();
        }));
        items.add(new Item(() -> Component.translatable("autokeybind.auto.minhealth", this.auto.minHealth() == 0
                ? Component.translatable("autokeybind.off")
                : Component.translatable("autokeybind.auto.minhealth.hearts", hearts(this.auto.minHealth()))), () -> {
            this.auto.cycleMinHealth();
            this.state.saveAuto();
        }));
        items.add(new Item(() -> Component.translatable("autokeybind.auto.hud_option", onOff(this.auto.showHud())), () -> {
            this.auto.setShowHud(!this.auto.showHud());
            this.state.saveAuto();
        }));
        items.add(Item.note(Component.translatable("autokeybind.auto.rules")));
        return items;
    }

    private static Component onOff(boolean value) {
        return Component.translatable(value ? "autokeybind.on" : "autokeybind.off");
    }

    private static String hearts(int halfHearts) {
        return halfHearts % 2 == 0 ? Integer.toString(halfHearts / 2) : String.format(Locale.ROOT, "%.1f", halfHearts / 2.0);
    }

    @Override
    protected Component emptyHint() {
        return Component.empty();
    }

    @Override
    protected void addFooterButtons(LinearLayout row) {
        Button suggest = Button.builder(Component.translatable("autokeybind.auto.suggest"), b -> this.suggestKeys()).width(150).build();
        suggest.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("autokeybind.auto.suggest_tooltip")));
        row.addChild(suggest);
    }

    /**
     * Selects the four toggle mappings, asks for a sensible letter for each, and shows the normal
     * preview on the main screen. Nothing is applied until the user presses Apply there.
     */
    private void suggestKeys() {
        this.state.selection().clear();
        for (Map.Entry<String, String> entry : SUGGESTED_LETTERS.entrySet()) {
            this.state.selection().toggleMapping(entry.getKey());
            this.state.settings().setPreferredLetter(entry.getKey(), entry.getValue());
        }
        this.state.saveSettings();
        this.state.clearPreview();
        List<PreviewRow> rows = this.state.computePlan();
        this.state.showPreview(rows);
        long changes = rows.stream().filter(PreviewRow::isChange).count();
        this.state.setStatus(Component.translatable("autokeybind.auto.suggest_status", changes), false);
        this.minecraft.gui.setScreen(this.parent);
    }
}
