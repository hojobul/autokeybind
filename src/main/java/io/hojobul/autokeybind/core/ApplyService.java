package io.hojobul.autokeybind.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Apply / restore / reset, always in the order "write backup first, then change bindings".
 * If the backup cannot be written nothing is changed.
 */
public final class ApplyService {
    private ApplyService() {}

    public record Result(int changed, int skipped) {}

    /** Applies only rows that really change something. Unselected mappings never appear in rows. */
    public static Result apply(List<PreviewRow> rows, BackupStore backup, KeyBindingPort port) throws IOException {
        return apply(rows, backup, port, "apply");
    }

    /** {@code reason} is stored in the backup snapshot (e.g. {@code "preset:Daily"}). */
    public static Result apply(List<PreviewRow> rows, BackupStore backup, KeyBindingPort port, String reason) throws IOException {
        List<PreviewRow> todo = new ArrayList<>();
        for (PreviewRow row : rows) {
            if (row.isChange()) todo.add(row);
        }
        if (todo.isEmpty()) return new Result(0, rows.size());

        List<BackupStore.Entry> entries = new ArrayList<>();
        for (PreviewRow row : todo) {
            KeySpec before = port.current(row.info().id()).orElse(row.info().current());
            entries.add(BackupStore.Entry.of(row.info().id(), before));
        }
        backup.push(new BackupStore.Snapshot(System.currentTimeMillis(), reason, List.copyOf(entries)));

        int changed = 0;
        for (PreviewRow row : todo) {
            if (port.current(row.info().id()).isEmpty()) continue;
            port.set(row.info().id(), row.proposed());
            changed++;
        }
        port.commit();
        return new Result(changed, rows.size() - changed);
    }

    /** Manual reset: puts the given mappings back to their default key (backup first). */
    public static Result resetToDefaults(Collection<String> mappingIds, BackupStore backup, KeyBindingPort port) throws IOException {
        List<BackupStore.Entry> entries = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (String id : mappingIds) {
            Optional<KeySpec> now = port.current(id);
            Optional<KeySpec> def = port.defaultOf(id);
            if (now.isPresent() && def.isPresent() && !now.get().equals(def.get())) {
                entries.add(BackupStore.Entry.of(id, now.get()));
                ids.add(id);
            }
        }
        if (ids.isEmpty()) return new Result(0, mappingIds.size());

        backup.push(new BackupStore.Snapshot(System.currentTimeMillis(), "reset", List.copyOf(entries)));
        for (String id : ids) port.set(id, port.defaultOf(id).orElseThrow());
        port.commit();
        return new Result(ids.size(), mappingIds.size() - ids.size());
    }

    /** Restores the newest backup. Empty if there is none. The snapshot is dropped only after success. */
    public static Optional<Result> restoreLast(BackupStore backup, KeyBindingPort port) throws IOException {
        Optional<BackupStore.Snapshot> snapshot = backup.peekLast();
        if (snapshot.isEmpty()) return Optional.empty();

        int restored = 0;
        int skipped = 0;
        for (BackupStore.Entry e : snapshot.get().entries()) {
            if (port.current(e.mappingId()).isEmpty()) {
                skipped++; // mapping is gone (mod removed): nothing to restore
                continue;
            }
            port.set(e.mappingId(), e.toSpec());
            restored++;
        }
        port.commit();
        backup.dropLast();
        return Optional.of(new Result(restored, skipped));
    }
}
