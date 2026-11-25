package io.hojobul.autokeybind.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.hojobul.autokeybind.AutoKeybind;
import io.hojobul.autokeybind.core.Attribution;
import io.hojobul.autokeybind.core.KeyBindingPort;
import io.hojobul.autokeybind.core.KeyCandidate;
import io.hojobul.autokeybind.core.KeySpec;
import io.hojobul.autokeybind.core.MappingInfo;
import io.hojobul.autokeybind.core.ModifierBindings;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The version-specific adapter for Minecraft 26.3 key mappings.
 *
 * <ul>
 *   <li><b>Discovery</b> uses only public API: {@link Options#keyMappings} already contains every
 *       mapping that mods registered through Fabric's {@code KeyMappingHelper}.</li>
 *   <li><b>Vanilla detection</b> is the one reflective bit: vanilla mappings are the public
 *       {@code KeyMapping} fields of {@link Options}. There is no public "is vanilla" API, and we
 *       must know it so vanilla bindings are never offered for change.</li>
 *   <li><b>Writing</b> uses public {@link KeyMapping#setKey}; modifier combos go to
 *       {@link ModifierBindings} (see {@link ModifierDispatcher}).</li>
 * </ul>
 */
public final class McKeys implements KeyBindingPort {
    private final Minecraft mc;
    private final ModifierBindings modifiers;

    public McKeys(Minecraft mc, ModifierBindings modifiers) {
        this.mc = mc;
        this.modifiers = modifiers;
    }

    // ---------------------------------------------------------------- discovery

    /** Identity set of the mappings vanilla itself declares; null if reflection failed. */
    private static Set<KeyMapping> vanillaMappings(Options options) {
        try {
            Set<KeyMapping> vanilla = Collections.newSetFromMap(new IdentityHashMap<>());
            for (Field f : Options.class.getFields()) {
                if (f.getName().equals("keyMappings")) continue; // the aggregate, includes mod mappings
                Object v = f.get(options);
                if (v instanceof KeyMapping km) {
                    vanilla.add(km);
                } else if (v instanceof KeyMapping[] arr) {
                    Collections.addAll(vanilla, arr);
                }
            }
            return vanilla;
        } catch (ReflectiveOperationException | RuntimeException e) {
            AutoKeybind.LOG.warn("Could not enumerate vanilla key mappings; treating every mapping in a minecraft category as vanilla", e);
            return null;
        }
    }

    public List<MappingInfo> scan() {
        Options options = mc.options;
        Set<KeyMapping> vanilla = vanillaMappings(options);
        FabricLoader loader = FabricLoader.getInstance();
        List<MappingInfo> result = new ArrayList<>();

        for (KeyMapping m : options.keyMappings) {
            String categoryNs = m.getCategory().id().getNamespace();
            boolean isVanilla = vanilla != null ? vanilla.contains(m) : categoryNs.equals("minecraft");
            Attribution.Owner owner = Attribution.classify(categoryNs, isVanilla, loader::isModLoaded);
            String ownerLabel = switch (owner.kind()) {
                case VANILLA -> "Minecraft";
                case MOD -> loader.getModContainer(owner.id())
                        .map(c -> c.getMetadata().getName()).orElse(owner.id());
                case UNKNOWN -> Component.translatable("autokeybind.owner.unknown").getString();
            };
            result.add(new MappingInfo(
                    m.getName(),
                    owner,
                    ownerLabel,
                    m.getCategory().id().toString(),
                    m.getCategory().label().getString(),
                    Component.translatable(m.getName()).getString(),
                    effective(m)));
        }
        return result;
    }

    private KeySpec effective(KeyMapping m) {
        // A modifier binding is only live while the mapping itself is unbound; a manual rebind wins.
        if (m.isUnbound()) {
            Optional<KeySpec> mod = modifiers.get(m.getName());
            if (mod.isPresent()) return mod.get();
        }
        return KeySpec.plain(m.saveString());
    }

    private Map<String, KeyMapping> byName() {
        Map<String, KeyMapping> map = new LinkedHashMap<>();
        for (KeyMapping m : mc.options.keyMappings) map.put(m.getName(), m);
        return map;
    }

    // ---------------------------------------------------------------- KeyBindingPort

    @Override
    public Optional<KeySpec> current(String mappingId) {
        KeyMapping m = byName().get(mappingId);
        return m == null ? Optional.empty() : Optional.of(effective(m));
    }

    @Override
    public Optional<KeySpec> defaultOf(String mappingId) {
        KeyMapping m = byName().get(mappingId);
        return m == null ? Optional.empty() : Optional.of(KeySpec.plain(m.getDefaultKey().getName()));
    }

    @Override
    public void set(String mappingId, KeySpec spec) {
        KeyMapping m = byName().get(mappingId);
        if (m == null) return;
        if (spec.modifier() == KeyCandidate.Modifier.NONE) {
            m.setKey(toKey(spec.keyName()));
            modifiers.remove(mappingId);
        } else {
            // Vanilla cannot express "Ctrl+M": leave the mapping unbound so no plain key fires it,
            // and let the dispatcher honour the stored combination.
            m.setKey(InputConstants.UNKNOWN);
            modifiers.put(mappingId, spec);
        }
        m.setDown(false);
    }

    @Override
    public void commit() throws IOException {
        KeyMapping.resetMapping();
        mc.options.save();
        modifiers.save();
    }

    private static InputConstants.Key toKey(String name) {
        try {
            return InputConstants.getKey(name);
        } catch (IllegalArgumentException e) {
            return InputConstants.UNKNOWN;
        }
    }

    // ---------------------------------------------------------------- display

    public static String describe(KeySpec spec) {
        String base;
        try {
            base = InputConstants.getKey(spec.keyName()).getDisplayName().getString();
        } catch (IllegalArgumentException e) {
            base = spec.keyName();
        }
        return switch (spec.modifier()) {
            case NONE -> base;
            case CTRL -> "Ctrl + " + base;
            case ALT -> "Alt + " + base;
            case SHIFT -> "Shift + " + base;
        };
    }

    /** Resolves a stored key name to its SDL scancode, or -1. */
    static int scancodeOf(KeySpec spec) {
        try {
            InputConstants.Key key = InputConstants.getKey(spec.keyName());
            return key.getType() == InputConstants.Type.KEYBOARD ? key.getValue() : -1;
        } catch (IllegalArgumentException e) {
            return -1;
        }
    }
}
