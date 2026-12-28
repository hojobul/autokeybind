package io.hojobul.autokeybind.core;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Persistent undo stack ({@code config/autokeybind-backup.json}).
 *
 * Every apply/reset first pushes a snapshot holding, for each mapping it is about to touch, its
 * ID and the exact previous input (vanilla key name + modifier). Restore re-applies the newest
 * snapshot and only then removes it. The newest {@value #MAX_SNAPSHOTS} snapshots are kept so
 * that applying twice can never lose the original bindings.
 */
public final class BackupStore {
    public static final int MAX_SNAPSHOTS = 10;

    public record Entry(String mappingId, String keyName, String modifier) {
        public KeySpec toSpec() {
            KeyCandidate.Modifier m;
            try {
                m = KeyCandidate.Modifier.valueOf(modifier);
            } catch (IllegalArgumentException | NullPointerException e) {
                m = KeyCandidate.Modifier.NONE;
            }
            return new KeySpec(keyName == null ? KeySpec.UNKNOWN_NAME : keyName, m);
        }

        public static Entry of(String mappingId, KeySpec spec) {
            return new Entry(mappingId, spec.keyName(), spec.modifier().name());
        }
    }

    public record Snapshot(long createdAtEpochMs, String reason, List<Entry> entries) {}

    /** On-disk shape. */
    private static final class Data {
        int version = 1;
        List<Snapshot> snapshots = new ArrayList<>();
    }

    private final Path file;
    private Data data = new Data();

    public BackupStore(Path file) {
        this.file = file;
    }

    public Path file() { return file; }

    /**
     * Loads from disk; a corrupt file is renamed to {@code *.corrupt-<time>} and treated as empty.
     * Snapshots or entries with missing content (e.g. a {@code null} left in a hand-edited file) are
     * dropped here, so the restore screen never meets a snapshot it cannot read later.
     */
    public void load() throws IOException {
        Data loaded = JsonFiles.read(file, Data.class);
        if (loaded == null || loaded.snapshots == null) {
            data = new Data();
            return;
        }
        List<Snapshot> snapshots = new ArrayList<>();
        for (Snapshot s : loaded.snapshots) {
            if (s == null || s.entries() == null) continue;
            List<Entry> entries = new ArrayList<>();
            for (Entry e : s.entries()) {
                if (e != null && e.mappingId() != null) entries.add(e);
            }
            snapshots.add(new Snapshot(s.createdAtEpochMs(), s.reason(), List.copyOf(entries)));
        }
        loaded.snapshots = snapshots;
        data = loaded;
    }

    public boolean hasBackup() { return !data.snapshots.isEmpty(); }

    public Optional<Snapshot> peekLast() {
        return data.snapshots.isEmpty() ? Optional.empty() : Optional.of(data.snapshots.getLast());
    }

    public List<Snapshot> all() { return List.copyOf(data.snapshots); }

    /** Persists the new snapshot. If writing fails, in-memory state is rolled back and the exception propagates. */
    public void push(Snapshot snapshot) throws IOException {
        List<Snapshot> before = new ArrayList<>(data.snapshots);
        data.snapshots.add(snapshot);
        while (data.snapshots.size() > MAX_SNAPSHOTS) data.snapshots.removeFirst();
        try {
            JsonFiles.write(file, data);
        } catch (IOException | RuntimeException e) {
            data.snapshots = before;
            throw e;
        }
    }

    /** Removes the newest snapshot (called only after it was restored successfully). */
    public void dropLast() throws IOException {
        if (data.snapshots.isEmpty()) return;
        List<Snapshot> before = new ArrayList<>(data.snapshots);
        data.snapshots.removeLast();
        try {
            JsonFiles.write(file, data);
        } catch (IOException | RuntimeException e) {
            data.snapshots = before;
            throw e;
        }
    }
}
