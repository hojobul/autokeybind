package io.hojobul.autokeybind.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static io.hojobul.autokeybind.core.PreviewPlannerTest.mod;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression tests for syntactically valid but damaged config files: a {@code null} snapshot, a
 * snapshot without entries or a {@code null} entry used to crash the restore/preset preview with a
 * NullPointerException instead of being ignored.
 */
class DamagedStoreContentTest {
    @Test
    void nullSnapshotIsDroppedInsteadOfCrashingPeekLast(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("autokeybind-backup.json");
        Files.writeString(file, "{\"version\":1,\"snapshots\":[null]}");
        BackupStore store = new BackupStore(file);
        store.load();
        assertFalse(store.hasBackup());
        assertTrue(store.peekLast().isEmpty());
        assertTrue(store.all().isEmpty());
    }

    @Test
    void snapshotWithoutEntriesIsDropped(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("autokeybind-backup.json");
        Files.writeString(file, "{\"version\":1,\"snapshots\":[{\"createdAtEpochMs\":1,\"reason\":\"apply\"}]}");
        BackupStore store = new BackupStore(file);
        store.load();
        assertFalse(store.hasBackup(), "a snapshot with no entries cannot restore anything");
    }

    @Test
    void nullEntriesAreDroppedAndTheRestOfTheSnapshotStillRestores(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("autokeybind-backup.json");
        Files.writeString(file, "{\"version\":1,\"snapshots\":[{\"createdAtEpochMs\":1,\"reason\":\"apply\","
                + "\"entries\":[null,{\"mappingId\":\"here\",\"keyName\":\"key.keyboard.b\",\"modifier\":\"NONE\"}]}]}");
        BackupStore store = new BackupStore(file);
        store.load();
        assertTrue(store.hasBackup());
        assertEquals(1, store.peekLast().orElseThrow().entries().size());

        var game = new ApplyServiceTest.FakeGame();
        game.bindings.put("here", KeySpec.plain("key.keyboard.z"));
        var result = ApplyService.restoreLast(store, game).orElseThrow();
        assertEquals(1, result.changed());
        assertEquals(KeySpec.plain("key.keyboard.b"), game.bindings.get("here"));
        assertFalse(store.hasBackup());
    }

    @Test
    void presetWithNullEntryLoadsAndPlans(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("autokeybind-presets.json");
        Files.writeString(file, "{\"version\":1,\"presets\":[{\"name\":\"p\",\"createdAtEpochMs\":1,"
                + "\"entries\":[null,{\"mappingId\":\"a\",\"keyName\":\"key.keyboard.m\",\"modifier\":\"NONE\"}]}]}");
        PresetStore store = new PresetStore(file);
        store.load();
        assertEquals(1, store.all().size());
        var preset = store.find("p").orElseThrow();
        assertEquals(1, preset.entries().size());

        var current = List.of(mod("a", "Alpha", "main", "A", KeySpec.unbound()));
        var rows = PresetPlanner.plan(current, preset, PlanOptions.NONE);
        assertEquals(1, rows.size());
        assertEquals(PreviewRow.Status.PRESET, rows.getFirst().status());
        assertEquals(0, PresetPlanner.skippedCount(current, preset));
    }
}
