package io.hojobul.autokeybind.core;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * What the user explicitly allowed AutoKeybind to change. Starts empty and never selects
 * anything on its own; "unknown / shared" categories are never part of bulk selection.
 */
public final class SelectionState {
    private final Set<String> categoryKeys = new LinkedHashSet<>();
    private final Set<String> mappingIds = new LinkedHashSet<>();

    public boolean isEmpty() { return mappingIds.isEmpty(); }

    public boolean isCategorySelected(String key) { return categoryKeys.contains(key); }

    public boolean isMappingSelected(String id) { return mappingIds.contains(id); }

    public Set<String> selectedMappingIds() { return Set.copyOf(mappingIds); }

    public long selectedCountIn(CategoryInfo category) {
        return category.mappings().stream().filter(m -> mappingIds.contains(m.id())).count();
    }

    public void selectCategory(CategoryInfo category) {
        categoryKeys.add(category.key());
        for (MappingInfo m : category.mappings()) mappingIds.add(m.id());
    }

    public void deselectCategory(CategoryInfo category) {
        categoryKeys.remove(category.key());
        for (MappingInfo m : category.mappings()) mappingIds.remove(m.id());
    }

    public void toggleCategory(CategoryInfo category) {
        if (isCategorySelected(category.key())) deselectCategory(category); else selectCategory(category);
    }

    public void toggleMapping(String id) {
        if (!mappingIds.remove(id)) mappingIds.add(id);
    }

    /** Bulk selection of every attributable mod category. "Unknown / shared" is deliberately skipped. */
    public void selectAllAttributed(Collection<CategoryInfo> categories) {
        for (CategoryInfo c : categories) {
            if (!c.isUnknown()) selectCategory(c);
        }
    }

    public void clear() {
        categoryKeys.clear();
        mappingIds.clear();
    }

    /**
     * Drops selections that no longer exist (e.g. a mod was removed). Both the individual mappings
     * and the ticked categories are kept only while they are still present: a category whose mod
     * disappears must not come back ticked if a mod with the same category key is installed later.
     */
    public void retainOnly(Collection<MappingInfo> existing) {
        Set<String> ids = new LinkedHashSet<>();
        Set<String> categoryKeysStillPresent = new LinkedHashSet<>();
        for (MappingInfo m : existing) {
            ids.add(m.id());
            categoryKeysStillPresent.add(m.categoryKey());
        }
        mappingIds.retainAll(ids);
        categoryKeys.retainAll(categoryKeysStillPresent);
    }
}
