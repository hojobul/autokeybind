package io.hojobul.autokeybind.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A selectable group: one category of one (attributed) mod, or an "unknown / shared" category. */
public record CategoryInfo(String key, Attribution.Owner owner, String ownerLabel, String categoryLabel,
                           List<MappingInfo> mappings) {

    public boolean isUnknown() {
        return owner.kind() == Attribution.Kind.UNKNOWN;
    }

    /**
     * Groups non-vanilla mappings by category. Vanilla mappings are never offered for
     * selection (they only ever count as occupied). Mods first, "unknown / shared" last.
     */
    public static List<CategoryInfo> group(List<MappingInfo> all) {
        Map<String, List<MappingInfo>> byKey = new LinkedHashMap<>();
        for (MappingInfo m : all) {
            if (m.owner().kind() == Attribution.Kind.VANILLA) continue;
            byKey.computeIfAbsent(m.categoryKey(), k -> new ArrayList<>()).add(m);
        }
        List<CategoryInfo> result = new ArrayList<>();
        for (Map.Entry<String, List<MappingInfo>> e : byKey.entrySet()) {
            List<MappingInfo> list = new ArrayList<>(e.getValue());
            list.sort(Comparator.comparing(MappingInfo::actionLabel).thenComparing(MappingInfo::id));
            MappingInfo first = list.getFirst();
            result.add(new CategoryInfo(e.getKey(), first.owner(), first.ownerLabel(), first.categoryLabel(), List.copyOf(list)));
        }
        result.sort(Comparator
                .comparing((CategoryInfo c) -> c.owner().kind() == Attribution.Kind.UNKNOWN)
                .thenComparing(CategoryInfo::ownerLabel, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(CategoryInfo::categoryLabel, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(CategoryInfo::key));
        return List.copyOf(result);
    }
}
