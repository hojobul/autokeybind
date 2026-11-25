package io.hojobul.autokeybind.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static io.hojobul.autokeybind.core.PreviewPlannerTest.mod;
import static io.hojobul.autokeybind.core.PreviewPlannerTest.vanilla;
import static org.junit.jupiter.api.Assertions.*;

class AttributionAndSelectionTest {
    private static final Set<String> LOADED = Set.of("minihud", "examplemod");

    @Test
    void vanillaMappingsAreVanillaEvenInMinecraftCategories() {
        assertEquals(Attribution.Kind.VANILLA, Attribution.classify("minecraft", true, LOADED::contains).kind());
    }

    @Test
    void loadedModNamespaceIsAttributed() {
        var owner = Attribution.classify("minihud", false, LOADED::contains);
        assertEquals(Attribution.Kind.MOD, owner.kind());
        assertEquals("minihud", owner.id());
    }

    @Test
    void thirdPartyMappingInAVanillaCategoryIsUnknown() {
        assertEquals(Attribution.Kind.UNKNOWN, Attribution.classify("minecraft", false, LOADED::contains).kind());
    }

    @Test
    void namespaceThatIsNotALoadedModIsUnknown() {
        assertEquals(Attribution.Kind.UNKNOWN, Attribution.classify("somelibrary", false, LOADED::contains).kind());
        assertEquals(Attribution.Kind.UNKNOWN, Attribution.classify("", false, LOADED::contains).kind());
    }

    @Test
    void nothingIsSelectedByDefault() {
        assertTrue(new SelectionState().isEmpty());
    }

    @Test
    void groupingExcludesVanillaAndPutsUnknownLast() {
        var unknown = new MappingInfo("u", Attribution.Owner.unknown(), "Unknown / shared", "minecraft:misc", "Misc", "Thing", KeySpec.unbound());
        var all = List.of(
                unknown,
                vanilla("key.jump", "key.keyboard.space"),
                mod("a", "Zeta", "main", "A", KeySpec.unbound()),
                mod("b", "Alpha", "main", "B", KeySpec.unbound()));
        var groups = CategoryInfo.group(all);
        assertEquals(3, groups.size());
        assertEquals("Alpha", groups.get(0).ownerLabel());
        assertEquals("Zeta", groups.get(1).ownerLabel());
        assertTrue(groups.get(2).isUnknown());
    }

    @Test
    void bulkSelectionNeverIncludesUnknownCategories() {
        var unknown = new MappingInfo("u", Attribution.Owner.unknown(), "Unknown / shared", "minecraft:misc", "Misc", "Thing", KeySpec.unbound());
        var groups = CategoryInfo.group(List.of(unknown, mod("a", "Alpha", "main", "A", KeySpec.unbound())));
        var sel = new SelectionState();
        sel.selectAllAttributed(groups);
        assertTrue(sel.isMappingSelected("a"));
        assertFalse(sel.isMappingSelected("u"), "unknown / shared is never auto-selected");
    }

    @Test
    void unknownCategoryCanStillBeChosenExplicitlyAndMappingsToggled() {
        var unknown = new MappingInfo("u", Attribution.Owner.unknown(), "Unknown / shared", "minecraft:misc", "Misc", "Thing", KeySpec.unbound());
        var group = CategoryInfo.group(List.of(unknown)).getFirst();
        var sel = new SelectionState();
        sel.toggleCategory(group);
        assertTrue(sel.isMappingSelected("u"));
        sel.toggleMapping("u");
        assertFalse(sel.isMappingSelected("u"));
        assertEquals(0, sel.selectedCountIn(group));
    }

    @Test
    void selectionDropsMappingsThatDisappeared() {
        var a = mod("a", "Alpha", "main", "A", KeySpec.unbound());
        var sel = new SelectionState();
        sel.toggleMapping("a");
        sel.toggleMapping("gone");
        sel.retainOnly(List.of(a));
        assertEquals(Set.of("a"), sel.selectedMappingIds());
    }
}
