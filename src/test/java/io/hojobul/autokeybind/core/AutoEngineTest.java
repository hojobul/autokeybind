package io.hojobul.autokeybind.core;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static io.hojobul.autokeybind.core.AutoAction.ATTACK;
import static io.hojobul.autokeybind.core.AutoAction.USE;
import static io.hojobul.autokeybind.core.AutoAction.WALK;
import static io.hojobul.autokeybind.core.AutoEngine.StopReason;
import static io.hojobul.autokeybind.core.AutoEngine.World;
import static org.junit.jupiter.api.Assertions.*;

class AutoEngineTest {
    private AutoSettings settings;
    private AutoEngine engine;

    @BeforeEach
    void setUp(@TempDir Path dir) {
        settings = new AutoSettings(dir.resolve("auto.json"));
        engine = new AutoEngine(settings);
    }

    private static World world(float health) { return World.normal(health); }

    @Test
    void nothingRunsByDefault() {
        assertFalse(engine.anyEnabled());
        var tick = engine.tick(world(20));
        assertTrue(tick.hold().isEmpty() && tick.click().isEmpty() && tick.stopped().isEmpty());
    }

    @Test
    void holdModeHoldsEveryTickUntilToggledOff() {
        assertTrue(engine.toggle(ATTACK, world(20)).enabled());
        for (int i = 0; i < 5; i++) {
            var tick = engine.tick(world(20));
            assertEquals(Set.of(ATTACK), tick.hold());
            assertTrue(tick.click().isEmpty());
        }
        assertFalse(engine.toggle(ATTACK, world(20)).enabled());
        assertTrue(engine.tick(world(20)).hold().isEmpty());
    }

    @Test
    void walkingIsAlwaysHeldEvenIfClickModeIsRequested() {
        settings.setMode(WALK, AutoAction.Mode.CLICK);
        assertEquals(AutoAction.Mode.HOLD, settings.mode(WALK));
        engine.toggle(WALK, world(20));
        assertEquals(Set.of(WALK), engine.tick(world(20)).hold());
    }

    @Test
    void clickModeClicksImmediatelyThenOncePerInterval() {
        settings.setMode(ATTACK, AutoAction.Mode.CLICK);
        settings.setIntervalTicks(ATTACK, 5);
        engine.toggle(ATTACK, world(20));

        int[] clicksAt = new int[20];
        for (int t = 0; t < 20; t++) {
            var tick = engine.tick(world(20));
            assertTrue(tick.hold().isEmpty(), "click mode never holds");
            clicksAt[t] = tick.click().contains(ATTACK) ? 1 : 0;
        }
        assertArrayEquals(new int[]{1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0}, clicksAt);
    }

    @Test
    void severalAutomationsRunSideBySide() {
        settings.setMode(USE, AutoAction.Mode.CLICK);
        settings.setIntervalTicks(USE, 10);
        engine.toggle(ATTACK, world(20));
        engine.toggle(WALK, world(20));
        engine.toggle(USE, world(20));
        var tick = engine.tick(world(20));
        assertEquals(Set.of(ATTACK, WALK), tick.hold());
        assertEquals(Set.of(USE), tick.click());
    }

    @Test
    void intervalsAreClampedAndCycle() {
        settings.setIntervalTicks(ATTACK, 1);
        assertEquals(AutoSettings.MIN_INTERVAL, settings.intervalTicks(ATTACK), "never faster than the minimum");
        settings.setIntervalTicks(ATTACK, 100000);
        assertEquals(AutoSettings.MAX_INTERVAL, settings.intervalTicks(ATTACK));

        settings.setIntervalTicks(ATTACK, 12);
        settings.cycleInterval(ATTACK);
        assertEquals(15, settings.intervalTicks(ATTACK));
        settings.setIntervalTicks(ATTACK, AutoSettings.MAX_INTERVAL);
        settings.cycleInterval(ATTACK);
        assertEquals(AutoSettings.MIN_INTERVAL, settings.intervalTicks(ATTACK), "wraps around");
    }

