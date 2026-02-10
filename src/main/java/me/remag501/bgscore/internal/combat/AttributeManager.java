package me.remag501.bgscore.internal.combat;

import me.remag501.bgscore.api.combat.AttributeService;
import me.remag501.bgscore.api.namespace.NamespaceService;
import me.remag501.bgscore.internal.namespace.NamespaceManager;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;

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
}