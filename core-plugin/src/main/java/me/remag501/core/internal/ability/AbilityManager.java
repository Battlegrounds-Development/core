package me.remag501.core.internal.ability;

import me.remag501.core.api.ability.AbilityDisplay;
import me.remag501.core.api.ability.AbilityService;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class AbilityManager implements AbilityService {

    private final Map<UUID, Map<String, AbilityState>> storage = new ConcurrentHashMap<>();
    private final Map<UUID, String> xpBarOwners = new ConcurrentHashMap<>();

    public void onTick() {
        for (UUID uuid : storage.keySet()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) continue;

            try {
                tickPlayer(uuid, player, storage.get(uuid));
            } catch (RuntimeException e) {
                // One bad ability state must not stop every other player's abilities from ticking
                Bukkit.getLogger().log(Level.SEVERE, "[BGSCore] Ability tick failed for " + player.getName(), e);
            }
        }
    }

    private void tickPlayer(UUID uuid, Player player, Map<String, AbilityState> abilities) {
        if (abilities == null) return;
        abilities.values().forEach(AbilityState::tick);

        updateXPBar(player, abilities);

        // Cleanup expired cooldowns
        abilities.entrySet().removeIf(entry -> {
            boolean expired = entry.getValue().isExpired();
            if (expired && entry.getKey().equals(xpBarOwners.get(uuid))) {
                xpBarOwners.remove(uuid);
                player.setLevel(0);
                player.setExp(0);
            }
            return expired;
        });
    }

    private void updateXPBar(Player player, Map<String, AbilityState> abilities) {
        String ownerId = xpBarOwners.get(player.getUniqueId());
        if (ownerId == null) return;

        AbilityState state = abilities.get(ownerId);
        if (state != null && state.getDisplay() == AbilityDisplay.XP_BAR) {
            player.setLevel(state.getLevelNumber());
            player.setExp(state.getBarProgress());
        }
    }

    private void register(UUID p, AbilityState state) {
        storage.computeIfAbsent(p, k -> new HashMap<>()).put(state.getId(), state);

        if (state.getDisplay() == AbilityDisplay.XP_BAR) {
            String currentOwner = xpBarOwners.get(p);
            // Cooldowns/Stacks (Timed) usually take priority over static Charges for feedback
            if (currentOwner == null || state.getMode() != AbilityMode.ULTIMATE) {
                xpBarOwners.put(p, state.getId());
            }
        }
    }

    private AbilityState get(UUID p, String id) {
        return storage.getOrDefault(p, Collections.emptyMap()).get(id);
    }

    // --- MODEL 1: COOLDOWNS ---

    @Override
    public void startCooldown(UUID p, String id, Duration time, AbilityDisplay display) {
        register(p, new AbilityState(id, time, display));
    }

    @Override
    public void reduceCooldown(UUID p, String id, Duration amount) {
        AbilityState state = get(p, id);
        if (state != null) state.reduceCooldown(amount);
    }

    @Override
    public void stopChanneling(UUID p, String id) {
        AbilityState state = get(p, id);
        if (state != null) {
            state.forceStopActive();

            // Optional: Provide immediate feedback to the XP bar
            Player player = Bukkit.getPlayer(p);
            if (player != null && id.equals(xpBarOwners.get(p))) {
                player.setExp(state.getBarProgress());
            }
        }
    }


    @Override
    public long getRemainingMillis(UUID p, String id) {
        AbilityState state = get(p, id);
        if (state == null || state.getMode() != AbilityMode.COOLDOWN) return 0;
        return state.getRemainingMillis();
    }

    @Override
    public void start(UUID p, String id, Duration activeTime, Duration cooldownTime, AbilityDisplay display) {
        // This uses the new constructor we added to AbilityState
        register(p, new AbilityState(id, activeTime, cooldownTime, display));
    }

    @Override
    public boolean isActive(UUID p, String id) {
        AbilityState state = get(p, id);
        return state != null && state.isActive();
    }

    // --- MODEL 2: ULTIMATES ---

    @Override
    public void setupUltimate(UUID p, String id, double max, AbilityDisplay display) {
        register(p, new AbilityState(id, max, display));
    }

    @Override
    public void addCharge(UUID p, String id, double amount) {
        AbilityState state = get(p, id);
        if (state != null) state.addCharge(amount);
    }

    @Override
    public void setCharge(UUID p, String id, double value) {
        AbilityState state = get(p, id);
        if (state != null) state.setCharge(value);
    }

    @Override
    public double getCurrentCharge(UUID p, String id) {
        AbilityState state = get(p, id);
        return (state != null) ? state.getCurrentCharge() : 0;
    }

    @Override
    public double getMaxCharge(UUID p, String id) {
        AbilityState state = get(p, id);
        return (state != null) ? state.getMaxCharge() : 0;
    }

    // --- MODEL 3: STACKS ---

    @Override
    public void setupStocks(UUID p, String id, int max, Duration refill, AbilityDisplay display) {
        register(p, new AbilityState(id, max, refill, display));
    }

    @Override
    public boolean consumeStack(UUID p, String id) {
        AbilityState state = get(p, id);
        return state != null && state.consumeStack();
    }

    @Override
    public int getAvailableStacks(UUID p, String id) {
        AbilityState state = get(p, id);
        return (state != null) ? state.getAvailableStacks() : 0;
    }

    @Override
    public int getMaxStacks(UUID p, String id) {
        AbilityState state = get(p, id);
        return (state != null) ? state.getMaxStacks() : 0;
    }

    // --- SHARED UTILITIES ---

    @Override
    public boolean isReady(UUID p, String id) {
        AbilityState state = get(p, id);
        if (state == null) return true;

        return switch (state.getMode()) {
            case COOLDOWN -> state.isExpired() && !state.isActive();
            case ULTIMATE -> state.getCurrentCharge() >= state.getMaxCharge();
            case STACKS   -> state.getAvailableStacks() > 0;
        };
    }

    @Override
    public double getPercentage(UUID p, String id) {
        AbilityState state = get(p, id);
        return (state != null) ? state.getBarProgress() : 1.0;
    }

    @Override
    public void reset(UUID p, String id) {
        if (id.equals(xpBarOwners.get(p))) {
            xpBarOwners.remove(p);
            Player player = Bukkit.getPlayer(p);
            if (player != null) {
                player.setLevel(0);
                player.setExp(0);
            }
        }
        Optional.ofNullable(storage.get(p)).ifPresent(m -> m.remove(id));
    }
}