    @Test
    void openingAnyScreenStopsEverything() {
        engine.toggle(ATTACK, world(20));
        engine.toggle(WALK, world(20));
        var tick = engine.tick(new World(true, true, true, 20, false, 0));
        assertEquals(Set.of(), tick.hold());
        assertEquals(Set.of(new AutoEngine.Stop(ATTACK, StopReason.SCREEN), new AutoEngine.Stop(WALK, StopReason.SCREEN)),
                Set.copyOf(tick.stopped()));
        assertFalse(engine.anyEnabled());
        assertTrue(engine.tick(world(20)).hold().isEmpty(), "closing the screen does not resume anything");
    }

    @Test
    void leavingTheWorldOrDyingStops() {
        engine.toggle(WALK, world(20));
        assertEquals(StopReason.LEFT_WORLD, engine.tick(new World(false, false, true, 0, false, 0)).stopped().getFirst().reason());

        engine.toggle(WALK, world(20));
        assertEquals(StopReason.DEAD, engine.tick(new World(true, false, false, 0, false, 0)).stopped().getFirst().reason());
    }

    @Test
    void takingDamageStopsButRegenerationDoesNot() {
        settings.setMinHealth(0);
        engine.toggle(WALK, world(10));
        assertTrue(engine.tick(world(11)).stopped().isEmpty(), "healing is fine");
        assertTrue(engine.tick(world(11)).stopped().isEmpty());
        var hurt = engine.tick(world(9));
        assertEquals(StopReason.DAMAGE, hurt.stopped().getFirst().reason());
        assertFalse(engine.anyEnabled());
    }

    @Test
    void damageStopCanBeSwitchedOff() {
        settings.setMinHealth(0);
        settings.setStopOnDamage(false);
        engine.toggle(ATTACK, world(20));
        assertTrue(engine.tick(world(15)).stopped().isEmpty());
        assertEquals(Set.of(ATTACK), engine.tick(world(12)).hold());
    }

    @Test
    void lowHealthStopsEvenWhenDamageStopIsOff() {
        settings.setStopOnDamage(false);
        settings.setMinHealth(6);
        engine.toggle(ATTACK, world(20));
        assertTrue(engine.tick(world(8)).stopped().isEmpty());
        var low = engine.tick(world(6));
        assertEquals(StopReason.LOW_HEALTH, low.stopped().getFirst().reason());
    }

    @Test
    void startingIsRefusedWhenItWouldStopAtOnce() {
        settings.setMinHealth(6);
        var tooLow = engine.toggle(ATTACK, world(5));
        assertFalse(tooLow.enabled());
        assertEquals(StopReason.LOW_HEALTH, tooLow.refused());

        assertEquals(StopReason.SCREEN, engine.toggle(ATTACK, new World(true, true, true, 20, false, 0)).refused());
        assertEquals(StopReason.LEFT_WORLD, engine.toggle(ATTACK, new World(false, false, true, 20, false, 0)).refused());
        assertEquals(StopReason.HAZARD, engine.toggle(ATTACK, new World(true, false, true, 20, true, 0)).refused());
        assertFalse(engine.anyEnabled());
    }

    @Test
    void lavaFireAndLongFallsStopWalking() {
        engine.toggle(WALK, world(20));
        assertEquals(StopReason.HAZARD, engine.tick(new World(true, false, true, 20, true, 0)).stopped().getFirst().reason());

        engine.toggle(WALK, world(20));
        assertTrue(engine.tick(new World(true, false, true, 20, false, AutoEngine.FALL_STOP_DISTANCE)).stopped().isEmpty(),
                "a short step down is fine");
        assertEquals(StopReason.FALLING,
                engine.tick(new World(true, false, true, 20, false, AutoEngine.FALL_STOP_DISTANCE + 0.1)).stopped().getFirst().reason());
    }

