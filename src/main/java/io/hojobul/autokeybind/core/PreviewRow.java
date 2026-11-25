package io.hojobul.autokeybind.core;

import java.util.Objects;

/**
 * One line of the preview. {@code proposed} is null only for {@link Status#NO_AVAILABLE}.
 */
public record PreviewRow(MappingInfo info, KeySpec proposed, Status status) {

    public enum Status {
        /** Already bound exactly like this; nothing to do. */
        UNCHANGED,
        /** The mnemonic letter was free as a plain key. */
        NO_CONFLICT,
        /** The mnemonic letter was taken as plain key, Ctrl+key was free. */
        MODIFIER_CTRL,
        MODIFIER_ALT,
        MODIFIER_SHIFT,
        /** Preferred letter and every modifier variant was taken; a later letter was used as plain key. */
        NEXT_LETTER,
        /** Every letter/modifier combination is occupied; the mapping stays as it is. */
        NO_AVAILABLE,
        /** The user locked this mapping: it keeps its current key. */
        LOCKED,
        /** Key restored from a saved preset and not used by anything else. */
        PRESET,
        /** Key restored from a saved preset, but another mapping uses the same key. */
        PRESET_CONFLICT
    }

    public PreviewRow {
        Objects.requireNonNull(info);
        Objects.requireNonNull(status);
        if (status == Status.NO_AVAILABLE) {
            if (proposed != null) throw new IllegalArgumentException("NO_AVAILABLE rows carry no proposal");
        } else {
            Objects.requireNonNull(proposed);
        }
    }

    /** True if applying this row would actually change the mapping. */
    public boolean isChange() {
        return proposed != null && status != Status.UNCHANGED && status != Status.LOCKED
                && !proposed.equals(info.current());
    }
}
