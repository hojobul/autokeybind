package io.hojobul.autokeybind.core;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * User choices that refine a plan: mappings that must keep their key ({@code locked}) and letters the
 * user wants to try first ({@code preferredLetters}, mapping id to a single A-Z letter).
 */
public record PlanOptions(Set<String> locked, Map<String, String> preferredLetters) {
    public static final PlanOptions NONE = new PlanOptions(Set.of(), Map.of());

    public PlanOptions {
        locked = Set.copyOf(locked);
        preferredLetters = Map.copyOf(preferredLetters);
    }

    public boolean isLocked(String mappingId) {
        return locked.contains(mappingId);
    }

    /** The user's preferred letter (upper case) if one is set and valid, else null. */
    public String preferredLetter(String mappingId) {
        return normalizeLetter(preferredLetters.get(mappingId));
    }

    /** Returns the upper-case letter for a single A-Z character, otherwise null. */
    public static String normalizeLetter(String letter) {
        if (letter == null || letter.length() != 1) return null;
        char c = Character.toUpperCase(letter.charAt(0));
        return c >= 'A' && c <= 'Z' ? String.valueOf(c).toUpperCase(Locale.ROOT) : null;
    }
}
