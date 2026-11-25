package io.hojobul.autokeybind.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Vanilla only lets keys (not mappings) be "clicked": {@code KeyMapping.click(Key)} bumps every
 * mapping bound to that key. A modifier combination must click exactly one mapping, so we need
 * write access to the private click counter that {@code consumeClick()} reads.
 */
@Mixin(KeyMapping.class)
public interface KeyMappingAccessor {
    @Accessor("clickCount")
    int autokeybind$getClickCount();

    @Accessor("clickCount")
    void autokeybind$setClickCount(int value);
}
