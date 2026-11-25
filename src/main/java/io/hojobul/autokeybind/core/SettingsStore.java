package io.hojobul.autokeybind.core;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Persistent user choices ({@code config/autokeybind-settings.json}): locked mappings, preferred
 * letters, and whether modifier combos may also fire from inventory-like menus (off by default).
 * The mod selection itself is deliberately never stored: a new session starts with nothing selected.
 */
public final class SettingsStore {
    private static final class Data {
        int version = 1;
        List<String> locked = new ArrayList<>();
        Map<String, String> preferredLetters = new LinkedHashMap<>();
        boolean modifiersInMenus = false;
    }

    private final Path file;
    private final Set<String> locked = new LinkedHashSet<>();
    private final Map<String, String> preferred = new LinkedHashMap<>();
    private boolean modifiersInMenus;

    public SettingsStore(Path file) {
        this.file = file;
    }

    public Path file() { return file; }

    public void load() throws IOException {
        locked.clear();
        preferred.clear();
        modifiersInMenus = false;
        Data data = JsonFiles.read(file, Data.class);
        if (data == null) return;
        if (data.locked != null) {
            for (String id : data.locked) if (id != null && !id.isBlank()) locked.add(id);
        }
        if (data.preferredLetters != null) {
            data.preferredLetters.forEach((id, letter) -> {
                String normalized = PlanOptions.normalizeLetter(letter);
                if (id != null && normalized != null) preferred.put(id, normalized);
            });
        }
        modifiersInMenus = data.modifiersInMenus;
    }

    public void save() throws IOException {
        Data data = new Data();
        data.locked = new ArrayList<>(locked);
        data.preferredLetters = new LinkedHashMap<>(preferred);
        data.modifiersInMenus = modifiersInMenus;
        JsonFiles.write(file, data);
    }

    public boolean isLocked(String mappingId) { return locked.contains(mappingId); }

    public void setLocked(String mappingId, boolean value) {
        if (value) locked.add(mappingId); else locked.remove(mappingId);
    }

    public Optional<String> preferredLetter(String mappingId) {
        return Optional.ofNullable(preferred.get(mappingId));
    }

    /** Sets the preferred letter; a null or invalid value clears it. */
    public void setPreferredLetter(String mappingId, String letter) {
        String normalized = PlanOptions.normalizeLetter(letter);
        if (normalized == null) preferred.remove(mappingId); else preferred.put(mappingId, normalized);
    }

    public boolean modifiersInMenus() { return modifiersInMenus; }

    public void setModifiersInMenus(boolean value) { modifiersInMenus = value; }

    public PlanOptions planOptions() {
        return new PlanOptions(locked, preferred);
    }
}
