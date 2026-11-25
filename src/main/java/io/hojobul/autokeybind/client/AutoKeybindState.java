package io.hojobul.autokeybind.client;

import io.hojobul.autokeybind.AutoKeybind;
import io.hojobul.autokeybind.core.AutoSettings;
import io.hojobul.autokeybind.core.BackupStore;
import io.hojobul.autokeybind.core.CategoryInfo;
import io.hojobul.autokeybind.core.MappingInfo;
import io.hojobul.autokeybind.core.ModifierBindings;
import io.hojobul.autokeybind.core.PresetPlanner;
import io.hojobul.autokeybind.core.PresetStore;
import io.hojobul.autokeybind.core.PreviewPlanner;
import io.hojobul.autokeybind.core.PreviewRow;
import io.hojobul.autokeybind.core.SelectionState;
import io.hojobul.autokeybind.core.SettingsStore;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;

/** Session state shared by the GUI and the dispatcher. Selection is intentionally not persisted: default is "nothing selected". */
public final class AutoKeybindState {
    private static AutoKeybindState instance;

    public static AutoKeybindState get() { return instance; }

    public static void init(Path configDir) {
        BackupStore backup = new BackupStore(configDir.resolve("autokeybind-backup.json"));
        ModifierBindings modifiers = new ModifierBindings(configDir.resolve("autokeybind-modifiers.json"));
        SettingsStore settings = new SettingsStore(configDir.resolve("autokeybind-settings.json"));
        PresetStore presets = new PresetStore(configDir.resolve("autokeybind-presets.json"));
        try {
            backup.load();
        } catch (IOException | RuntimeException e) {
            AutoKeybind.LOG.error("Could not read {}", backup.file(), e);
        }
        try {
            modifiers.load();
        } catch (IOException | RuntimeException e) {
            AutoKeybind.LOG.error("Could not read {}", modifiers.file(), e);
        }
        try {
            settings.load();
        } catch (IOException | RuntimeException e) {
            AutoKeybind.LOG.error("Could not read {}", settings.file(), e);
        }
        try {
            presets.load();
        } catch (IOException | RuntimeException e) {
            AutoKeybind.LOG.error("Could not read {}", presets.file(), e);
        }
        AutoSettings auto = new AutoSettings(configDir.resolve("autokeybind-auto.json"));
        try {
            auto.load();
        } catch (IOException | RuntimeException e) {
            AutoKeybind.LOG.error("Could not read {}", auto.file(), e);
        }
        instance = new AutoKeybindState(backup, modifiers, settings, presets, auto);
    }

    private final BackupStore backup;
    private final ModifierBindings modifiers;
    private final SettingsStore settings;
    private final PresetStore presets;
    private final AutoSettings auto;
    private final SelectionState selection = new SelectionState();

    /** Last preview shown to the user; apply only proceeds if a fresh plan is identical to it. */
    private List<PreviewRow> preview = List.of();
    private boolean previewShown;
    /** How the shown preview is (re)computed: from the selection, or from a loaded preset. */
    private Supplier<List<PreviewRow>> planSource = this::selectionPlan;
    private String previewReason = "apply";
    private PresetStore.Preset previewPreset;
    private Component status = Component.empty();
    private boolean statusIsError;

    private AutoKeybindState(BackupStore backup, ModifierBindings modifiers, SettingsStore settings, PresetStore presets,
                             AutoSettings auto) {
        this.backup = backup;
        this.modifiers = modifiers;
        this.settings = settings;
        this.presets = presets;
        this.auto = auto;
    }

    public AutoSettings auto() { return auto; }

    /** Saves the auto-action settings; a failure is shown in the status line instead of being swallowed. */
    public void saveAuto() {
        try {
            auto.save();
        } catch (IOException | RuntimeException e) {
            AutoKeybind.LOG.error("Could not write {}", auto.file(), e);
            setStatus(Component.translatable("autokeybind.status.error", String.valueOf(e.getMessage())), true);
        }
    }

    public BackupStore backup() { return backup; }

    public ModifierBindings modifiers() { return modifiers; }

    public SettingsStore settings() { return settings; }

    public PresetStore presets() { return presets; }

    public SelectionState selection() { return selection; }

    public McKeys keys() { return new McKeys(Minecraft.getInstance(), modifiers); }

    public List<MappingInfo> scan() {
        List<MappingInfo> all = keys().scan();
        selection.retainOnly(all);
        return all;
    }

    public List<CategoryInfo> categories() { return CategoryInfo.group(scan()); }

    private List<PreviewRow> selectionPlan() {
        return PreviewPlanner.plan(scan(), selection.selectedMappingIds(), settings.planOptions());
    }

    /** Plan for the current selection (the normal auto-assign preview). */
    public List<PreviewRow> computePlan() { return selectionPlan(); }

    /** Recomputes whatever the shown preview was built from, to detect that the game changed under it. */
    public List<PreviewRow> recompute() { return planSource.get(); }

    public String previewReason() { return previewReason; }

    /** The preset behind the shown preview, or null for an auto-assign preview. */
    public PresetStore.Preset previewPreset() { return previewPreset; }

    public List<PreviewRow> preview() { return preview; }

    public boolean previewShown() { return previewShown; }

    /** Shows an auto-assign preview of the current selection. */
    public void showPreview(List<PreviewRow> rows) {
        this.preview = List.copyOf(rows);
        this.previewShown = true;
    }

    /** Shows what loading the preset would change. Selection is not touched. */
    public void showPresetPreview(PresetStore.Preset preset) {
        this.planSource = () -> PresetPlanner.plan(scan(), preset, settings.planOptions());
        this.previewReason = "preset:" + preset.name();
        this.previewPreset = preset;
        showPreview(this.planSource.get());
    }

    public void clearPreview() {
        this.preview = List.of();
        this.previewShown = false;
        this.planSource = this::selectionPlan;
        this.previewReason = "apply";
        this.previewPreset = null;
    }

    public boolean canApply() {
        return previewShown && preview.stream().anyMatch(PreviewRow::isChange);
    }

    public Component status() { return status; }

    public boolean statusIsError() { return statusIsError; }

    public void setStatus(Component message, boolean error) {
        this.status = message;
        this.statusIsError = error;
    }

    /** Saves the settings file; a failure is shown in the status line instead of being swallowed. */
    public void saveSettings() {
        try {
            settings.save();
        } catch (IOException | RuntimeException e) {
            AutoKeybind.LOG.error("Could not write {}", settings.file(), e);
            setStatus(Component.translatable("autokeybind.status.error", String.valueOf(e.getMessage())), true);
        }
    }
}
