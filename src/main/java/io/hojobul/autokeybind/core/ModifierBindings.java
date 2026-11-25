package io.hojobul.autokeybind.core;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Bindings that vanilla {@code KeyMapping} cannot represent (Ctrl/Alt/Shift + key).
 *
 * The mapping itself is left unbound in Minecraft's options; this store ({@code
 * config/autokeybind-modifiers.json}) remembers the real combination and the client
 * dispatcher honours it. An entry is only active while the mapping is still unbound, so
 * rebinding it by hand in the vanilla controls screen always wins.
 */
public final class ModifierBindings {
    public record Entry(String mappingId, String keyName, String modifier) {}

    private static final class Data {
        int version = 1;
        List<Entry> bindings = new ArrayList<>();
    }

    private final Path file;
    private final Map<String, KeySpec> bindings = new LinkedHashMap<>();

    public ModifierBindings(Path file) {
        this.file = file;
    }

    public Path file() { return file; }

    public void load() throws IOException {
        bindings.clear();
        Data data = JsonFiles.read(file, Data.class);
        if (data == null || data.bindings == null) return;
        for (Entry e : data.bindings) {
            try {
                KeyCandidate.Modifier m = KeyCandidate.Modifier.valueOf(e.modifier());
                if (m != KeyCandidate.Modifier.NONE && e.mappingId() != null && e.keyName() != null) {
                    bindings.put(e.mappingId(), new KeySpec(e.keyName(), m));
                }
            } catch (IllegalArgumentException | NullPointerException ignored) {
                // skip malformed entry
            }
        }
    }

    public void save() throws IOException {
        Data data = new Data();
        for (Map.Entry<String, KeySpec> e : bindings.entrySet()) {
            data.bindings.add(new Entry(e.getKey(), e.getValue().keyName(), e.getValue().modifier().name()));
        }
        JsonFiles.write(file, data);
    }

    public Optional<KeySpec> get(String mappingId) {
        return Optional.ofNullable(bindings.get(mappingId));
    }

    public void put(String mappingId, KeySpec spec) {
        if (spec.modifier() == KeyCandidate.Modifier.NONE) {
            bindings.remove(mappingId);
        } else {
            bindings.put(mappingId, spec);
        }
    }

    public void remove(String mappingId) {
        bindings.remove(mappingId);
    }

    public Map<String, KeySpec> all() {
        return Map.copyOf(bindings);
    }

    public boolean isEmpty() { return bindings.isEmpty(); }
}
