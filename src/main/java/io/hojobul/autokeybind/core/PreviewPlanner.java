package io.hojobul.autokeybind.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Turns "all registered mappings + the user's selection" into a preview, using the unchanged
 * {@link AutoAssignEngine} policy (plain, Ctrl, Alt, Shift per letter; then the next letter).
 *
 * Every mapping that is NOT selected (vanilla and other mods alike) keeps its binding and is
 * therefore handed to the engine as occupied. Mappings that are selected are about to be
 * rebound, so their old keys are free to be reused. A selected mapping that the user locked keeps
 * its key and is treated like an unselected one (it still occupies its key).
 *
 * The request's display name is "mod name + category label + action label", so a MiniHUD
 * mapping prefers M, then I, N, H, ... which is the mnemonic the task asks for. A letter the user
 * picked is put in front of that name, and such mappings are planned first so they win their letter.
 */
public final class PreviewPlanner {
    private PreviewPlanner() {}

    private static final Comparator<MappingInfo> DISPLAY_ORDER = Comparator
            .comparing(MappingInfo::ownerLabel, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(MappingInfo::categoryLabel, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(MappingInfo::actionLabel, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(MappingInfo::id);

    public static List<PreviewRow> plan(List<MappingInfo> all, Set<String> selectedIds) {
        return plan(all, selectedIds, PlanOptions.NONE);
    }

    public static List<PreviewRow> plan(List<MappingInfo> all, Set<String> selectedIds, PlanOptions options) {
        List<MappingInfo> selected = new ArrayList<>();
        List<MappingInfo> locked = new ArrayList<>();
        Set<KeyCandidate> occupied = new HashSet<>();

        for (MappingInfo m : all) {
            boolean choose = selectedIds.contains(m.id()) && m.owner().kind() != Attribution.Kind.VANILLA;
            if (choose && options.isLocked(m.id())) {
                locked.add(m);
                m.current().toCandidate().ifPresent(occupied::add);
            } else if (choose) {
                selected.add(m);
            } else if (m.occupiesKey()) {
                m.current().toCandidate().ifPresent(occupied::add);
            }
        }

        // Mappings with a user-chosen letter go first so they win it; then a deterministic order.
        selected.sort(Comparator
                .comparing((MappingInfo m) -> options.preferredLetter(m.id()) == null)
                .thenComparing(DISPLAY_ORDER));

        List<BindingRequest> requests = new ArrayList<>();
        for (MappingInfo m : selected) {
            // Mod name first (MiniHUD -> M), then category and action. The placeholder label of an
            // "unknown / shared" owner carries no mnemonic information, so it is left out.
            String modPart = m.owner().kind() == Attribution.Kind.MOD ? m.ownerLabel() + " " : "";
            String preferred = options.preferredLetter(m.id());
            // The engine tries the letters of the display name in order, so a leading letter is tried first.
            String displayName = (preferred == null ? "" : preferred + " ") + modPart + m.categoryLabel() + " " + m.actionLabel();
            requests.add(new BindingRequest(m.id(), displayName, firstLetter(displayName, m.id())));
        }

        List<Assignment> assignments = new AutoAssignEngine().assign(requests, occupied);
        List<PreviewRow> rows = new ArrayList<>();
        for (int i = 0; i < selected.size(); i++) {
            MappingInfo info = selected.get(i);
            Assignment a = assignments.get(i);
            if (a.status() == Assignment.Status.NO_AVAILABLE_COMBINATION) {
                rows.add(new PreviewRow(info, null, PreviewRow.Status.NO_AVAILABLE));
                continue;
            }
            KeySpec proposed = KeySpec.of(a.candidate());
            rows.add(new PreviewRow(info, proposed, statusOf(info, a)));
        }
        for (MappingInfo info : locked) {
            rows.add(new PreviewRow(info, info.current(), PreviewRow.Status.LOCKED));
        }
        rows.sort(Comparator.comparing(PreviewRow::info, DISPLAY_ORDER));
        return List.copyOf(rows);
    }

    static Comparator<MappingInfo> displayOrder() { return DISPLAY_ORDER; }

    private static PreviewRow.Status statusOf(MappingInfo info, Assignment a) {
        KeySpec proposed = KeySpec.of(a.candidate());
        if (proposed.equals(info.current())) return PreviewRow.Status.UNCHANGED;
        return switch (a.candidate().modifier()) {
            case CTRL -> PreviewRow.Status.MODIFIER_CTRL;
            case ALT -> PreviewRow.Status.MODIFIER_ALT;
            case SHIFT -> PreviewRow.Status.MODIFIER_SHIFT;
            case NONE -> a.candidate().key().equals(a.request().preferredKey())
                    ? PreviewRow.Status.NO_CONFLICT
                    : PreviewRow.Status.NEXT_LETTER;
        };
    }

    /** First letter the engine would try: first Latin letter of the display name, else of the id, else A. */
    static String firstLetter(String displayName, String mappingId) {
        String name = displayName.replaceAll("[^A-Za-z]", "").toUpperCase(Locale.ROOT);
        if (!name.isEmpty()) return name.substring(0, 1);
        String id = mappingId.replaceAll("[^A-Za-z]", "").toUpperCase(Locale.ROOT);
        if (!id.isEmpty()) return id.substring(0, 1);
        return "A";
    }
}
