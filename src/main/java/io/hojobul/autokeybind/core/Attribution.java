package io.hojobul.autokeybind.core;

import java.util.Locale;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Decides which mod (if any) a key mapping can be reliably attributed to.
 *
 * Heuristic requested by the task: the category's namespace. It is only trusted when that
 * namespace is an actually loaded mod. Anything else is "unknown / shared" and is never
 * auto-selected.
 */
public final class Attribution {
    private Attribution() {}

    public enum Kind { VANILLA, MOD, UNKNOWN }

    public record Owner(Kind kind, String id) {
        public static final String UNKNOWN_ID = "?";

        public Owner {
            kind = Objects.requireNonNull(kind);
            id = Objects.requireNonNull(id);
        }

        public static Owner vanilla() { return new Owner(Kind.VANILLA, "minecraft"); }

        public static Owner unknown() { return new Owner(Kind.UNKNOWN, UNKNOWN_ID); }
    }

    public static Owner classify(String categoryNamespace, boolean vanillaMapping, Predicate<String> isLoadedMod) {
        if (vanillaMapping) return Owner.vanilla();
        String ns = categoryNamespace == null ? "" : categoryNamespace.toLowerCase(Locale.ROOT);
        // A third-party mapping that lives in a vanilla category (or in a namespace that is not a
        // loaded mod, e.g. a modpack/library namespace) cannot be attributed reliably.
        if (ns.isEmpty() || ns.equals("minecraft") || !isLoadedMod.test(ns)) return Owner.unknown();
        return new Owner(Kind.MOD, ns);
    }
}
