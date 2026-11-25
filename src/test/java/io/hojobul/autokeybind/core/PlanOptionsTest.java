package io.hojobul.autokeybind.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.hojobul.autokeybind.core.PreviewPlannerTest.key;
import static io.hojobul.autokeybind.core.PreviewPlannerTest.mod;
import static io.hojobul.autokeybind.core.PreviewPlannerTest.vanilla;
import static org.junit.jupiter.api.Assertions.*;

class PlanOptionsTest {
    private static PreviewRow rowOf(List<PreviewRow> rows, String id) {
        return rows.stream().filter(r -> r.info().id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void lockedMappingKeepsItsKeyAndStillOccupiesIt() {
        var locked = mod("a", "Alpha", "main", "Act", key("M", KeyCandidate.Modifier.NONE));
        var other = mod("b", "MiniHUD", "main", "Toggle", KeySpec.unbound());
        var rows = PreviewPlanner.plan(List.of(locked, other), Set.of("a", "b"),
                new PlanOptions(Set.of("a"), Map.of()));

        var lockedRow = rowOf(rows, "a");
        assertEquals(PreviewRow.Status.LOCKED, lockedRow.status());
        assertFalse(lockedRow.isChange());
        assertEquals(locked.current(), lockedRow.proposed());
        // plain M is held by the locked mapping, so MiniHUD falls through to Ctrl+M
        assertEquals(key("M", KeyCandidate.Modifier.CTRL), rowOf(rows, "b").proposed());
    }

    @Test
    void lockedMappingIsNotChangedByAnApply() {
        var locked = mod("a", "Alpha", "main", "Act", KeySpec.plain("key.keyboard.f9"));
        var rows = PreviewPlanner.plan(List.of(locked), Set.of("a"), new PlanOptions(Set.of("a"), Map.of()));
        assertTrue(rows.stream().noneMatch(PreviewRow::isChange));
    }

    @Test
    void preferredLetterIsTriedFirst() {
        var m = mod("key.minihud.toggle", "MiniHUD", "main", "Toggle", KeySpec.unbound());
        var rows = PreviewPlanner.plan(List.of(m), Set.of(m.id()), new PlanOptions(Set.of(), Map.of(m.id(), "x")));
        assertEquals(key("X", KeyCandidate.Modifier.NONE), rows.getFirst().proposed());
        assertEquals(PreviewRow.Status.NO_CONFLICT, rows.getFirst().status());
    }

    @Test
    void preferredLetterTakenFallsBackToCtrlAltShiftOrder() {
        var all = new java.util.ArrayList<MappingInfo>();
        all.add(vanilla("v", "key.keyboard.x"));
        var sel = mod("s", "MiniHUD", "main", "Toggle", KeySpec.unbound());
        all.add(sel);
        var opts = new PlanOptions(Set.of(), Map.of("s", "X"));

        assertEquals(key("X", KeyCandidate.Modifier.CTRL), PreviewPlanner.plan(all, Set.of("s"), opts).getFirst().proposed());
        all.add(mod("o1", "Blocker", "main", "Ctrl", key("X", KeyCandidate.Modifier.CTRL)));
        assertEquals(key("X", KeyCandidate.Modifier.ALT), PreviewPlanner.plan(all, Set.of("s"), opts).getFirst().proposed());
        all.add(mod("o2", "Blocker", "main", "Alt", key("X", KeyCandidate.Modifier.ALT)));
        assertEquals(key("X", KeyCandidate.Modifier.SHIFT), PreviewPlanner.plan(all, Set.of("s"), opts).getFirst().proposed());
        all.add(mod("o3", "Blocker", "main", "Shift", key("X", KeyCandidate.Modifier.SHIFT)));
        var next = PreviewPlanner.plan(all, Set.of("s"), opts).getFirst();
        assertEquals(PreviewRow.Status.NEXT_LETTER, next.status());
        assertEquals(key("M", KeyCandidate.Modifier.NONE), next.proposed(), "then the mnemonic letters of the name");
    }

    @Test
    void userChosenLettersWinOverMappingsThatSortEarlier() {
        // "Moon" sorts first and would auto-pick M; the user explicitly wants M for the later "Zeta".
        var early = mod("early", "Moon", "main", "Map", KeySpec.unbound());
        var late = mod("late", "Zeta", "main", "Zap", KeySpec.unbound());
        var rows = PreviewPlanner.plan(List.of(early, late), Set.of("early", "late"),
                new PlanOptions(Set.of(), Map.of("late", "M")));
        assertEquals(key("M", KeyCandidate.Modifier.NONE), rowOf(rows, "late").proposed());
        assertNotEquals(key("M", KeyCandidate.Modifier.NONE), rowOf(rows, "early").proposed());
    }

    @Test
    void invalidPreferredLettersAreIgnored() {
        var m = mod("key.minihud.toggle", "MiniHUD", "main", "Toggle", KeySpec.unbound());
        for (String bad : new String[]{"", "ab", "1", "한", " "}) {
            var rows = PreviewPlanner.plan(List.of(m), Set.of(m.id()), new PlanOptions(Set.of(), Map.of(m.id(), bad)));
            assertEquals(key("M", KeyCandidate.Modifier.NONE), rows.getFirst().proposed(), "bad letter: '" + bad + "'");
        }
    }

    @Test
    void rowsStayInDisplayOrderEvenWhenPlannedInPriorityOrder() {
        var a = mod("a", "Alpha", "main", "A1", KeySpec.unbound());
        var z = mod("z", "Zeta", "main", "Z1", KeySpec.unbound());
        var rows = PreviewPlanner.plan(List.of(z, a), Set.of("a", "z"), new PlanOptions(Set.of(), Map.of("z", "Q")));
        assertEquals(List.of("a", "z"), rows.stream().map(r -> r.info().id()).toList());
    }
}
