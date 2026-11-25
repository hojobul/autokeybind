package io.hojobul.autokeybind.core;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Persistent settings of the automations ({@code config/autokeybind-auto.json}). Only settings are
 * stored; an automation is never "on" after a restart.
 */
public final class AutoSettings {
    /** Click intervals the screen cycles through, in ticks (20 ticks = 1 s). Nothing faster than 4 ticks. */
    public static final int[] INTERVALS = {4, 5, 6, 8, 10, 12, 15, 20, 30, 40, 60, 100, 200};
    public static final int MIN_INTERVAL = INTERVALS[0];
    public static final int MAX_INTERVAL = INTERVALS[INTERVALS.length - 1];
    public static final int DEFAULT_INTERVAL = 12;

    /** Health (in half hearts) at or below which automations stop. 0 = off. */
    public static final int[] MIN_HEALTH_CHOICES = {0, 4, 6, 8, 10, 12};
    public static final int DEFAULT_MIN_HEALTH = 6;

    private static final class ActionData {
        String mode = AutoAction.Mode.HOLD.name();
        int intervalTicks = DEFAULT_INTERVAL;
    }

    private static final class Data {
        int version = 1;
        Map<String, ActionData> actions = new java.util.LinkedHashMap<>();
        boolean stopOnDamage = true;
        int minHealth = DEFAULT_MIN_HEALTH;
        boolean sprintWhileWalking = false;
        boolean showHud = true;
    }

    private final Path file;
    private final EnumMap<AutoAction, AutoAction.Mode> modes = new EnumMap<>(AutoAction.class);
    private final EnumMap<AutoAction, Integer> intervals = new EnumMap<>(AutoAction.class);
    private boolean stopOnDamage = true;
    private int minHealth = DEFAULT_MIN_HEALTH;
    private boolean sprintWhileWalking;
    private boolean showHud = true;

    public AutoSettings(Path file) {
        this.file = file;
        resetToDefaults();
    }

    public Path file() { return file; }

    private void resetToDefaults() {
        for (AutoAction a : AutoAction.values()) {
            modes.put(a, AutoAction.Mode.HOLD);
            intervals.put(a, DEFAULT_INTERVAL);
        }
        stopOnDamage = true;
        minHealth = DEFAULT_MIN_HEALTH;
        sprintWhileWalking = false;
        showHud = true;
    }

    /** A corrupt file is renamed to {@code *.corrupt-<time>} and defaults are used. */
    public void load() throws IOException {
        resetToDefaults();
        Data data = JsonFiles.read(file, Data.class);
        if (data == null) return;
        if (data.actions != null) {
            for (AutoAction a : AutoAction.values()) {
                ActionData d = data.actions.get(a.name());
                if (d == null) continue;
                setMode(a, parseMode(d.mode));
                setIntervalTicks(a, d.intervalTicks);
            }
        }
        stopOnDamage = data.stopOnDamage;
        minHealth = Math.max(0, Math.min(20, data.minHealth));
        sprintWhileWalking = data.sprintWhileWalking;
        showHud = data.showHud;
    }

    public void save() throws IOException {
        Data data = new Data();
        for (AutoAction a : AutoAction.values()) {
            ActionData d = new ActionData();
            d.mode = modes.get(a).name();
            d.intervalTicks = intervals.get(a);
            data.actions.put(a.name(), d);
        }
        data.stopOnDamage = stopOnDamage;
        data.minHealth = minHealth;
        data.sprintWhileWalking = sprintWhileWalking;
        data.showHud = showHud;
        JsonFiles.write(file, data);
    }

    private static AutoAction.Mode parseMode(String text) {
        try {
            return AutoAction.Mode.valueOf(text);
        } catch (IllegalArgumentException | NullPointerException e) {
            return AutoAction.Mode.HOLD;
        }
    }

    public AutoAction.Mode mode(AutoAction action) { return modes.get(action); }

    /** Walking cannot be repeated, so it always stays on HOLD. */
    public void setMode(AutoAction action, AutoAction.Mode mode) {
        modes.put(action, action.supportsClick() ? mode : AutoAction.Mode.HOLD);
    }

    public void toggleMode(AutoAction action) {
        setMode(action, mode(action) == AutoAction.Mode.HOLD ? AutoAction.Mode.CLICK : AutoAction.Mode.HOLD);
    }

    public int intervalTicks(AutoAction action) { return intervals.get(action); }

    /** Keeps the interval inside the allowed range, so a hand-edited file cannot ask for a click every tick. */
    public void setIntervalTicks(AutoAction action, int ticks) {
        intervals.put(action, Math.max(MIN_INTERVAL, Math.min(MAX_INTERVAL, ticks)));
    }

    /** Moves to the next larger preset interval, wrapping to the smallest. */
    public void cycleInterval(AutoAction action) {
        int current = intervalTicks(action);
        for (int candidate : INTERVALS) {
            if (candidate > current) {
                setIntervalTicks(action, candidate);
                return;
            }
        }
        setIntervalTicks(action, INTERVALS[0]);
    }

    public boolean stopOnDamage() { return stopOnDamage; }

    public void setStopOnDamage(boolean value) { stopOnDamage = value; }

    public int minHealth() { return minHealth; }

    public void setMinHealth(int halfHearts) { minHealth = Math.max(0, Math.min(20, halfHearts)); }

    public void cycleMinHealth() {
        for (int candidate : MIN_HEALTH_CHOICES) {
            if (candidate > minHealth) {
                minHealth = candidate;
                return;
            }
        }
        minHealth = MIN_HEALTH_CHOICES[0];
    }

    public boolean sprintWhileWalking() { return sprintWhileWalking; }

    public void setSprintWhileWalking(boolean value) { sprintWhileWalking = value; }

    public boolean showHud() { return showHud; }

    public void setShowHud(boolean value) { showHud = value; }

    /** For tests and the screen: every value in the intervals table as a list. */
    public static List<Integer> intervalChoices() {
        List<Integer> list = new ArrayList<>();
        for (int i : INTERVALS) list.add(i);
        return list;
    }
}
