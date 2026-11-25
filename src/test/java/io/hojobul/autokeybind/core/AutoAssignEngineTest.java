package io.hojobul.autokeybind.core;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AutoAssignEngineTest {
    private final AutoAssignEngine engine = new AutoAssignEngine();

    @Test
    void usesNameInitialWhenFree() {
        var result = engine.assign(
                List.of(new BindingRequest("minihud.toggle", "MiniHUD Toggle", "M")),
                List.of()
        );
        assertEquals(new KeyCandidate("M", KeyCandidate.Modifier.NONE), result.getFirst().candidate());
    }

    @Test
    void triesCtrlThenAltThenShiftWhenPlainKeyIsOccupied() {
        var result = engine.assign(
                List.of(new BindingRequest("minihud.toggle", "MiniHUD Toggle", "M")),
                List.of(new KeyCandidate("M", KeyCandidate.Modifier.NONE))
        );
        assertEquals(new KeyCandidate("M", KeyCandidate.Modifier.CTRL), result.getFirst().candidate());
    }

    @Test
    void doesNotReuseAssignmentWithinSelectedBatch() {
        var result = engine.assign(List.of(
                new BindingRequest("mod.a", "Map Toggle", "M"),
                new BindingRequest("mod.b", "MiniHUD Toggle", "M")
        ), List.of());
        assertNotEquals(result.getFirst().candidate(), result.get(1).candidate());
    }
}
