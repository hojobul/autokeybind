package io.hojobul.autokeybind.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Preview for loading a preset. Only mappings that exist now, are not vanilla and are not locked
 * are rebound. A key that another (untouched) mapping already uses, or that two preset entries
 * share, is flagged {@link PreviewRow.Status#PRESET_CONFLICT} so the user sees it before applying.
 */
public final class PresetPlanner {
    private PresetPlanner() {}

    public static List<PreviewRow> plan(List<MappingInfo> all, PresetStore.Preset preset, PlanOptions options) {
        Map<String, MappingInfo> byId = new HashMap<>();
        for (MappingInfo m : all) byId.put(m.id(), m);

        // Last entry wins if a hand-edited file lists a mapping twice.
        Map<String, KeySpec> wanted = new LinkedHashMap<>();
        for (BackupStore.Entry e : preset.entries()) {
            MappingInfo info = byId.get(e.mappingId());
            if (info != null && info.owner().kind() != Attribution.Kind.VANILLA) wanted.put(e.mappingId(), e.toSpec());
        }

        Set<String> rebound = new HashSet<>();
        for (String id : wanted.keySet()) if (!options.isLocked(id)) rebound.add(id);

        Set<KeySpec> occupied = new HashSet<>();
        for (MappingInfo m : all) {
            if (!rebound.contains(m.id()) && m.occupiesKey() && !m.current().isUnbound()) occupied.add(m.current());
        }

        List<PreviewRow> rows = new ArrayList<>();
        Set<KeySpec> usedByPreset = new HashSet<>();
        // A preset entry that is already at its wanted key stays there, so it holds that key before
        // any other entry is looked at: a changed entry wanting the same key clashes with it whatever
        // order the entries are listed in.
        for (Map.Entry<String, KeySpec> w : wanted.entrySet()) {
            MappingInfo info = byId.get(w.getKey());
            KeySpec spec = w.getValue();
            if (!options.isLocked(info.id()) && !spec.isUnbound() && spec.equals(info.current())) usedByPreset.add(spec);
        }
        for (Map.Entry<String, KeySpec> w : wanted.entrySet()) {
            MappingInfo info = byId.get(w.getKey());
            KeySpec spec = w.getValue();
            if (options.isLocked(info.id())) {
                rows.add(new PreviewRow(info, info.current(), PreviewRow.Status.LOCKED));
                continue;
            }
            boolean unchanged = spec.equals(info.current());
            boolean taken = !spec.isUnbound() && (occupied.contains(spec) || (!unchanged && !usedByPreset.add(spec)));
            PreviewRow.Status status;
            if (unchanged) status = PreviewRow.Status.UNCHANGED;
            else status = taken ? PreviewRow.Status.PRESET_CONFLICT : PreviewRow.Status.PRESET;
            rows.add(new PreviewRow(info, spec, status));
        }
        rows.sort(Comparator.comparing(PreviewRow::info, PreviewPlanner.displayOrder()));
        return List.copyOf(rows);
    }

    /** Preset entries that cannot be applied: the mapping is gone (mod removed) or is vanilla. */
    public static int skippedCount(List<MappingInfo> all, PresetStore.Preset preset) {
        Map<String, MappingInfo> byId = new HashMap<>();
        for (MappingInfo m : all) byId.put(m.id(), m);
        int skipped = 0;
        for (BackupStore.Entry e : preset.entries()) {
            MappingInfo info = byId.get(e.mappingId());
            if (info == null || info.owner().kind() == Attribution.Kind.VANILLA) skipped++;
        }
        return skipped;
    }

    /** The preset a user saves: the effective binding of each given non-vanilla mapping. */
    public static PresetStore.Preset capture(String name, long nowEpochMs, List<MappingInfo> all, Set<String> mappingIds) {
        List<BackupStore.Entry> entries = new ArrayList<>();
        for (MappingInfo m : all) {
            if (mappingIds.contains(m.id()) && m.owner().kind() != Attribution.Kind.VANILLA) {
                entries.add(BackupStore.Entry.of(m.id(), m.current()));
            }
        }
        return new PresetStore.Preset(name, nowEpochMs, List.copyOf(entries));
    }
}
