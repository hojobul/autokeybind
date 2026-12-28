package io.hojobul.autokeybind.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static io.hojobul.autokeybind.core.PreviewPlannerTest.key;
import static io.hojobul.autokeybind.core.PreviewPlannerTest.mod;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression tests for the preset conflict check: a preset entry that is already at its wanted key
 * (UNCHANGED) keeps that key, so a changed entry that wants the same key must be flagged
 * PRESET_CONFLICT no matter which of the two is listed first in the preset.
 */
class PresetUnchangedConflictTest {
    private static PreviewRow rowOf(List<PreviewRow> rows, String id) {
        return rows.stream().filter(r -> r.info().id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void changedEntryClashesWithAnUnchangedEntryWhateverThePresetOrderIs() {
        var current = List.of(
                mod("a", "Alpha", "main", "A", KeySpec.plain("key.keyboard.n")),
                mod("b", "Bravo", "main", "B", KeySpec.plain("key.keyboard.m"))); // b is already on M
        var changedFirst = new PresetStore.Preset("p", 1L, List.of(
                BackupStore.Entry.of("a", KeySpec.plain("key.keyboard.m")),
                BackupStore.Entry.of("b", KeySpec.plain("key.keyboard.m"))));
        var unchangedFirst = new PresetStore.Preset("p", 1L, List.of(
                BackupStore.Entry.of("b", KeySpec.plain("key.keyboard.m")),
                BackupStore.Entry.of("a", KeySpec.plain("key.keyboard.m"))));

        for (var preset : List.of(changedFirst, unchangedFirst)) {
            var rows = PresetPlanner.plan(current, preset, PlanOptions.NONE);
            assertEquals(PreviewRow.Status.PRESET_CONFLICT, rowOf(rows, "a").status(),
                    "a would take M, which b keeps unchanged; preset order "
                            + preset.entries().stream().map(BackupStore.Entry::mappingId).toList());
            assertEquals(PreviewRow.Status.UNCHANGED, rowOf(rows, "b").status());
            assertEquals(1, rows.stream().filter(r -> r.status() == PreviewRow.Status.PRESET_CONFLICT).count());
        }
    }

    @Test
    void twoChangedEntriesForTheSameKeyStillFlagTheLaterOneOnly() {
        var current = List.of(
                mod("a", "Alpha", "main", "A", KeySpec.plain("key.keyboard.f1")),
                mod("b", "Bravo", "main", "B", KeySpec.plain("key.keyboard.f2")));
        var preset = new PresetStore.Preset("p", 1L, List.of(
                BackupStore.Entry.of("a", KeySpec.plain("key.keyboard.k")),
                BackupStore.Entry.of("b", KeySpec.plain("key.keyboard.k"))));
        var rows = PresetPlanner.plan(current, preset, PlanOptions.NONE);
        assertEquals(PreviewRow.Status.PRESET, rowOf(rows, "a").status());
        assertEquals(PreviewRow.Status.PRESET_CONFLICT, rowOf(rows, "b").status());
    }

    @Test
    void unchangedEntryDoesNotBlockAChangedEntryOnADifferentKey() {
        var current = List.of(
                mod("a", "Alpha", "main", "A", KeySpec.plain("key.keyboard.n")),
                mod("b", "Bravo", "main", "B", KeySpec.plain("key.keyboard.m")));
        var preset = new PresetStore.Preset("p", 1L, List.of(
                BackupStore.Entry.of("a", key("M", KeyCandidate.Modifier.CTRL)),
                BackupStore.Entry.of("b", KeySpec.plain("key.keyboard.m"))));
        var rows = PresetPlanner.plan(current, preset, PlanOptions.NONE);
        assertEquals(PreviewRow.Status.PRESET, rowOf(rows, "a").status(), "Ctrl+M is a different key from plain M");
        assertEquals(PreviewRow.Status.UNCHANGED, rowOf(rows, "b").status());
    }
}
