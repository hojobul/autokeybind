package io.hojobul.autokeybind.core;

import java.io.IOException;
import java.util.Optional;

/**
 * The only thing {@link ApplyService} needs from the game. The Minecraft adapter implements it;
 * tests use an in-memory fake.
 */
public interface KeyBindingPort {
    /** Effective binding, or empty if the mapping no longer exists (e.g. its mod was removed). */
    Optional<KeySpec> current(String mappingId);

    Optional<KeySpec> defaultOf(String mappingId);

    /** Rebinds exactly one mapping. Must not touch any other mapping. */
    void set(String mappingId, KeySpec spec);

    /** Persists everything (Minecraft options + modifier bindings). */
    void commit() throws IOException;
}
