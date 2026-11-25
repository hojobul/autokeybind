package io.hojobul.autokeybind.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static io.hojobul.autokeybind.core.PreviewPlannerTest.key;
import static io.hojobul.autokeybind.core.PreviewPlannerTest.mod;
import static io.hojobul.autokeybind.core.PreviewPlannerTest.vanilla;
import static org.junit.jupiter.api.Assertions.*;

class ApplyServiceTest {
    /** In-memory game: tracks bindings, defaults and how often commit() ran. */
    static final class FakeGame implements KeyBindingPort {
        final Map<String, KeySpec> bindings = new LinkedHashMap<>();
        final Map<String, KeySpec> defaults = new LinkedHashMap<>();
        int commits;
        boolean failCommit;

        @Override public Optional<KeySpec> current(String id) { return Optional.ofNullable(bindings.get(id)); }
        @Override public Optional<KeySpec> defaultOf(String id) { return Optional.ofNullable(defaults.get(id)); }
        @Override public void set(String id, KeySpec spec) { bindings.put(id, spec); }
        @Override public void commit() throws IOException {
            if (failCommit) throw new IOException("disk full");
            commits++;
        }
    }

    private static List<MappingInfo> infos(FakeGame g, Map<String, MappingInfo> templates) {
        return templates.values().stream()
                .map(t -> new MappingInfo(t.id(), t.owner(), t.ownerLabel(), t.categoryId(), t.categoryLabel(), t.actionLabel(), g.bindings.get(t.id())))
                .toList();
    }

    @Test
    void applyWritesBackupFirstThenChangesOnlySelectedMappings(@TempDir Path dir) throws IOException {
        FakeGame game = new FakeGame();
        game.bindings.put("key.map", KeySpec.plain("key.keyboard.m"));
        game.bindings.put("key.minihud.toggle", KeySpec.unbound());
        game.bindings.put("key.other.thing", KeySpec.plain("key.keyboard.t"));

        Map<String, MappingInfo> t = new LinkedHashMap<>();
        t.put("key.map", vanilla("key.map", "key.keyboard.m"));
        t.put("key.minihud.toggle", mod("key.minihud.toggle", "MiniHUD", "main", "Toggle", KeySpec.unbound()));
        t.put("key.other.thing", mod("key.other.thing", "Other", "main", "Thing", KeySpec.plain("key.keyboard.t")));

        BackupStore backup = new BackupStore(dir.resolve("autokeybind-backup.json"));
        var rows = PreviewPlanner.plan(infos(game, t), Set.of("key.minihud.toggle"));

        var result = ApplyService.apply(rows, backup, game);

        assertEquals(1, result.changed());
        assertEquals(key("M", KeyCandidate.Modifier.CTRL), game.bindings.get("key.minihud.toggle"));
        assertEquals(KeySpec.plain("key.keyboard.m"), game.bindings.get("key.map"), "vanilla untouched");
        assertEquals(KeySpec.plain("key.keyboard.t"), game.bindings.get("key.other.thing"), "unselected mod untouched");
        assertEquals(1, game.commits);
        assertTrue(Files.exists(dir.resolve("autokeybind-backup.json")), "backup file persisted");
        assertTrue(backup.hasBackup());
    }

    @Test
    void restoreBringsBackExactPreviousBindingsIncludingModifiers(@TempDir Path dir) throws IOException {
        FakeGame game = new FakeGame();
        KeySpec originalA = KeySpec.plain("key.mouse.4");                       // non-keyboard input must survive exactly
        KeySpec originalB = key("Q", KeyCandidate.Modifier.ALT);               // a modifier binding too
        game.bindings.put("a", originalA);
        game.bindings.put("b", originalB);
        Map<String, MappingInfo> t = new LinkedHashMap<>();
        t.put("a", mod("a", "Alpha", "main", "Act", originalA));
        t.put("b", mod("b", "Bravo", "main", "Bet", originalB));

        BackupStore backup = new BackupStore(dir.resolve("autokeybind-backup.json"));
        ApplyService.apply(PreviewPlanner.plan(infos(game, t), Set.of("a", "b")), backup, game);
        assertNotEquals(originalA, game.bindings.get("a"));

        // A brand new store instance reading the same file proves the backup really persisted.
        BackupStore reloaded = new BackupStore(dir.resolve("autokeybind-backup.json"));
        reloaded.load();
        var restored = ApplyService.restoreLast(reloaded, game);

        assertTrue(restored.isPresent());
        assertEquals(2, restored.get().changed());
        assertEquals(originalA, game.bindings.get("a"));
        assertEquals(originalB, game.bindings.get("b"));
        assertFalse(reloaded.hasBackup(), "snapshot dropped after a successful restore");
        assertTrue(ApplyService.restoreLast(reloaded, game).isEmpty());
    }

