package io.hojobul.autokeybind.core;

import java.util.Locale;
import java.util.Objects;

/** A logical key assignment; the Minecraft adapter translates it to SDL key input. */
public record KeyCandidate(String key, Modifier modifier) {
    public KeyCandidate {
        key = Objects.requireNonNull(key, "key").toUpperCase(Locale.ROOT);
        modifier = Objects.requireNonNull(modifier, "modifier");
    }

    public enum Modifier {
        NONE, CTRL, ALT, SHIFT
    }

    @Override
    public String toString() {
        return modifier == Modifier.NONE ? key : modifier.name() + " + " + key;
    }
}
