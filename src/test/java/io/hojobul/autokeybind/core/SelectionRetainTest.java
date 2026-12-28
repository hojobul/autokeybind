package io.hojobul.autokeybind.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static io.hojobul.autokeybind.core.PreviewPlannerTest.mod;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression tests for the audit finding on {@link SelectionState#retainOnly}: a category whose mod
 * was removed used to stay ticked (its key stayed in {@code categoryKeys}) and came back selected
 * when a mod with the same category key was installed again.
 */
class SelectionRetainTest {
    private static CategoryInfo categoryOf(List<MappingInfo> all, String ownerLabel) {
        return CategoryInfo.group(all).stream().filter(c -> c.ownerLabel().equals(ownerLabel)).findFirst().orElseThrow();
    }

    @Test
    void removedCategoryIsNotSelectedAgainWhenTheSameCategoryComesBack() {
        var alpha = List.of(
                mod("a1", "Alpha", "main", "One", KeySpec.unbound()),
                mod("a2", "Alpha", "main", "Two", KeySpec.unbound()));
        var bravo = List.of(mod("b1", "Bravo", "main", "One", KeySpec.unbound()));
        String bravoKey = categoryOf(bravo, "Bravo").key();

        var sel = new SelectionState();
        sel.selectCategory(categoryOf(alpha, "Alpha"));
        sel.selectCategory(categoryOf(bravo, "Bravo"));
        assertTrue(sel.isCategorySelected(bravoKey));

        sel.retainOnly(alpha); // the Bravo mod was removed from the game
        assertFalse(sel.isCategorySelected(bravoKey), "a category whose mod disappeared must not stay ticked");
        assertEquals(Set.of("a1", "a2"), sel.selectedMappingIds());
        assertTrue(sel.isCategorySelected(categoryOf(alpha, "Alpha").key()), "a category that still exists stays ticked");

        // The same mod (same category key) is installed again: it must start unticked, and the
        // first click has to select it instead of silently clearing a selection nobody made.
        CategoryInfo again = categoryOf(bravo, "Bravo");
        assertEquals(bravoKey, again.key());
        assertFalse(sel.isCategorySelected(again.key()));
        assertEquals(0, sel.selectedCountIn(again));

        sel.toggleCategory(again);
        assertTrue(sel.isCategorySelected(again.key()));
        assertEquals(1, sel.selectedCountIn(again));
        assertTrue(sel.isMappingSelected("b1"));
    }

    @Test
    void tickedCategoryWithEveryMappingSwitchedOffIsDroppedOnceTheModIsGone() {
        var bravo = List.of(mod("b1", "Bravo", "main", "One", KeySpec.unbound()));
        CategoryInfo b = categoryOf(bravo, "Bravo");
        var sel = new SelectionState();
        sel.toggleCategory(b);
        sel.toggleMapping("b1"); // one mapping switched off individually; the category stays ticked
        assertTrue(sel.isCategorySelected(b.key()));

        sel.retainOnly(List.of()); // the mod was removed
        assertFalse(sel.isCategorySelected(b.key()));
        assertTrue(sel.isEmpty());
    }

    @Test
    void categoryWithSomeMappingsRemovedStaysTicked() {
        var alpha = List.of(
                mod("a1", "Alpha", "main", "One", KeySpec.unbound()),
                mod("a2", "Alpha", "main", "Two", KeySpec.unbound()));
        CategoryInfo a = categoryOf(alpha, "Alpha");
        var sel = new SelectionState();
        sel.selectCategory(a);

        sel.retainOnly(List.of(alpha.getFirst())); // a2 went away but the category is still there
        assertTrue(sel.isCategorySelected(a.key()));
        assertEquals(Set.of("a1"), sel.selectedMappingIds());
    }
}
