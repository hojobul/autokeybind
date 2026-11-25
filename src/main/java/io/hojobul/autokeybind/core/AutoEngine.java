package io.hojobul.autokeybind.core;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The state machine behind the automations. It has no Minecraft types: every tick the client feeds
 * it a {@link World} snapshot and applies what {@link Tick} says (keys to hold, clicks to send).
 *
 * Safety first: every automation is switched off the moment a screen opens, the world is left, the
 * player dies, takes damage (if enabled), drops to the configured low health, stands in lava or fire,
 * or has fallen several blocks. They never switch themselves back on.
 */
public final class AutoEngine {
    /** Fall distance (blocks) above which automations stop. */
    public static final double FALL_STOP_DISTANCE = 3.5;

    public enum StopReason { SCREEN, LEFT_WORLD, DEAD, DAMAGE, LOW_HEALTH, HAZARD, FALLING, STOP_ALL }

    /** What the client sees right now. {@code health} is in health points (2 per heart). */
    public record World(boolean inWorld, boolean screenOpen, boolean alive, float health,
                        boolean inLavaOrOnFire, double fallDistance) {
        public static World normal(float health) { return new World(true, false, true, health, false, 0); }
    }

    public record Stop(AutoAction action, StopReason reason) {}

    /** Outcome of a toggle request: now on, now off, or refused with the reason it cannot start. */
    public record Toggle(boolean enabled, StopReason refused) {
        public boolean wasRefused() { return refused != null; }
    }

    /** What to do this tick. Holds and clicks only ever contain enabled automations. */
    public record Tick(Set<AutoAction> hold, Set<AutoAction> click, List<Stop> stopped) {
        static final Tick IDLE = new Tick(Set.of(), Set.of(), List.of());
    }

    private final AutoSettings settings;
    private final Set<AutoAction> enabled = EnumSet.noneOf(AutoAction.class);
    private final EnumMap<AutoAction, Integer> ticksSinceClick = new EnumMap<>(AutoAction.class);
    private float lastHealth = Float.NaN;

    public AutoEngine(AutoSettings settings) {
        this.settings = settings;
    }

    public boolean isEnabled(AutoAction action) { return enabled.contains(action); }

    public boolean anyEnabled() { return !enabled.isEmpty(); }

    public Set<AutoAction> enabledActions() {
        Set<AutoAction> copy = EnumSet.noneOf(AutoAction.class);
        copy.addAll(enabled);
        return copy;
    }

    /** Switches an automation on or off. Starting is refused in situations where it would stop at once. */
    public Toggle toggle(AutoAction action, World world) {
        if (enabled.remove(action)) return new Toggle(false, null);
        StopReason problem = blocker(world);
        if (problem == null && settings.minHealth() > 0 && world.health() <= settings.minHealth()) problem = StopReason.LOW_HEALTH;
        if (problem != null) return new Toggle(false, problem);
        enabled.add(action);
        ticksSinceClick.put(action, Integer.MAX_VALUE / 2); // the first click comes on the very next tick
        lastHealth = world.health();
        return new Toggle(true, null);
    }

    /** Panic switch: everything off. Returns what was running. */
    public List<Stop> stopAll(StopReason reason) {
        List<Stop> stopped = new ArrayList<>();
        for (AutoAction a : AutoAction.values()) {
            if (enabled.remove(a)) stopped.add(new Stop(a, reason));
        }
        return stopped;
    }

    public Tick tick(World world) {
        float previousHealth = lastHealth;
        lastHealth = world.inWorld() ? world.health() : Float.NaN;
        if (enabled.isEmpty()) return Tick.IDLE;

        StopReason reason = blocker(world);
        if (reason == null && settings.stopOnDamage() && !Float.isNaN(previousHealth) && world.health() < previousHealth) {
            reason = StopReason.DAMAGE;
        }
        if (reason == null && settings.minHealth() > 0 && world.health() <= settings.minHealth()) {
            reason = StopReason.LOW_HEALTH;
        }
        if (reason != null) return new Tick(Set.of(), Set.of(), stopAll(reason));

        Set<AutoAction> hold = EnumSet.noneOf(AutoAction.class);
        Set<AutoAction> click = EnumSet.noneOf(AutoAction.class);
        for (AutoAction a : enabled) {
            if (a.supportsClick() && settings.mode(a) == AutoAction.Mode.CLICK) {
                int waited = ticksSinceClick.getOrDefault(a, 0);
                if (waited >= settings.intervalTicks(a)) {
                    click.add(a);
                    ticksSinceClick.put(a, 1);
                } else {
                    ticksSinceClick.put(a, waited + 1);
                }
            } else {
                hold.add(a);
            }
        }
        return new Tick(Set.copyOf(hold), Set.copyOf(click), List.of());
    }

    /** Conditions that forbid any automation, in the order they are reported. */
    private static StopReason blocker(World world) {
        if (!world.inWorld()) return StopReason.LEFT_WORLD;
        if (world.screenOpen()) return StopReason.SCREEN;
        if (!world.alive()) return StopReason.DEAD;
        if (world.inLavaOrOnFire()) return StopReason.HAZARD;
        if (world.fallDistance() > FALL_STOP_DISTANCE) return StopReason.FALLING;
        return null;
    }
}
