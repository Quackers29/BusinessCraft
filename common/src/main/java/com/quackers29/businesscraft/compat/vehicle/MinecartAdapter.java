package com.quackers29.businesscraft.compat.vehicle;

import com.quackers29.businesscraft.config.TouristConfig;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.Minecart;

import java.util.List;

/**
 * The plain rideable minecart: one tourist, only when empty. Chest, hopper, TNT, furnace, spawner
 * and command block carts do not carry tourists.
 */
public final class MinecartAdapter implements VehicleBoardingAdapter {

    @Override
    public boolean isEnabled() {
        return TouristConfig.get().minecartsEnabled;
    }

    @Override
    public boolean supports(Entity vehicle) {
        return vehicle.getClass() == Minecart.class;
    }

    @Override
    public int board(Entity vehicle, List<? extends Entity> waiting) {
        if (waiting.isEmpty() || !vehicle.getPassengers().isEmpty()) {
            return 0;
        }
        return waiting.get(0).startRiding(vehicle) ? 1 : 0;
    }
}
