package io.hojobul.autokeybind.ui;

import com.mojang.blaze3d.platform.InputConstants;
import io.hojobul.autokeybind.client.AutoKeybindState;
import io.hojobul.autokeybind.client.McKeys;
import io.hojobul.autokeybind.core.CategoryInfo;
import io.hojobul.autokeybind.core.MappingInfo;
import io.hojobul.autokeybind.core.SelectionState;
import io.hojobul.autokeybind.core.SettingsStore;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Step 2: fine-tune which individual mappings of the chosen categories may change, lock the ones that
 * must keep their key, and optionally pick the letter a mapping should try first.
 */
public final class MappingSelectScreen extends ToggleListScreen {
    private final AutoKeybindState state = AutoKeybindState.get();
    /** The mapping whose letter button was clicked and now waits for a key press; null otherwise. */
    private String listeningId;

    public MappingSelectScreen(Screen parent) {
        super(parent, Component.translatable("autokeybind.mappings.title"));
    }

    @Override
    protected int rowWidth() { return 560; }

    @Override
    protected List<Item> items() {
        SelectionState sel = this.state.selection();
        SettingsStore settings = this.state.settings();
        List<Item> items = new ArrayList<>();
        for (CategoryInfo c : this.state.categories()) {
            if (!sel.isCategorySelected(c.key())) continue;
            String heading = c.isUnknown() ? c.categoryLabel() + " (" + c.ownerLabel() + ")" : c.ownerLabel() + " / " + c.categoryLabel();
            items.add(Item.heading(Component.literal(heading)));
            for (MappingInfo m : c.mappings()) {
                Item main = new Item(() -> Component.literal(
                        (sel.isMappingSelected(m.id()) ? "[x] " : "[ ] ") + m.actionLabel()
                                + "  — " + McKeys.describe(m.current())),
                        () -> {
                            sel.toggleMapping(m.id());
                            this.state.clearPreview();
                        });
                items.add(main.withExtras(
                        new Extra(() -> Component.translatable(settings.isLocked(m.id())
                                ? "autokeybind.mappings.locked" : "autokeybind.mappings.lock"), 64, () -> {
                            settings.setLocked(m.id(), !settings.isLocked(m.id()));
                            this.state.saveSettings();
                            this.state.clearPreview();
                        }),
                        new Extra(() -> {
                            if (m.id().equals(this.listeningId)) return Component.translatable("autokeybind.mappings.letter_listening");
                            return settings.preferredLetter(m.id())
                                    .map(l -> Component.translatable("autokeybind.mappings.letter", l))
                                    .orElseGet(() -> Component.translatable("autokeybind.mappings.letter_auto"));
                        }, 96, () -> this.listeningId = m.id().equals(this.listeningId) ? null : m.id())));
            }
        }
        if (!items.isEmpty()) items.addFirst(Item.note(Component.translatable("autokeybind.mappings.help")));
        return items;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.listeningId != null) {
            int key = event.key();
            SettingsStore settings = this.state.settings();
            if (key == InputConstants.KEY_ESCAPE) {
                this.listeningId = null;
            } else if (key == InputConstants.KEY_BACKSPACE || key == InputConstants.KEY_DELETE) {
                settings.setPreferredLetter(this.listeningId, null);
                this.finishLetterChange();
            } else if (key >= InputConstants.KEY_A && key <= InputConstants.KEY_Z) {
                settings.setPreferredLetter(this.listeningId, String.valueOf((char) ('A' + key - InputConstants.KEY_A)));
                this.finishLetterChange();
            }
            return true; // while waiting for a letter every key belongs to this prompt
        }
        return super.keyPressed(event);
    }

    private void finishLetterChange() {
        this.listeningId = null;
        this.state.saveSettings();
        this.state.clearPreview();
    }

    @Override
    protected Component emptyHint() {
        return Component.translatable("autokeybind.mappings.empty");
    }

    @Override
    protected void addFooterButtons(LinearLayout row) {
        // Only the Done button: this screen merely refines the category selection.
    }
}
