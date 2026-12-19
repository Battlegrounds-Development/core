package me.remag501.core.internal.oraxen;

import io.th0rgal.oraxen.mechanics.Mechanic;
import io.th0rgal.oraxen.mechanics.MechanicFactory;
import org.bukkit.configuration.ConfigurationSection;

public class BgsMechanicFactory extends MechanicFactory {

    public BgsMechanicFactory(String mechanicId) {
        super(mechanicId);
    }

    @Override
    public Mechanic parse(ConfigurationSection itemMechanicConfiguration) {
        Mechanic mechanic = new BgsMechanic(this, itemMechanicConfiguration);
        addToImplemented(mechanic); // Tells Oraxen this item officially uses your mechanic
        return mechanic;
    }
}