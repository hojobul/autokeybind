package io.hojobul.autokeybind.core;

import java.util.Objects;

/**
 * Snapshot of one registered key mapping, free of Minecraft types so the planner can be unit tested.
 *
 * @param id            the mapping's unique name (e.g. {@code key.minihud.toggle})
 * @param categoryId    the category id as text (e.g. {@code minihud:main})
 * @param ownerLabel    display name of the attributed mod, or the "unknown" label
 * @param categoryLabel translated category label
 * @param actionLabel   translated mapping label
 * @param current       what the mapping is effectively bound to right now
 */
public record MappingInfo(String id,
                          Attribution.Owner owner,
                          String ownerLabel,
                          String categoryId,
                          String categoryLabel,
                          String actionLabel,
                          KeySpec current) {
    public MappingInfo {
        Objects.requireNonNull(id);
        Objects.requireNonNull(owner);
        Objects.requireNonNull(ownerLabel);
        Objects.requireNonNull(categoryId);
        Objects.requireNonNull(categoryLabel);
        Objects.requireNonNull(actionLabel);
        Objects.requireNonNull(current);
    }

    /**
     * Vanilla's F3 debug shortcuts (F3+H, F3+A, ...) are stored as ordinary mappings bound to letters,
     * but they only act while F3 is held. They do not make the plain letter unusable in play, so they
     * are not counted as occupying it.
     */
    public boolean isDebugShortcut() {
        return owner.kind() == Attribution.Kind.VANILLA && DEBUG_CATEGORY.equals(categoryId);
    }

    /** Whether this mapping makes its current key unavailable for others. */
    public boolean occupiesKey() {
        return !isDebugShortcut();
    }

    public static final String DEBUG_CATEGORY = "minecraft:debug";

    /** Stable key of the category this mapping belongs to. */
    public String categoryKey() {
        return owner.kind() + ":" + owner.id() + "|" + categoryId;
    }
}
