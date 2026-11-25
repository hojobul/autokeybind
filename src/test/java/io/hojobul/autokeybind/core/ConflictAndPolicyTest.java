package io.hojobul.autokeybind.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static io.hojobul.autokeybind.core.PreviewPlannerTest.key;
import static io.hojobul.autokeybind.core.PreviewPlannerTest.mod;
import static io.hojobul.autokeybind.core.PreviewPlannerTest.vanilla;
import static org.junit.jupiter.api.Assertions.*;

class ConflictAndPolicyTest {
    private static MappingInfo unknown(String id, KeySpec current) {
        return new MappingInfo(id, Attribution.Owner.unknown(), "Unknown / shared", "minecraft:misc", "Misc", id, current);
    }

    @Test
    void findsKeysUsedByMoreThanOneMappingAcrossVanillaAndMods() {
        var groups = ConflictAnalyzer.find(List.of(
                vanilla("v", "key.keyboard.m"),
                mod("a", "Alpha", "main", "A", KeySpec.plain("key.keyboard.m")),
                mod("b", "Bravo", "main", "B", KeySpec.plain("key.keyboard.k")),
                mod("c", "Charlie", "main", "C", KeySpec.unbound()),
                mod("d", "Delta", "main", "D", KeySpec.unbound())));
        assertEquals(1, groups.size());
        assertEquals(KeySpec.plain("key.keyboard.m"), groups.getFirst().key());
        assertEquals(List.of("a", "v"), groups.getFirst().mappings().stream().map(MappingInfo::id).sorted().toList());
    }

    @Test
    void groupsMadeOnlyOfVanillaMappingsAreNotReported() {
        var groups = ConflictAnalyzer.find(List.of(
                vanilla("v1", "key.keyboard.1"),
                vanilla("v2", "key.keyboard.1"),
                mod("a", "Alpha", "main", "A", KeySpec.plain("key.keyboard.k"))));
        assertTrue(groups.isEmpty());
    }

    @Test
    void plainAndModifierVersionsOfTheSameLetterAreDifferentKeys() {
        var groups = ConflictAnalyzer.find(List.of(
                mod("a", "Alpha", "main", "A", KeySpec.plain("key.keyboard.m")),
                mod("b", "Bravo", "main", "B", key("M", KeyCandidate.Modifier.CTRL))));
        assertTrue(groups.isEmpty());
    }

    @Test
    void identicalModifierCombosConflict() {
        var groups = ConflictAnalyzer.find(List.of(
                mod("a", "Alpha", "main", "A", key("M", KeyCandidate.Modifier.ALT)),
                mod("b", "Bravo", "main", "B", key("M", KeyCandidate.Modifier.ALT))));
        assertEquals(1, groups.size());
    }

    @Test
    void bulkConflictSelectionTakesOnlyAttributedModMappings() {
        var groups = ConflictAnalyzer.find(List.of(
                vanilla("v", "key.keyboard.m"),
                unknown("u", KeySpec.plain("key.keyboard.m")),
                mod("a", "Alpha", "main", "A", KeySpec.plain("key.keyboard.m"))));
        assertEquals(Set.of("a"), ConflictAnalyzer.attributedModMappings(groups));
    }

    @Test
    void noConflictsMeansNoGroups() {
        assertTrue(ConflictAnalyzer.find(List.of(
                vanilla("v", "key.keyboard.m"),
                mod("a", "Alpha", "main", "A", KeySpec.plain("key.keyboard.k")))).isEmpty());
    }

    @Test
    void inGameWithNoScreenIsAlwaysAllowed() {
        assertTrue(DispatchPolicy.allowed(true, false, false, false, false));
        assertTrue(DispatchPolicy.allowed(true, false, true, false, true));
    }

    @Test
    void menusAreOffUnlessTheOptionIsEnabled() {
        assertFalse(DispatchPolicy.allowed(true, true, false, true, false));
        assertTrue(DispatchPolicy.allowed(true, true, true, true, false));
    }

    @Test
    void neverInTextInputsNonContainerScreensOrWithoutAWorld() {
        assertFalse(DispatchPolicy.allowed(true, true, true, true, true), "text field focused (anvil name, search box)");
        assertFalse(DispatchPolicy.allowed(true, true, true, false, false), "chat, sign/book editors, controls screens");
        assertFalse(DispatchPolicy.allowed(false, true, true, true, false), "no world loaded");
    }
}