    @Test
    void secondApplyDoesNotLoseTheFirstBackup(@TempDir Path dir) throws IOException {
        FakeGame game = new FakeGame();
        game.bindings.put("a", KeySpec.unbound());
        Map<String, MappingInfo> t = new LinkedHashMap<>();
        t.put("a", mod("a", "Alpha", "main", "Act", KeySpec.unbound()));
        BackupStore backup = new BackupStore(dir.resolve("b.json"));

        ApplyService.apply(PreviewPlanner.plan(infos(game, t), Set.of("a")), backup, game);
        KeySpec afterFirst = game.bindings.get("a");
        game.bindings.put("a", KeySpec.plain("key.keyboard.f9")); // user rebinds by hand
        ApplyService.apply(PreviewPlanner.plan(infos(game, t), Set.of("a")), backup, game);

        assertEquals(2, backup.all().size());
        ApplyService.restoreLast(backup, game);
        assertEquals(KeySpec.plain("key.keyboard.f9"), game.bindings.get("a"));
        ApplyService.restoreLast(backup, game);
        assertEquals(KeySpec.unbound(), game.bindings.get("a"), "second restore reaches the original state");
        assertNotNull(afterFirst);
    }

    @Test
    void failedBackupWriteChangesNothing(@TempDir Path dir) throws IOException {
        FakeGame game = new FakeGame();
        game.bindings.put("a", KeySpec.unbound());
        Map<String, MappingInfo> t = new LinkedHashMap<>();
        t.put("a", mod("a", "Alpha", "main", "Act", KeySpec.unbound()));
        // A directory where the file should be makes the atomic write fail.
        Path blocked = dir.resolve("blocked.json");
        Files.createDirectories(blocked.resolve("child"));
        BackupStore backup = new BackupStore(blocked);

        assertThrows(IOException.class,
                () -> ApplyService.apply(PreviewPlanner.plan(infos(game, t), Set.of("a")), backup, game));
        assertEquals(KeySpec.unbound(), game.bindings.get("a"));
        assertFalse(backup.hasBackup());
        assertEquals(0, game.commits);
    }

    @Test
    void restoreSkipsMappingsThatNoLongerExist(@TempDir Path dir) throws IOException {
        FakeGame game = new FakeGame();
        BackupStore backup = new BackupStore(dir.resolve("b.json"));
        backup.push(new BackupStore.Snapshot(1L, "apply", List.of(
                BackupStore.Entry.of("gone", KeySpec.plain("key.keyboard.a")),
                BackupStore.Entry.of("here", KeySpec.plain("key.keyboard.b")))));
        game.bindings.put("here", KeySpec.plain("key.keyboard.z"));

        var r = ApplyService.restoreLast(backup, game).orElseThrow();
        assertEquals(1, r.changed());
        assertEquals(1, r.skipped());
        assertEquals(KeySpec.plain("key.keyboard.b"), game.bindings.get("here"));
        assertFalse(game.bindings.containsKey("gone"));
    }

    @Test
    void manualResetRestoresDefaultsOnlyForGivenIdsAndIsUndoable(@TempDir Path dir) throws IOException {
        FakeGame game = new FakeGame();
        game.bindings.put("a", key("M", KeyCandidate.Modifier.CTRL));
        game.defaults.put("a", KeySpec.plain("key.keyboard.k"));
        game.bindings.put("b", KeySpec.plain("key.keyboard.x"));
        game.defaults.put("b", KeySpec.plain("key.keyboard.y"));
        BackupStore backup = new BackupStore(dir.resolve("b.json"));

        var r = ApplyService.resetToDefaults(List.of("a"), backup, game);

        assertEquals(1, r.changed());
        assertEquals(KeySpec.plain("key.keyboard.k"), game.bindings.get("a"));
        assertEquals(KeySpec.plain("key.keyboard.x"), game.bindings.get("b"), "b was not in the list");
        ApplyService.restoreLast(backup, game);
        assertEquals(key("M", KeyCandidate.Modifier.CTRL), game.bindings.get("a"));
    }

    @Test
    void corruptBackupFileIsMovedAsideNotOverwritten(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("autokeybind-backup.json");
        Files.writeString(file, "{ this is not json");
        BackupStore backup = new BackupStore(file);
        backup.load();
        assertFalse(backup.hasBackup());
        try (var files = Files.list(dir)) {
            assertTrue(files.anyMatch(p -> p.getFileName().toString().contains(".corrupt-")),
                    "the unreadable file is kept for the user instead of being deleted");
        }
    }

    @Test
    void modifierBindingsRoundTripThroughDisk(@TempDir Path dir) throws IOException {
        ModifierBindings store = new ModifierBindings(dir.resolve("m.json"));
        store.put("a", key("M", KeyCandidate.Modifier.SHIFT));
        store.put("plain", KeySpec.plain("key.keyboard.k")); // plain specs are not modifier bindings
        store.save();

        ModifierBindings loaded = new ModifierBindings(dir.resolve("m.json"));
        loaded.load();
        assertEquals(Optional.of(key("M", KeyCandidate.Modifier.SHIFT)), loaded.get("a"));
        assertTrue(loaded.get("plain").isEmpty());
    }
}