    @Test
    void stopAllReportsWhatWasRunningAndIsIdempotent() {
        engine.toggle(ATTACK, world(20));
        engine.toggle(USE, world(20));
        List<AutoEngine.Stop> stopped = engine.stopAll(StopReason.STOP_ALL);
        assertEquals(2, stopped.size());
        assertTrue(engine.stopAll(StopReason.STOP_ALL).isEmpty());
        assertFalse(engine.anyEnabled());
    }

    @Test
    void healthDroppingWhileOffDoesNotCountWhenStartingLater() {
        settings.setMinHealth(0);
        engine.tick(world(20));
        engine.tick(world(8));            // got hurt while nothing was running
        engine.toggle(ATTACK, world(8));  // start afterwards at the lower health
        assertTrue(engine.tick(world(8)).stopped().isEmpty());
    }

    // ------------------------------------------------------------ settings file

    @Test
    void settingsDefaultToTheSafeSide() {
        assertTrue(settings.stopOnDamage());
        assertEquals(AutoSettings.DEFAULT_MIN_HEALTH, settings.minHealth());
        assertFalse(settings.sprintWhileWalking());
        assertEquals(AutoAction.Mode.HOLD, settings.mode(ATTACK));
    }

    @Test
    void settingsRoundTripThroughDisk(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("auto.json");
        AutoSettings s = new AutoSettings(file);
        s.setMode(ATTACK, AutoAction.Mode.CLICK);
        s.setIntervalTicks(ATTACK, 20);
        s.setMode(USE, AutoAction.Mode.CLICK);
        s.setStopOnDamage(false);
        s.setMinHealth(10);
        s.setSprintWhileWalking(true);
        s.setShowHud(false);
        s.save();

        AutoSettings loaded = new AutoSettings(file);
        loaded.load();
        assertEquals(AutoAction.Mode.CLICK, loaded.mode(ATTACK));
        assertEquals(20, loaded.intervalTicks(ATTACK));
        assertEquals(AutoAction.Mode.CLICK, loaded.mode(USE));
        assertEquals(AutoAction.Mode.HOLD, loaded.mode(WALK));
        assertFalse(loaded.stopOnDamage());
        assertEquals(10, loaded.minHealth());
        assertTrue(loaded.sprintWhileWalking());
        assertFalse(loaded.showHud());
    }

    @Test
    void handEditedFileCannotAskForTickSpeedClicksOrUnknownModes(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("auto.json");
        Files.writeString(file, """
                {"version":1,"actions":{"ATTACK":{"mode":"CLICK","intervalTicks":1},"USE":{"mode":"BOGUS","intervalTicks":-5},
                "WALK":{"mode":"CLICK","intervalTicks":12}},"minHealth":999}
                """);
        AutoSettings s = new AutoSettings(file);
        s.load();
        assertEquals(AutoSettings.MIN_INTERVAL, s.intervalTicks(ATTACK));
        assertEquals(AutoSettings.MIN_INTERVAL, s.intervalTicks(USE));
        assertEquals(AutoAction.Mode.HOLD, s.mode(USE));
        assertEquals(AutoAction.Mode.HOLD, s.mode(WALK));
        assertEquals(20, s.minHealth());
    }

    @Test
    void corruptSettingsFileIsKeptAndDefaultsUsed(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("auto.json");
        Files.writeString(file, "{ nope");
        AutoSettings s = new AutoSettings(file);
        s.load();
        assertTrue(s.stopOnDamage());
        try (var files = Files.list(dir)) {
            assertTrue(files.anyMatch(p -> p.getFileName().toString().contains(".corrupt-")));
        }
    }

    @Test
    void minHealthCyclesThroughTheChoices() {
        settings.setMinHealth(0);
        settings.cycleMinHealth();
        assertEquals(4, settings.minHealth());
        settings.setMinHealth(12);
        settings.cycleMinHealth();
        assertEquals(0, settings.minHealth(), "wraps around to off");
    }
}
