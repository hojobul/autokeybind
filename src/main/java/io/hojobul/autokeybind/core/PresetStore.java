package io.hojobul.autokeybind.core;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Named presets ({@code config/autokeybind-presets.json}). A preset is the effective binding
 * (key + modifier) of a set of mappings at the time it was saved; loading one goes through the
 * normal preview / confirm / backup flow.
 */
public final class PresetStore {
    public static final int MAX_NAME_LENGTH = 40;

    public record Preset(String name, long createdAtEpochMs, List<BackupStore.Entry> entries) {}

    private static final class Data {
        int version = 1;
        List<Preset> presets = new ArrayList<>();
    }

    private final Path file;
    private Data data = new Data();

    public PresetStore(Path file) {
        this.file = file;
    }

    public Path file() { return file; }

    /**
     * A corrupt file is renamed to {@code *.corrupt-<time>} and treated as empty. A {@code null} or
     * id-less entry left in a hand-edited file is dropped, so the preset preview never crashes on it.
     */
    public void load() throws IOException {
        Data loaded = JsonFiles.read(file, Data.class);
        data = loaded == null || loaded.presets == null ? new Data() : loaded;
        data.presets.removeIf(p -> p == null || p.name() == null || p.entries() == null);
        data.presets.replaceAll(p -> new Preset(p.name(), p.createdAtEpochMs(), p.entries().stream()
                .filter(e -> e != null && e.mappingId() != null)
                .toList()));
    }

    public List<Preset> all() { return List.copyOf(data.presets); }

    public Optional<Preset> find(String name) {
        return data.presets.stream().filter(p -> p.name().equals(name)).findFirst();
    }

    /** Trims and shortens a user-entered name; empty if nothing usable is left. */
    public static String cleanName(String raw) {
        if (raw == null) return "";
        String name = raw.strip();
        return name.length() > MAX_NAME_LENGTH ? name.substring(0, MAX_NAME_LENGTH).strip() : name;
    }

    /** Adds the preset, replacing one with the same name. Rolls back in memory if writing fails. */
    public void put(Preset preset) throws IOException {
        List<Preset> before = new ArrayList<>(data.presets);
        data.presets.removeIf(p -> p.name().equals(preset.name()));
        data.presets.add(preset);
        persistOrRollback(before);
    }

    public void remove(String name) throws IOException {
        List<Preset> before = new ArrayList<>(data.presets);
        if (!data.presets.removeIf(p -> p.name().equals(name))) return;
        persistOrRollback(before);
    }

    private void persistOrRollback(List<Preset> before) throws IOException {
        try {
            JsonFiles.write(file, data);
        } catch (IOException | RuntimeException e) {
            data.presets = before;
            throw e;
        }
    }
}
