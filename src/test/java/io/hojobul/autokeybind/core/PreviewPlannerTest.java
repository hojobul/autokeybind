package io.hojobul.autokeybind.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PreviewPlannerTest {
    static MappingInfo mod(String id, String modName, String category, String action, KeySpec current) {
        return new MappingInfo(id, new Attribution.Owner(Attribution.Kind.MOD, modName.toLowerCase()), modName,
                modName.toLowerCase() + ":" + category, category, action, current);
    }

    static MappingInfo vanilla(String id, String keyName) {
        return new MappingInfo(id, Attribution.Owner.vanilla(), "Minecraft", "minecraft:gameplay", "Gameplay", id, KeySpec.plain(keyName));
    }

    static KeySpec unbound() { return KeySpec.unbound(); }

    static KeySpec key(String letter, KeyCandidate.Modifier m) { return KeySpec.of(new KeyCandidate(letter, m)); }

    @Test
    void mnemonicLetterFromModNameWhenFree() {
        var rows = PreviewPlanner.plan(
                List.of(mod("key.minihud.toggle", "MiniHUD", "main", "Toggle", unbound())),
                Set.of("key.minihud.toggle"));
        assertEquals(key("M", KeyCandidate.Modifier.NONE), rows.getFirst().proposed());
        assertEquals(PreviewRow.Status.NO_CONFLICT, rows.getFirst().status());
    }

    @Test
    void unselectedVanillaAndModBindingsCountAsOccupiedAndAreNeverChanged() {
        var all = List.of(
                vanilla("key.map", "key.keyboard.m"),                                    // vanilla owns plain M
                mod("key.other.thing", "Other", "main", "Thing", key("C", KeyCandidate.Modifier.CTRL)), // unselected mod: Ctrl+C
                mod("key.minihud.toggle", "MiniHUD", "main", "Toggle", unbound()));
        var rows = PreviewPlanner.plan(all, Set.of("key.minihud.toggle"));
        assertEquals(1, rows.size(), "only the selected mapping appears in the plan");
        assertEquals("key.minihud.toggle", rows.getFirst().info().id());
        assertEquals(key("M", KeyCandidate.Modifier.CTRL), rows.getFirst().proposed(), "plain M is occupied by vanilla");
        assertEquals(PreviewRow.Status.MODIFIER_CTRL, rows.getFirst().status());
    }

    @Test
    void modifierOrderIsCtrlThenAltThenShiftThenNextLetter() {
        var all = new ArrayList<MappingInfo>();
        all.add(vanilla("v1", "key.keyboard.m"));
        all.add(mod("o1", "Blocker", "main", "Ctrl", key("M", KeyCandidate.Modifier.CTRL)));
        var sel = mod("key.minihud.toggle", "MiniHUD", "main", "Toggle", unbound());
        all.add(sel);

        assertEquals(key("M", KeyCandidate.Modifier.ALT), plan(all, sel).proposed());
        assertEquals(PreviewRow.Status.MODIFIER_ALT, plan(all, sel).status());

        all.add(mod("o2", "Blocker", "main", "Alt", key("M", KeyCandidate.Modifier.ALT)));
        assertEquals(key("M", KeyCandidate.Modifier.SHIFT), plan(all, sel).proposed());
        assertEquals(PreviewRow.Status.MODIFIER_SHIFT, plan(all, sel).status());

        all.add(mod("o3", "Blocker", "main", "Shift", key("M", KeyCandidate.Modifier.SHIFT)));
        var next = plan(all, sel);
        assertEquals(key("I", KeyCandidate.Modifier.NONE), next.proposed(), "M fully occupied -> next letter of the name");
        assertEquals(PreviewRow.Status.NEXT_LETTER, next.status());
    }

    @Test
    void repeatedInitialsWithinOneModWalkThroughModifiersBeforeNextLetter() {
        var all = List.of(
                mod("a", "MiniHUD", "main", "Alpha", unbound()),
                mod("b", "MiniHUD", "main", "Beta", unbound()),
                mod("c", "MiniHUD", "main", "Gamma", unbound()),
                mod("d", "MiniHUD", "main", "Delta", unbound()),
                mod("e", "MiniHUD", "main", "Epsilon", unbound()));
        var rows = PreviewPlanner.plan(all, Set.of("a", "b", "c", "d", "e"));
        // sorted by action label: Alpha, Beta, Delta, Epsilon, Gamma
        assertEquals(List.of(
                key("M", KeyCandidate.Modifier.NONE),
                key("M", KeyCandidate.Modifier.CTRL),
                key("M", KeyCandidate.Modifier.ALT),
                key("M", KeyCandidate.Modifier.SHIFT),
                key("I", KeyCandidate.Modifier.NONE)),
                rows.stream().map(PreviewRow::proposed).toList());
        assertEquals(5, rows.stream().map(PreviewRow::proposed).distinct().count(), "never the same key twice");
    }

    @Test
    void selectedMappingsOwnOldKeysAreFreeToReuse() {
        var m = mod("key.minihud.toggle", "MiniHUD", "main", "Toggle", key("M", KeyCandidate.Modifier.NONE));
        var rows = PreviewPlanner.plan(List.of(m), Set.of(m.id()));
        assertEquals(PreviewRow.Status.UNCHANGED, rows.getFirst().status());
        assertFalse(rows.getFirst().isChange());
    }

    @Test
    void vanillaMappingsAreNeverPlannedEvenIfSelected() {
        var v = vanilla("key.jump", "key.keyboard.space");
        assertTrue(PreviewPlanner.plan(List.of(v), Set.of("key.jump")).isEmpty());
    }

    @Test
    void nonLatinNamesFallBackToIdLettersThenAlphabet() {
        var m = mod("key.zzz.go", "한글모드", "메인", "동작", unbound());
        var rows = PreviewPlanner.plan(List.of(m), Set.of(m.id()));
        assertEquals(key("K", KeyCandidate.Modifier.NONE), rows.getFirst().proposed()); // "KEYZZZGO" -> K
    }

    @Test
    void whenEverythingIsOccupiedNothingIsProposed() {
        var all = new ArrayList<MappingInfo>();
        int n = 0;
        for (char c = 'a'; c <= 'z'; c++) {
            for (KeyCandidate.Modifier mod : KeyCandidate.Modifier.values()) {
                all.add(mod("o" + n, "Blocker", "main", "x" + n, key(String.valueOf(c), mod)));
                n++;
            }
        }
        var sel = mod("sel", "Zed", "main", "Zap", unbound());
        all.add(sel);
        var row = plan(all, sel);
        assertEquals(PreviewRow.Status.NO_AVAILABLE, row.status());
        assertNull(row.proposed());
        assertFalse(row.isChange());
    }

    private static PreviewRow plan(List<MappingInfo> all, MappingInfo selected) {
        return PreviewPlanner.plan(all, Set.of(selected.id())).getFirst();
    }
}
