package io.hojobul.autokeybind.core;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Exact, Minecraft-independent representation of "what a mapping is bound to":
 * the vanilla input name (e.g. {@code key.keyboard.m}, {@code key.mouse.left}) plus an
 * optional modifier that AutoKeybind's own dispatcher enforces.
 */
public record KeySpec(String keyName, KeyCandidate.Modifier modifier) {
    public static final String UNKNOWN_NAME = "key.keyboard.unknown";
    private static final String KEYBOARD_PREFIX = "key.keyboard.";

    public KeySpec {
        keyName = Objects.requireNonNull(keyName, "keyName");
        modifier = Objects.requireNonNull(modifier, "modifier");
    }

    public static KeySpec unbound() {
        return new KeySpec(UNKNOWN_NAME, KeyCandidate.Modifier.NONE);
    }

    public static KeySpec plain(String keyName) {
        return new KeySpec(keyName, KeyCandidate.Modifier.NONE);
    }

    /** Converts an allocator result (letter + modifier) to a spec. */
    public static KeySpec of(KeyCandidate candidate) {
        return new KeySpec(KEYBOARD_PREFIX + candidate.key().toLowerCase(Locale.ROOT), candidate.modifier());
    }

    public boolean isUnbound() {
        return UNKNOWN_NAME.equals(keyName);
    }

    /**
     * The allocator only ever hands out letters A-Z, so only letter bindings can collide with
     * its candidates. Everything else (F-keys, mouse, space, ...) can never be picked by it.
     */
    public Optional<KeyCandidate> toCandidate() {
        if (!keyName.startsWith(KEYBOARD_PREFIX)) return Optional.empty();
        String rest = keyName.substring(KEYBOARD_PREFIX.length());
        if (rest.length() == 1 && rest.charAt(0) >= 'a' && rest.charAt(0) <= 'z') {
            return Optional.of(new KeyCandidate(rest, modifier));
        }
        return Optional.empty();
    }
}
