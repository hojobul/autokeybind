package io.hojobul.autokeybind.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds keys that more than one mapping uses, across vanilla and all mods. A group made only of
 * vanilla mappings is left out: vanilla shares keys on purpose (e.g. F3+1 debug keys vs. hotbar 1)
 * and nothing in it could be changed anyway.
 */
public final class ConflictAnalyzer {
    private ConflictAnalyzer() {}

    public record Group(KeySpec key, List<MappingInfo> mappings) {}

    public static List<Group> find(List<MappingInfo> all) {
        Map<KeySpec, List<MappingInfo>> byKey = new LinkedHashMap<>();
        for (MappingInfo m : all) {
            if (m.current().isUnbound() || !m.occupiesKey()) continue;
            byKey.computeIfAbsent(m.current(), k -> new ArrayList<>()).add(m);
        }
        List<Group> groups = new ArrayList<>();
        for (Map.Entry<KeySpec, List<MappingInfo>> e : byKey.entrySet()) {
            if (e.getValue().size() < 2) continue;
            if (e.getValue().stream().allMatch(m -> m.owner().kind() == Attribution.Kind.VANILLA)) continue;
            List<MappingInfo> sorted = new ArrayList<>(e.getValue());
            sorted.sort(PreviewPlanner.displayOrder());
            groups.add(new Group(e.getKey(), List.copyOf(sorted)));
        }
        groups.sort(Comparator.comparing((Group g) -> g.key().keyName()).thenComparing(g -> g.key().modifier()));
        return List.copyOf(groups);
    }

    /**
     * IDs of the mod mappings involved in a conflict. "Unknown / shared" owners are left out, in line
     * with the rule that they are never selected in bulk; vanilla mappings are never changeable.
     */
    public static Set<String> attributedModMappings(List<Group> groups) {
        Set<String> ids = new java.util.LinkedHashSet<>();
        for (Group g : groups) {
            for (MappingInfo m : g.mappings()) {
                if (m.owner().kind() == Attribution.Kind.MOD) ids.add(m.id());
            }
        }
        return ids;
    }
}
