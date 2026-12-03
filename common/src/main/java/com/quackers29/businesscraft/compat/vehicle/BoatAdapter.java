package com.quackers29.businesscraft.compat.vehicle;

import com.quackers29.businesscraft.config.TouristConfig;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;

import java.util.List;

/**
 * The vanilla boat and raft (not the chest variants): one tourist per boat, so the other seat is
 * always left for a player to row from.
 */
public final class BoatAdapter implements VehicleBoardingAdapter {
    private static final int SEATS = 2;

    @Override
    public boolean isEnabled() {
        return TouristConfig.get().boatsEnabled;
    }

    @Override
    public boolean supports(Entity vehicle) {
        return vehicle.getClass() == Boat.class;
    }

    @Override
    public int board(Entity vehicle, List<? extends Entity> waiting) {
        List<Entity> aboard = vehicle.getPassengers();
        if (waiting.isEmpty() || aboard.size() >= SEATS
                || aboard.stream().anyMatch(passenger -> !(passenger instanceof Player))) {
            return 0;
        }
        return waiting.get(0).startRiding(vehicle) ? 1 : 0;
    }
}
