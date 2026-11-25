package io.hojobul.autokeybind.ui;

import io.hojobul.autokeybind.client.AutoKeybindState;
import io.hojobul.autokeybind.client.McKeys;
import io.hojobul.autokeybind.core.Attribution;
import io.hojobul.autokeybind.core.ConflictAnalyzer;
import io.hojobul.autokeybind.core.MappingInfo;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Lists every key that more than one mapping uses (vanilla and mods together). Mod mappings can be
 * ticked here to put them into the selection; vanilla mappings are shown for context only.
 */
public final class ConflictScreen extends ToggleListScreen {
    private final AutoKeybindState state = AutoKeybindState.get();
    private List<ConflictAnalyzer.Group> groups = List.of();

    public ConflictScreen(Screen parent) {
        super(parent, Component.translatable("autokeybind.conflicts.title"));
    }

    @Override
    protected List<Item> items() {
        this.groups = ConflictAnalyzer.find(this.state.scan());
        List<Item> items = new ArrayList<>();
        if (!this.groups.isEmpty()) items.add(Item.note(Component.translatable("autokeybind.conflicts.help")));
        for (ConflictAnalyzer.Group g : this.groups) {
            items.add(Item.heading(Component.translatable("autokeybind.conflicts.group",
                    McKeys.describe(g.key()), g.mappings().size())));
            for (MappingInfo m : g.mappings()) {
                String name = m.ownerLabel() + " / " + m.categoryLabel() + ": " + m.actionLabel();
                if (m.owner().kind() == Attribution.Kind.VANILLA) {
                    items.add(Item.note(Component.translatable("autokeybind.conflicts.vanilla", name)));
                } else {
                    items.add(new Item(() -> Component.literal(
                            (this.state.selection().isMappingSelected(m.id()) ? "[x] " : "[ ] ") + name), () -> {
                        this.state.selection().toggleMapping(m.id());
                        this.state.clearPreview();
                    }));
                }
            }
        }
        return items;
    }

    @Override
    protected int rowWidth() { return 520; }

    @Override
    protected Component emptyHint() {
        return Component.translatable("autokeybind.conflicts.empty");
    }

    @Override
    protected void addFooterButtons(LinearLayout row) {
        row.addChild(Button.builder(Component.translatable("autokeybind.conflicts.select_all"), b -> {
            Set<String> ids = ConflictAnalyzer.attributedModMappings(this.groups);
            for (String id : ids) {
                if (!this.state.selection().isMappingSelected(id)) this.state.selection().toggleMapping(id);
            }
            this.state.clearPreview();
        }).width(170).build());
    }
}
