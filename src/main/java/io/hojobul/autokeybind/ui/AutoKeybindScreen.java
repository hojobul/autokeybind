package io.hojobul.autokeybind.ui;

import io.hojobul.autokeybind.AutoKeybind;
import io.hojobul.autokeybind.client.AutoKeybindState;
import io.hojobul.autokeybind.client.McKeys;
import io.hojobul.autokeybind.core.ApplyService;
import io.hojobul.autokeybind.core.PreviewRow;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Main screen: select, preview, apply, restore. Nothing changes until the user confirms. */
public final class AutoKeybindScreen extends Screen {
    private static final int HEADER = 62;
    private static final int FOOTER = 108;

    private final Screen parent;
    private final AutoKeybindState state = AutoKeybindState.get();
    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, HEADER, FOOTER);
    private PreviewList list;
    private Button previewButton;
    private Button applyButton;
    private Button restoreButton;
    private Button resetButton;
    private Button menuButton;
    private List<PreviewRow> listRows;
    private boolean listShown;

    public AutoKeybindScreen(Screen parent) {
        super(Component.translatable("autokeybind.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.list = this.layout.addToContents(new PreviewList());
        this.listRows = null; // a fresh list is empty and must be filled
        this.syncList();

        LinearLayout footer = this.layout.addToFooter(LinearLayout.vertical().spacing(4));
        LinearLayout row1 = footer.addChild(LinearLayout.horizontal().spacing(4));
        row1.addChild(Button.builder(Component.translatable("autokeybind.button.select"),
                b -> this.minecraft.gui.setScreen(new CategorySelectScreen(this))).width(130).build());
        Button conflictsButton = row1.addChild(Button.builder(Component.translatable("autokeybind.button.conflicts"),
                b -> this.minecraft.gui.setScreen(new ConflictScreen(this))).width(130).build());
        Button presetsButton = row1.addChild(Button.builder(Component.translatable("autokeybind.button.presets"),
                b -> this.minecraft.gui.setScreen(new PresetScreen(this))).width(130).build());

        LinearLayout row2 = footer.addChild(LinearLayout.horizontal().spacing(4));
        this.previewButton = row2.addChild(Button.builder(Component.translatable("autokeybind.button.preview"),
                b -> this.doPreview()).width(130).build());
        this.applyButton = row2.addChild(Button.builder(Component.translatable("autokeybind.button.apply"),
                b -> this.askApply()).width(130).build());
        this.restoreButton = row2.addChild(Button.builder(Component.translatable("autokeybind.button.restore"),
                b -> this.askRestore()).width(130).build());

        LinearLayout row3 = footer.addChild(LinearLayout.horizontal().spacing(4));
        this.resetButton = row3.addChild(Button.builder(Component.translatable("autokeybind.button.reset"),
                b -> this.askReset()).width(130).build());
        this.menuButton = row3.addChild(Button.builder(this.menuLabel(), b -> this.toggleMenuDispatch()).width(130).build());
        Button autoButton = row3.addChild(Button.builder(Component.translatable("autokeybind.button.auto"),
                b -> this.minecraft.gui.setScreen(new AutoActionsScreen(this))).width(130).build());
        footer.addChild(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose()).width(398).build());

        autoButton.setTooltip(Tooltip.create(Component.translatable("autokeybind.tooltip.auto")));
        conflictsButton.setTooltip(Tooltip.create(Component.translatable("autokeybind.tooltip.conflicts")));
        presetsButton.setTooltip(Tooltip.create(Component.translatable("autokeybind.tooltip.presets")));
        this.applyButton.setTooltip(Tooltip.create(Component.translatable("autokeybind.tooltip.apply")));
        this.restoreButton.setTooltip(Tooltip.create(Component.translatable("autokeybind.tooltip.restore")));
        this.resetButton.setTooltip(Tooltip.create(Component.translatable("autokeybind.tooltip.reset")));
        this.menuButton.setTooltip(Tooltip.create(Component.translatable("autokeybind.tooltip.menu_modifiers")));

        this.layout.visitWidgets(w -> this.addRenderableWidget(w));
        this.repositionElements();
    }

    @Override
    protected void repositionElements() {
        this.layout.arrangeElements();
        this.list.updateSize(this.width, this.layout);
    }

    /**
     * Shows the current preview in the table. Vanilla does not call {@code init()} again when an
     * already initialised screen is re-opened (e.g. coming back from the presets screen), so the table
     * is refreshed here whenever the preview it shows is no longer the current one.
     */
    private void syncList() {
        if (this.list == null) return;
        if (this.state.preview() == this.listRows && this.state.previewShown() == this.listShown) return;
        this.listRows = this.state.preview();
        this.listShown = this.state.previewShown();
        this.list.setRows(this.listRows, this.listShown);
    }

    /** Number of lines in the preview table (header line included), for tests. */
    public int displayedRowCount() {
        return this.list == null ? 0 : this.list.children().size();
    }

    // ------------------------------------------------------------------ actions

    private Component menuLabel() {
        return Component.translatable(this.state.settings().modifiersInMenus()
                ? "autokeybind.button.menu_modifiers_on" : "autokeybind.button.menu_modifiers_off");
    }

    private void toggleMenuDispatch() {
        this.state.settings().setModifiersInMenus(!this.state.settings().modifiersInMenus());
        this.state.saveSettings();
        this.menuButton.setMessage(this.menuLabel());
    }

    private void doPreview() {
        // A fresh auto-assign preview replaces a loaded-preset preview.
        this.state.clearPreview();
        if (this.state.selection().isEmpty()) {
            this.state.setStatus(Component.translatable("autokeybind.status.nothing_selected"), true);
        } else {
            List<PreviewRow> rows = this.state.computePlan();
            this.state.showPreview(rows);
            long changes = rows.stream().filter(PreviewRow::isChange).count();
            long locked = rows.stream().filter(r -> r.status() == PreviewRow.Status.LOCKED).count();
            this.state.setStatus(locked == 0
                    ? Component.translatable("autokeybind.status.preview_ready", changes, rows.size())
                    : Component.translatable("autokeybind.status.preview_ready_locked", changes, rows.size(), locked), false);
        }
        this.syncList();
    }

    private void askApply() {
        if (!this.state.canApply()) return;
        // The user confirms exactly what they saw. If anything changed since (keys rebound elsewhere,
        // mods differ), show the new preview instead of applying something unseen.
        List<PreviewRow> fresh = this.state.recompute();
        if (!fresh.equals(this.state.preview())) {
            this.state.showPreview(fresh);
            this.state.setStatus(Component.translatable("autokeybind.status.preview_stale"), true);
            this.syncList();
            return;
        }
        long changes = fresh.stream().filter(PreviewRow::isChange).count();
        long clashes = fresh.stream().filter(r -> r.status() == PreviewRow.Status.PRESET_CONFLICT).count();
        this.confirm(Component.translatable("autokeybind.confirm.apply.title"),
                clashes == 0
                        ? Component.translatable("autokeybind.confirm.apply.message", changes)
                        : Component.translatable("autokeybind.confirm.apply.conflicts", changes, clashes),
                this::doApply);
    }

    private void doApply() {
        try {
            ApplyService.Result r = ApplyService.apply(this.state.preview(), this.state.backup(), this.state.keys(),
                    this.state.previewReason());
            this.state.setStatus(Component.translatable("autokeybind.status.applied", r.changed()), false);
            this.state.showPreview(this.state.recompute());
        } catch (IOException | RuntimeException e) {
            AutoKeybind.LOG.error("Apply failed", e);
            this.state.setStatus(Component.translatable("autokeybind.status.error", String.valueOf(e.getMessage())), true);
        }
        this.syncList();
    }

    private void askRestore() {
        if (!this.state.backup().hasBackup()) return;
        int n = this.state.backup().peekLast().map(s -> s.entries().size()).orElse(0);
        this.confirm(Component.translatable("autokeybind.confirm.restore.title"),
                Component.translatable("autokeybind.confirm.restore.message", n), this::doRestore);
    }

    private void doRestore() {
        try {
            Optional<ApplyService.Result> r = ApplyService.restoreLast(this.state.backup(), this.state.keys());
            if (r.isPresent()) {
                this.state.setStatus(Component.translatable("autokeybind.status.restored", r.get().changed(), r.get().skipped()), false);
            } else {
                this.state.setStatus(Component.translatable("autokeybind.status.no_backup"), true);
            }
            this.state.clearPreview();
        } catch (IOException | RuntimeException e) {
            AutoKeybind.LOG.error("Restore failed", e);
            this.state.setStatus(Component.translatable("autokeybind.status.error", String.valueOf(e.getMessage())), true);
        }
        this.syncList();
    }

    private void askReset() {
        if (this.state.selection().isEmpty()) {
            this.state.setStatus(Component.translatable("autokeybind.status.nothing_selected"), true);
            return;
        }
        this.confirm(Component.translatable("autokeybind.confirm.reset.title"),
                Component.translatable("autokeybind.confirm.reset.message", this.state.selection().selectedMappingIds().size()),
                this::doReset);
    }

    private void doReset() {
        try {
            ApplyService.Result r = ApplyService.resetToDefaults(
                    new ArrayList<>(this.state.selection().selectedMappingIds()), this.state.backup(), this.state.keys());
            this.state.setStatus(Component.translatable("autokeybind.status.reset", r.changed()), false);
            this.state.clearPreview();
        } catch (IOException | RuntimeException e) {
            AutoKeybind.LOG.error("Reset failed", e);
            this.state.setStatus(Component.translatable("autokeybind.status.error", String.valueOf(e.getMessage())), true);
        }
        this.syncList();
    }

    private void confirm(Component title, Component message, Runnable onYes) {
        this.minecraft.gui.setScreen(new ConfirmScreen(yes -> {
            this.minecraft.gui.setScreen(this);
            if (yes) onYes.run();
        }, title, message));
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        this.applyButton.active = this.state.canApply();
        this.restoreButton.active = this.state.backup().hasBackup();
        this.resetButton.active = !this.state.selection().isEmpty();
        this.previewButton.active = true;
        this.menuButton.setMessage(this.menuLabel());
        this.syncList();

        super.extractRenderState(graphics, mouseX, mouseY, a);

        graphics.centeredText(this.font, this.title, this.width / 2, 8, UiText.WHITE);

        int y = 22;
        List<FormattedCharSequence> warn = this.font.split(Component.translatable("autokeybind.warning"), this.width - 24);
        for (int i = 0; i < Math.min(2, warn.size()); i++) {
            graphics.text(this.font, warn.get(i), 12, y, UiText.ORANGE);
            y += 10;
        }
        if (!this.state.status().getString().isEmpty()) {
            graphics.text(this.font, this.state.status(), 12, HEADER - 12, this.state.statusIsError() ? UiText.RED : UiText.GREEN);
        }
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(this.parent);
    }

    // ------------------------------------------------------------------ preview table

    private final class PreviewList extends ContainerObjectSelectionList<Row> {
        PreviewList() {
            super(AutoKeybindScreen.this.minecraft, AutoKeybindScreen.this.width,
                    AutoKeybindScreen.this.layout.getContentHeight(), AutoKeybindScreen.this.layout.getHeaderHeight(), 18);
        }

        @Override
        public int getRowWidth() {
            return Math.min(AutoKeybindScreen.this.width - 30, 620);
        }

        void setRows(List<PreviewRow> rows, boolean shown) {
            List<Row> entries = new ArrayList<>();
            if (!shown) {
                entries.add(new Row(null, Component.translatable("autokeybind.preview.hint").getString()));
            } else {
                entries.add(new Row(null, null)); // column header
                for (PreviewRow r : rows) entries.add(new Row(r, null));
            }
            this.replaceEntries(entries);
        }
    }

    private final class Row extends ContainerObjectSelectionList.Entry<Row> {
        private final PreviewRow row;
        private final String message;

        /** row == null && message == null: column headers. row == null: plain message. */
        Row(PreviewRow row, String message) {
            this.row = row;
            this.message = message;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
            var font = AutoKeybindScreen.this.font;
            int x = this.getContentX();
            int w = this.getContentWidth();
            int y = this.getContentYMiddle() - 4;

            if (this.row == null && this.message != null) {
                graphics.text(font, UiText.fit(font, this.message, w), x, y, UiText.GRAY);
                return;
            }
            int cCat = x;
            int cAct = x + w * 24 / 100;
            int cOld = x + w * 46 / 100;
            int cNew = x + w * 60 / 100;
            int cSt = x + w * 76 / 100;
            int gap = 4;

            if (this.row == null) {
                graphics.text(font, Component.translatable("autokeybind.col.category"), cCat, y, UiText.YELLOW);
                graphics.text(font, Component.translatable("autokeybind.col.action"), cAct, y, UiText.YELLOW);
                graphics.text(font, Component.translatable("autokeybind.col.old"), cOld, y, UiText.YELLOW);
                graphics.text(font, Component.translatable("autokeybind.col.new"), cNew, y, UiText.YELLOW);
                graphics.text(font, Component.translatable("autokeybind.col.status"), cSt, y, UiText.YELLOW);
                return;
            }

            var info = this.row.info();
            String cat = info.ownerLabel() + " / " + info.categoryLabel();
            graphics.text(font, UiText.fit(font, cat, cAct - cCat - gap), cCat, y, UiText.WHITE);
            graphics.text(font, UiText.fit(font, info.actionLabel(), cOld - cAct - gap), cAct, y, UiText.WHITE);
            graphics.text(font, UiText.fit(font, McKeys.describe(info.current()), cNew - cOld - gap), cOld, y, UiText.GRAY);
            String proposed = this.row.proposed() == null ? "—" : McKeys.describe(this.row.proposed());
            graphics.text(font, UiText.fit(font, proposed, cSt - cNew - gap), cNew, y, UiText.WHITE);

            int color = switch (this.row.status()) {
                case NO_CONFLICT, PRESET -> UiText.GREEN;
                case UNCHANGED, LOCKED -> UiText.GRAY;
                case NO_AVAILABLE -> UiText.RED;
                case PRESET_CONFLICT -> UiText.ORANGE;
                default -> UiText.YELLOW;
            };
            Component status = Component.translatable("autokeybind.status." + this.row.status().name().toLowerCase(java.util.Locale.ROOT));
            graphics.text(font, UiText.fit(font, status.getString(), x + w - cSt), cSt, y, color);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of();
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of();
        }
    }
}
