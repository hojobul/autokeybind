package io.hojobul.autokeybind.ui;

import io.hojobul.autokeybind.client.AutoKeybindState;
import io.hojobul.autokeybind.core.CategoryInfo;
import io.hojobul.autokeybind.core.SelectionState;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Step 1 of "모드 선택": choose which mod categories AutoKeybind may touch. Starts with nothing
 * selected. "Unknown / shared" categories are listed last, flagged, and never part of the bulk button.
 */
public final class CategorySelectScreen extends ToggleListScreen {
    private final AutoKeybindState state = AutoKeybindState.get();
    private final Screen parent;
    private List<CategoryInfo> categories = List.of();

    public CategorySelectScreen(Screen parent) {
        super(parent, Component.translatable("autokeybind.select.title"));
        this.parent = parent;
    }

    @Override
    protected List<Item> items() {
        this.categories = this.state.categories();
        SelectionState sel = this.state.selection();
        List<Item> items = new ArrayList<>();
        boolean unknownHeadingAdded = false;
        for (CategoryInfo c : this.categories) {
            if (c.isUnknown() && !unknownHeadingAdded) {
                items.add(Item.heading(Component.translatable("autokeybind.select.unknown_heading")));
                unknownHeadingAdded = true;
            }
            items.add(new Item(() -> {
                boolean on = sel.isCategorySelected(c.key());
                long n = sel.selectedCountIn(c);
                String name = c.isUnknown() ? c.categoryLabel() : c.ownerLabel() + " / " + c.categoryLabel();
                return Component.literal((on ? "[x] " : "[ ] ") + name + "  (" + n + "/" + c.mappings().size() + ")");
            }, () -> {
                sel.toggleCategory(c);
                this.state.clearPreview();
            }));
        }
        return items;
    }

    @Override
    protected Component emptyHint() {
        return Component.translatable("autokeybind.select.empty");
    }

    @Override
    protected void addFooterButtons(LinearLayout row) {
        row.addChild(Button.builder(Component.translatable("autokeybind.select.all"), b -> {
            this.state.selection().selectAllAttributed(this.categories);
            this.state.clearPreview();
        }).width(100).build());
        row.addChild(Button.builder(Component.translatable("autokeybind.select.none"), b -> {
            this.state.selection().clear();
            this.state.clearPreview();
        }).width(80).build());
        row.addChild(Button.builder(Component.translatable("autokeybind.select.details"),
                b -> this.minecraft.gui.setScreen(new MappingSelectScreen(this))).width(100).build());
    }
}
