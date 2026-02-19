package me.remag501.bgscore.internal.combat;

import me.remag501.bgscore.api.combat.AttributeService;
import me.remag501.bgscore.api.namespace.NamespaceService;
import me.remag501.bgscore.internal.namespace.NamespaceManager;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Objects;

public class AttributeManager implements AttributeService {

    private final NamespaceManager namespaceManager;

    public AttributeManager(NamespaceManager namespaceManager) {
        this.namespaceManager = namespaceManager;
    }

    @Override
    public void addModifier(Player player, Attribute attribute, String source, double amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;

        NamespacedKey key = namespaceManager.key(source);

        // 1.21.1+ Direct Removal
        instance.removeModifier(key);

        // 1.21.1+ AttributeModifier Constructor
        // Note: ADD_SCALAR is the standard for % bonuses (e.g., 0.2 = +20%)
        AttributeModifier modifier = new AttributeModifier(
                key,
                amount,
                AttributeModifier.Operation.ADD_SCALAR
        );

        instance.addModifier(modifier);
    }

    @Override
    public void removeModifier(Player player, Attribute attribute, String source) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;

        // One-line removal by key
        instance.removeModifier(namespaceManager.key(source));
    }

    public void resetSource(Player player, String source) {
        NamespacedKey key = namespaceManager.key(source);

        // Use the Registry to iterate through every registered attribute in the game
        Registry.ATTRIBUTE.forEach(attribute -> {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance == null) return;

            // Removes the modifier by its NamespacedKey
            instance.removeModifier(key);
        });
    }

    @Override
    public void globalReset(Player player) {
        // Iterate through the modern Registry
        Registry.ATTRIBUTE.forEach(attribute -> {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance == null) return;

            // Create a copy of the modifiers list to avoid ConcurrentModificationException
            // while removing them in a loop
            for (AttributeModifier modifier : new ArrayList<>(instance.getModifiers())) {
                instance.removeModifier(modifier);
            }
        });

        // Optional: Reset health to current max to prevent phantom hearts
        double maxHealth = Objects.requireNonNull(player.getAttribute(Attribute.MAX_HEALTH)).getValue();
        if (player.getHealth() > maxHealth) {
            player.setHealth(maxHealth);
        }
    }

    @Override
    public void applyMaxAbsorption(Player player, String source, double amount) {
        AttributeInstance instance = player.getAttribute(Attribute.MAX_ABSORPTION);
        if (instance == null) return;

        NamespacedKey key = namespaceManager.key(source);

        // Always remove existing to prevent stacking duplicates on re-equip
        instance.removeModifier(key);

        // Use ADD_NUMBER because Absorption base is 0.0
        AttributeModifier modifier = new AttributeModifier(
                key,
                amount,
                AttributeModifier.Operation.ADD_NUMBER
        );

        instance.addModifier(modifier);
    }

}