package me.remag501.core.internal.ability;

import me.remag501.core.api.ability.AbilityDisplay;
import java.time.Duration;
import java.time.Instant;

public class AbilityState {
    private final String id;
    private final AbilityMode mode;
    private AbilityDisplay display;

    // Timing
    private Instant startTime;
    private Instant activeEndTime;   // When the "firing" phase ends
    private Instant cooldownEndTime; // When the "waiting" phase ends

    // Values (Ultimates/Stacks)
    private double currentCharge;
    private double maxCharge;
    private int currentStacks;
    private int maxStacks;
    private Duration refillDuration;
    private Instant lastRefillTime;

    // --- Constructor for Cooldowns (with Active Duration support) ---
    public AbilityState(String id, Duration active, Duration cooldown, AbilityDisplay display) {
        this.id = id;
        this.mode = AbilityMode.COOLDOWN;
        this.display = display;
        this.startTime = Instant.now();
        this.activeEndTime = startTime.plus(active);
        this.cooldownEndTime = activeEndTime.plus(cooldown);
    }

    // Support for the old single-duration call
    public AbilityState(String id, Duration cooldown, AbilityDisplay display) {
        this(id, Duration.ZERO, cooldown, display);
    }

    // --- Constructor for Ultimates ---
    public AbilityState(String id, double max, AbilityDisplay display) {
        this.id = id;
        this.mode = AbilityMode.ULTIMATE;
        this.display = display;
        this.maxCharge = max;
        this.currentCharge = 0;
    }

    // --- Constructor for Stacks ---
    public AbilityState(String id, int maxStacks, Duration refill, AbilityDisplay display) {
        this.id = id;
        this.mode = AbilityMode.STACKS;
        this.display = display;
        this.maxStacks = maxStacks;
        this.currentStacks = maxStacks;
        this.refillDuration = refill;
        this.lastRefillTime = Instant.now();
    }

    public void tick() {
        if (mode == AbilityMode.STACKS && currentStacks < maxStacks) {
            if (Instant.now().isAfter(lastRefillTime.plus(refillDuration))) {
                currentStacks++;
                lastRefillTime = Instant.now();
            }
        }
    }

    public boolean isActive() {
        if (mode != AbilityMode.COOLDOWN) return false;
        return Instant.now().isBefore(activeEndTime);
    }

    public int getLevelNumber() {
        return switch (mode) {
            case COOLDOWN -> {
                if (isActive()) yield 0; // Or show a specific 'Active' number if you prefer
                yield (int) Math.ceil(getRemainingMillis() / 1000.0);
            }
            case ULTIMATE -> (int) currentCharge;
            case STACKS   -> currentStacks;
        };
    }

    public float getBarProgress() {
        double progress = switch (mode) {
            case COOLDOWN -> {
                Instant now = Instant.now();
                if (isActive()) {
                    // While active, keep bar full (or fill it up if you want a 'cast' bar)
                    yield 0.99;
                } else {
                    // Standard cooldown drain
                    long totalWait = Duration.between(activeEndTime, cooldownEndTime).toMillis();
                    long remaining = Duration.between(now, cooldownEndTime).toMillis();
                    yield (totalWait == 0) ? 0.0 : (double) remaining / totalWait;
                }
            }
            case ULTIMATE -> maxCharge > 0 ? currentCharge / maxCharge : 0.0;
            case STACKS -> {
                if (currentStacks >= maxStacks) yield 1.0;
                long refillMillis = refillDuration.toMillis();
                if (refillMillis <= 0) yield 1.0;
                long elapsed = Duration.between(lastRefillTime, Instant.now()).toMillis();
                yield (double) elapsed / refillMillis;
            }
        };
        // Player#setExp rejects NaN and values outside 0..1
        if (Double.isNaN(progress)) return 0.0f;
        return (float) Math.min(0.99f, Math.max(0.0f, progress));
    }

    public boolean isExpired() {
        if (mode == AbilityMode.COOLDOWN) return Instant.now().isAfter(cooldownEndTime);
        return false;
    }

    // Getters/Setters
    public void addCharge(double val) { this.currentCharge = Math.min(maxCharge, currentCharge + val); }
    public void setCharge(double val) { this.currentCharge = val; }
    public void reduceCooldown(Duration d) { this.cooldownEndTime = this.cooldownEndTime.minus(d); }

    public boolean consumeStack() {
        if (mode == AbilityMode.STACKS && currentStacks > 0) {
            if (currentStacks == maxStacks) lastRefillTime = Instant.now();
            currentStacks--;
            return true;
        }
        return false;
    }

    public String getId() { return id; }
    public AbilityMode getMode() { return mode; }
    public AbilityDisplay getDisplay() { return display; }
    public void setDisplay(AbilityDisplay d) { this.display = d; }

    public long getRemainingMillis() {
        return Math.max(0, Duration.between(Instant.now(), cooldownEndTime).toMillis());
    }

    public void forceStopActive() {
        if (mode == AbilityMode.COOLDOWN && isActive()) {
            Instant now = Instant.now();
            // Calculate how much time was left in the "active" phase
            Duration remainingActive = Duration.between(now, activeEndTime);

            // End the active phase now
            this.activeEndTime = now;

            // Pull the cooldown end time forward so the player doesn't
            // wait for the "unused" active time PLUS the cooldown.
            this.cooldownEndTime = this.cooldownEndTime.minus(remainingActive);
        }
    }

    public double getCurrentCharge() { return currentCharge; }
    public double getMaxCharge() { return maxCharge; }
    public int getAvailableStacks() { return currentStacks; }
    public int getMaxStacks() { return maxStacks; }
}