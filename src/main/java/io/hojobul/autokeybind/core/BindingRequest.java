package io.hojobul.autokeybind.core;

import java.util.Objects;

/** A selected key mapping that the user explicitly allowed AutoKeybind to change. */
public record BindingRequest(String mappingId, String displayName, String preferredKey) {
    public BindingRequest {
        mappingId = Objects.requireNonNull(mappingId);
        displayName = Objects.requireNonNull(displayName);
        preferredKey = Objects.requireNonNull(preferredKey).toUpperCase();
    }
}
