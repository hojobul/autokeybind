package io.hojobul.autokeybind.ui;

import io.hojobul.autokeybind.AutoKeybind;
import io.hojobul.autokeybind.client.AutoKeybindState;
import io.hojobul.autokeybind.core.PresetPlanner;
import io.hojobul.autokeybind.core.PresetStore;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Saves the current selection's key bindings under a name and loads them again later. Loading only
 * produces a preview on the main screen; nothing changes until the user applies it there.
 */
public final class PresetScreen extends ToggleListScreen {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private final AutoKeybindState state = AutoKeybindState.get();
    private final Screen parent;
    private EditBox nameBox;
    /** Survives resizes, which rebuild the widgets. */
    private String typedName = "";
    private Component message = Component.empty();
    private boolean messageIsError;

    public PresetScreen(Screen parent) {
        super(parent, Component.translatable("autokeybind.presets.title"));
        this.parent = parent;
    }

    @Override
    protected List<Item> items() {
        List<Item> items = new ArrayList<>();
        for (PresetStore.Preset p : this.state.presets().all()) {
            String label = p.name() + "  (" + Component.translatable("autokeybind.presets.count", p.entries().size()).getString()
                    + ", " + DATE.format(Instant.ofEpochMilli(p.createdAtEpochMs())) + ")";
            items.add(new Item(() -> Component.literal(label), () -> this.load(p))
                    .withExtras(new Extra(() -> Component.translatable("autokeybind.presets.delete"), 64, () -> this.askDelete(p))));
        }
        return items;
    }

    @Override
    protected Component emptyHint() {
        return Component.translatable("autokeybind.presets.empty");
    }

    @Override
    protected void addFooterButtons(LinearLayout row) {
        this.nameBox = new EditBox(this.font, 130, 20, Component.translatable("autokeybind.presets.name"));
        this.nameBox.setMaxLength(PresetStore.MAX_NAME_LENGTH);
        this.nameBox.setHint(Component.translatable("autokeybind.presets.name_hint"));
        this.nameBox.setValue(this.typedName);
        this.nameBox.setResponder(text -> this.typedName = text);
        row.addChild(this.nameBox);
        row.addChild(Button.builder(Component.translatable("autokeybind.presets.save"), b -> this.save()).width(110).build());
    }

    // ------------------------------------------------------------------ actions

    private void save() {
        if (this.state.selection().isEmpty()) {
            this.show(Component.translatable("autokeybind.status.nothing_selected"), true);
            return;
        }
        String name = PresetStore.cleanName(this.typedName);
        if (name.isEmpty()) name = "Preset " + DATE.format(LocalDateTime.now().atZone(ZoneId.systemDefault()));
        PresetStore.Preset preset = PresetPlanner.capture(name, System.currentTimeMillis(),
                this.state.scan(), this.state.selection().selectedMappingIds());
        if (preset.entries().isEmpty()) {
            this.show(Component.translatable("autokeybind.presets.nothing_to_save"), true);
            return;
        }
        if (this.state.presets().find(name).isPresent()) {
            this.confirm(Component.translatable("autokeybind.presets.replace.title"),
                    Component.translatable("autokeybind.presets.replace.message", name), () -> this.store(preset));
        } else {
            this.store(preset);
        }
    }

    private void store(PresetStore.Preset preset) {
        try {
            this.state.presets().put(preset);
            this.typedName = "";
            this.nameBox.setValue("");
            this.show(Component.translatable("autokeybind.presets.saved", preset.name(), preset.entries().size()), false);
            this.fillList();
        } catch (IOException | RuntimeException e) {
            AutoKeybind.LOG.error("Could not save preset", e);
            this.show(Component.translatable("autokeybind.status.error", String.valueOf(e.getMessage())), true);
        }
    }

    private void load(PresetStore.Preset preset) {
        this.state.showPresetPreview(preset);
        int skipped = PresetPlanner.skippedCount(this.state.scan(), preset);
        long changes = this.state.preview().stream().filter(r -> r.isChange()).count();
        this.state.setStatus(skipped == 0
                ? Component.translatable("autokeybind.presets.loaded", preset.name(), changes)
                : Component.translatable("autokeybind.presets.loaded_skipped", preset.name(), changes, skipped), false);
        this.minecraft.gui.setScreen(this.parent);
    }

    private void askDelete(PresetStore.Preset preset) {
        this.confirm(Component.translatable("autokeybind.presets.delete.title"),
                Component.translatable("autokeybind.presets.delete.message", preset.name()), () -> {
                    try {
                        this.state.presets().remove(preset.name());
                        this.show(Component.translatable("autokeybind.presets.deleted", preset.name()), false);
                        this.fillList();
                    } catch (IOException | RuntimeException e) {
                        AutoKeybind.LOG.error("Could not delete preset", e);
                        this.show(Component.translatable("autokeybind.status.error", String.valueOf(e.getMessage())), true);
                    }
                });
    }

    private void confirm(Component title, Component text, Runnable onYes) {
        this.minecraft.gui.setScreen(new ConfirmScreen(yes -> {
            this.minecraft.gui.setScreen(this);
            if (yes) onYes.run();
        }, title, text));
    }

    private void show(Component text, boolean error) {
        this.message = text;
        this.messageIsError = error;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        if (!this.message.getString().isEmpty()) {
            graphics.centeredText(this.font, this.message, this.width / 2, 23, this.messageIsError ? UiText.RED : UiText.GREEN);
        }
    }
}
