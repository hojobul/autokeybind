package io.hojobul.autokeybind.core;

import java.util.*;

/**
 * Deterministic allocator.
 *
 * Collision policy selected by the user:
 *   plain key -> Ctrl+key -> Alt+key -> Shift+key
 *
 * Existing bindings are passed in as occupied candidates. The engine never
 * changes them; callers must pass only mappings explicitly selected by the user.
 */
public final class AutoAssignEngine {
    private static final List<KeyCandidate.Modifier> MODIFIER_ORDER = List.of(
            KeyCandidate.Modifier.NONE,
            KeyCandidate.Modifier.CTRL,
            KeyCandidate.Modifier.ALT,
            KeyCandidate.Modifier.SHIFT
    );

    private static final List<String> FALLBACK_KEYS = List.of(
            "A","B","C","D","E","F","G","H","I","J","K","L","M",
            "N","O","P","Q","R","S","T","U","V","W","X","Y","Z"
    );

    public List<Assignment> assign(List<BindingRequest> selected,
                                   Collection<KeyCandidate> occupiedByUnselected) {
        Set<KeyCandidate> occupied = new HashSet<>(occupiedByUnselected);
        List<Assignment> result = new ArrayList<>();

        for (BindingRequest request : selected) {
            List<String> keys = candidateKeys(request);
            KeyCandidate chosen = null;

            outer:
            for (String key : keys) {
                for (KeyCandidate.Modifier modifier : MODIFIER_ORDER) {
                    KeyCandidate candidate = new KeyCandidate(key, modifier);
                    if (!occupied.contains(candidate)) {
                        chosen = candidate;
                        occupied.add(candidate);
                        break outer;
                    }
                }
            }

            result.add(new Assignment(
                    request,
                    chosen,
                    chosen == null ? Assignment.Status.NO_AVAILABLE_COMBINATION : Assignment.Status.ASSIGNED
            ));
        }
        return List.copyOf(result);
    }

    private List<String> candidateKeys(BindingRequest request) {
        LinkedHashSet<String> keys = new LinkedHashSet<>();
        String name = request.displayName().replaceAll("[^A-Za-z]", "").toUpperCase(Locale.ROOT);

        // Prefer the initial, then subsequent letters of the display name.
        for (char c : name.toCharArray()) keys.add(String.valueOf(c));

        // Then use the mapping translation/id as a deterministic fallback.
        String id = request.mappingId().replaceAll("[^A-Za-z]", "").toUpperCase(Locale.ROOT);
        for (char c : id.toCharArray()) keys.add(String.valueOf(c));

        keys.addAll(FALLBACK_KEYS);
        return new ArrayList<>(keys);
    }
}
