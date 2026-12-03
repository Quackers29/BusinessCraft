package com.quackers29.businesscraft.compat.vehicle;

import net.minecraft.world.entity.Entity;

import java.util.List;

/**
 * One kind of vehicle tourists can board. The caller decides when a vehicle is stopped; the adapter
 * only recognises its vehicles and seats passengers in them.
 */
public interface VehicleBoardingAdapter {

    /** False when the server config switches this vehicle off. */
    boolean isEnabled();

    boolean supports(Entity vehicle);

    /**
     * Seats waiting passengers in a supported, stopped vehicle.
     *
     * @param waiting passengers that are not riding anything, in boarding order
     * @return how many were seated
     */
    int board(Entity vehicle, List<? extends Entity> waiting);
}
