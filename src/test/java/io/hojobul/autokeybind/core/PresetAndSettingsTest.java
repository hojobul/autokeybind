package io.hojobul.autokeybind.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.hojobul.autokeybind.core.PreviewPlannerTest.key;
import static io.hojobul.autokeybind.core.PreviewPlannerTest.mod;
import static io.hojobul.autokeybind.core.PreviewPlannerTest.vanilla;
import static org.junit.jupiter.api.Assertions.*;

class PresetAndSettingsTest {
    private static PreviewRow rowOf(List<PreviewRow> rows, String id) {
        return rows.stream().filter(r -> r.info().id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void captureStoresEffectiveBindingsOfNonVanillaMappingsOnly() {
        var all = List.of(
                vanilla("v", "key.keyboard.k"),
                mod("a", "Alpha", "main", "A", key("M", KeyCandidate.Modifier.CTRL)),
                mod("b", "Bravo", "main", "B", KeySpec.plain("key.keyboard.f9")),
                mod("c", "Charlie", "main", "C", KeySpec.unbound()));
        var preset = PresetPlanner.capture("Daily", 5L, all, Set.of("v", "a", "c"));

        assertEquals(List.of("a", "c"), preset.entries().stream().map(BackupStore.Entry::mappingId).toList());
        assertEquals(key("M", KeyCandidate.Modifier.CTRL), preset.entries().getFirst().toSpec());
        assertTrue(preset.entries().getLast().toSpec().isUnbound());
    }

    @Test
    void loadingAPresetProducesPreviewRowsAndSkipsMissingAndVanilla() {
        var current = List.of(
                vanilla("v", "key.keyboard.k"),
                mod("a", "Alpha", "main", "A", KeySpec.unbound()));
        var preset = new PresetStore.Preset("p", 1L, List.of(
                BackupStore.Entry.of("a", key("M", KeyCandidate.Modifier.ALT)),
                BackupStore.Entry.of("gone", KeySpec.plain("key.keyboard.z")),
                BackupStore.Entry.of("v", KeySpec.plain("key.keyboard.j"))));

        var rows = PresetPlanner.plan(current, preset, PlanOptions.NONE);
        assertEquals(1, rows.size());
        assertEquals(PreviewRow.Status.PRESET, rows.getFirst().status());
        assertTrue(rows.getFirst().isChange());
        assertEquals(2, PresetPlanner.skippedCount(current, preset), "one removed mod + one vanilla entry");
    }

    @Test
    void keyUsedByAnUntouchedMappingIsFlaggedAsConflict() {
        var current = List.of(
                vanilla("v", "key.keyboard.m"),
                mod("a", "Alpha", "main", "A", KeySpec.unbound()));
        var preset = new PresetStore.Preset("p", 1L, List.of(BackupStore.Entry.of("a", KeySpec.plain("key.keyboard.m"))));
        assertEquals(PreviewRow.Status.PRESET_CONFLICT, PresetPlanner.plan(current, preset, PlanOptions.NONE).getFirst().status());
    }

    @Test
    void twoPresetEntriesWithTheSameKeyConflictButSwappingDoesNot() {
        var current = List.of(
                mod("a", "Alpha", "main", "A", KeySpec.plain("key.keyboard.m")),
                mod("b", "Bravo", "main", "B", KeySpec.plain("key.keyboard.n")));
        var swap = new PresetStore.Preset("swap", 1L, List.of(
                BackupStore.Entry.of("a", KeySpec.plain("key.keyboard.n")),
                BackupStore.Entry.of("b", KeySpec.plain("key.keyboard.m"))));
        assertTrue(PresetPlanner.plan(current, swap, PlanOptions.NONE).stream()
                .allMatch(r -> r.status() == PreviewRow.Status.PRESET), "keys are only exchanged inside the preset");

        var clash = new PresetStore.Preset("clash", 1L, List.of(
                BackupStore.Entry.of("a", KeySpec.plain("key.keyboard.k")),
                BackupStore.Entry.of("b", KeySpec.plain("key.keyboard.k"))));
        var rows = PresetPlanner.plan(current, clash, PlanOptions.NONE);
        assertEquals(PreviewRow.Status.PRESET, rowOf(rows, "a").status());
        assertEquals(PreviewRow.Status.PRESET_CONFLICT, rowOf(rows, "b").status());
    }

    @Test
    void presetKeepsLockedMappingsAndMarksUnchangedOnes() {
        var current = List.of(
                mod("a", "Alpha", "main", "A", KeySpec.plain("key.keyboard.f1")),
                mod("b", "Bravo", "main", "B", KeySpec.plain("key.keyboard.f2")));
        var preset = new PresetStore.Preset("p", 1L, List.of(
                BackupStore.Entry.of("a", KeySpec.plain("key.keyboard.k")),
                BackupStore.Entry.of("b", KeySpec.plain("key.keyboard.f2"))));
        var rows = PresetPlanner.plan(current, preset, new PlanOptions(Set.of("a"), Map.of()));
        assertEquals(PreviewRow.Status.LOCKED, rowOf(rows, "a").status());
        assertEquals(PreviewRow.Status.UNCHANGED, rowOf(rows, "b").status());
        assertTrue(rows.stream().noneMatch(PreviewRow::isChange));
    }

    /** Preset load goes through the same backup-first apply and can be undone. */
    @Test
    void applyingAPresetWritesABackupAndIsUndoable(@TempDir Path dir) throws IOException {
        var game = new ApplyServiceTest.FakeGame();
        game.bindings.put("a", KeySpec.unbound());
        game.bindings.put("b", key("Q", KeyCandidate.Modifier.SHIFT));
        Map<String, MappingInfo> t = new LinkedHashMap<>();
        t.put("a", mod("a", "Alpha", "main", "A", KeySpec.unbound()));
        t.put("b", mod("b", "Bravo", "main", "B", key("Q", KeyCandidate.Modifier.SHIFT)));
        var preset = new PresetStore.Preset("Daily", 1L, List.of(
                BackupStore.Entry.of("a", key("M", KeyCandidate.Modifier.CTRL)),
                BackupStore.Entry.of("b", KeySpec.plain("key.keyboard.k"))));
        var all = t.values().stream()
                .map(i -> new MappingInfo(i.id(), i.owner(), i.ownerLabel(), i.categoryId(), i.categoryLabel(), i.actionLabel(), game.bindings.get(i.id())))
                .toList();

        BackupStore backup = new BackupStore(dir.resolve("b.json"));
        var result = ApplyService.apply(PresetPlanner.plan(all, preset, PlanOptions.NONE), backup, game, "preset:Daily");

        assertEquals(2, result.changed());
        assertEquals("preset:Daily", backup.peekLast().orElseThrow().reason());
        assertEquals(key("M", KeyCandidate.Modifier.CTRL), game.bindings.get("a"));

        ApplyService.restoreLast(backup, game);
        assertEquals(KeySpec.unbound(), game.bindings.get("a"));
        assertEquals(key("Q", KeyCandidate.Modifier.SHIFT), game.bindings.get("b"));
    }

    @Test
    void presetStoreRoundTripsReplacesRemovesAndKeepsCorruptFiles(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("presets.json");
        PresetStore store = new PresetStore(file);
        store.put(new PresetStore.Preset("one", 1L, List.of(BackupStore.Entry.of("a", key("M", KeyCandidate.Modifier.ALT)))));
        store.put(new PresetStore.Preset("two", 2L, List.of()));
        store.put(new PresetStore.Preset("one", 3L, List.of(BackupStore.Entry.of("a", KeySpec.plain("key.keyboard.f9")))));

        PresetStore reloaded = new PresetStore(file);
        reloaded.load();
        assertEquals(2, reloaded.all().size());
        assertEquals(3L, reloaded.find("one").orElseThrow().createdAtEpochMs(), "same name replaces");
        assertEquals(KeySpec.plain("key.keyboard.f9"), reloaded.find("one").orElseThrow().entries().getFirst().toSpec());

        reloaded.remove("two");
        PresetStore again = new PresetStore(file);
        again.load();
        assertEquals(List.of("one"), again.all().stream().map(PresetStore.Preset::name).toList());

        Files.writeString(file, "not json {");
        PresetStore broken = new PresetStore(file);
        broken.load();
        assertTrue(broken.all().isEmpty());
        try (var files = Files.list(dir)) {
            assertTrue(files.anyMatch(p -> p.getFileName().toString().contains(".corrupt-")));
        }
    }

    @Test
    void presetStoreRollsBackWhenTheWriteFails(@TempDir Path dir) throws IOException {
        Path blocked = dir.resolve("blocked.json");
        Files.createDirectories(blocked.resolve("child"));
        PresetStore store = new PresetStore(blocked);
        assertThrows(IOException.class, () -> store.put(new PresetStore.Preset("x", 1L, List.of())));
        assertTrue(store.all().isEmpty());
    }

    @Test
    void presetNamesAreTrimmedAndShortened() {
        assertEquals("abc", PresetStore.cleanName("  abc  "));
        assertEquals("", PresetStore.cleanName("   "));
        assertEquals("", PresetStore.cleanName(null));
        assertEquals(PresetStore.MAX_NAME_LENGTH, PresetStore.cleanName("x".repeat(100)).length());
    }

    @Test
    void settingsRoundTripAndDefaultToSafeValues(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("settings.json");
        SettingsStore fresh = new SettingsStore(file);
        fresh.load();
        assertFalse(fresh.modifiersInMenus(), "menu dispatch is off by default");
        assertFalse(fresh.isLocked("a"));

        fresh.setLocked("a", true);
        fresh.setPreferredLetter("b", "q");
        fresh.setPreferredLetter("c", "1"); // invalid: ignored
        fresh.setModifiersInMenus(true);
        fresh.save();

        SettingsStore loaded = new SettingsStore(file);
        loaded.load();
        assertTrue(loaded.isLocked("a"));
        assertEquals("Q", loaded.preferredLetter("b").orElseThrow());
        assertTrue(loaded.preferredLetter("c").isEmpty());
        assertTrue(loaded.modifiersInMenus());
        assertTrue(loaded.planOptions().isLocked("a"));
        assertEquals("Q", loaded.planOptions().preferredLetter("b"));

        loaded.setLocked("a", false);
        loaded.setPreferredLetter("b", null);
        assertFalse(loaded.isLocked("a"));
        assertTrue(loaded.preferredLetter("b").isEmpty());
    }
}
