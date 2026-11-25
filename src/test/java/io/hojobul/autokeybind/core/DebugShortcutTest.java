package io.hojobul.autokeybind.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static io.hojobul.autokeybind.core.PreviewPlannerTest.key;
import static io.hojobul.autokeybind.core.PreviewPlannerTest.mod;
import static io.hojobul.autokeybind.core.PreviewPlannerTest.vanilla;
import static org.junit.jupiter.api.Assertions.*;

/** Vanilla F3 shortcuts live on letters but only act with F3 held, so they must not block plain letters. */
class DebugShortcutTest {
    private static MappingInfo debug(String id, String keyName) {
        return new MappingInfo(id, Attribution.Owner.vanilla(), "Minecraft", MappingInfo.DEBUG_CATEGORY, "Debug", id, KeySpec.plain(keyName));
    }

    @Test
    void debugShortcutsAreRecognisedOnlyForVanilla() {
        assertTrue(debug("key.debug.showAdvancedTooltips", "key.keyboard.h").isDebugShortcut());
        assertFalse(vanilla("key.attack", "key.keyboard.k").isDebugShortcut());
        var fakeDebugFromMod = new MappingInfo("m", new Attribution.Owner(Attribution.Kind.MOD, "someMod"), "Some Mod",
                MappingInfo.DEBUG_CATEGORY, "Debug", "x", KeySpec.plain("key.keyboard.h"));
        assertFalse(fakeDebugFromMod.isDebugShortcut(), "a mod cannot claim the vanilla exemption");
        assertTrue(fakeDebugFromMod.occupiesKey());
    }

    @Test
    void plainLetterTakenOnlyByADebugShortcutIsStillAssigned() {
        var all = List.of(
                debug("key.debug.showAdvancedTooltips", "key.keyboard.h"),
                mod("key.hatch.toggle", "Hatch", "main", "Toggle", KeySpec.unbound()));
        var row = PreviewPlanner.plan(all, Set.of("key.hatch.toggle")).getFirst();
        assertEquals(key("H", KeyCandidate.Modifier.NONE), row.proposed());
        assertEquals(PreviewRow.Status.NO_CONFLICT, row.status());
    }

    @Test
    void aRealVanillaKeyOnTheSameLetterStillBlocks() {
        var all = List.of(
                debug("key.debug.showAdvancedTooltips", "key.keyboard.h"),
                vanilla("key.real", "key.keyboard.h"),
                mod("key.hatch.toggle", "Hatch", "main", "Toggle", KeySpec.unbound()));
        var row = PreviewPlanner.plan(all, Set.of("key.hatch.toggle")).getFirst();
        assertEquals(key("H", KeyCandidate.Modifier.CTRL), row.proposed());
    }

    @Test
    void presetsIgnoreDebugShortcutsToo() {
        var current = List.of(
                debug("key.debug.showAdvancedTooltips", "key.keyboard.h"),
                mod("a", "Alpha", "main", "A", KeySpec.unbound()));
        var preset = new PresetStore.Preset("p", 1L, List.of(BackupStore.Entry.of("a", KeySpec.plain("key.keyboard.h"))));
        assertEquals(PreviewRow.Status.PRESET, PresetPlanner.plan(current, preset, PlanOptions.NONE).getFirst().status());
    }

    @Test
    void conflictOverviewDoesNotReportAModKeySharedWithADebugShortcut() {
        assertTrue(ConflictAnalyzer.find(List.of(
                debug("key.debug.showAdvancedTooltips", "key.keyboard.h"),
                mod("a", "Alpha", "main", "A", KeySpec.plain("key.keyboard.h")))).isEmpty());
    }
}
