package com.quackers29.businesscraft.compat.vehicle;

import net.minecraft.world.entity.Entity;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/** The vehicles tourists can board. A loader may {@link #register} an adapter of its own. */
public final class VehicleBoardingRegistry {
    private static final VehicleBoardingRegistry SHARED = createDefault();

    private final List<VehicleBoardingAdapter> adapters = new CopyOnWriteArrayList<>();

    public static VehicleBoardingRegistry shared() {
        return SHARED;
    }

    /** A registry with the built-in minecart, boat and Create seat adapters. */
    public static VehicleBoardingRegistry createDefault() {
        VehicleBoardingRegistry registry = new VehicleBoardingRegistry();
        registry.register(new CreateContraptionAdapter());
        registry.register(new BoatAdapter());
        registry.register(new MinecartAdapter());
        return registry;
    }

    /** Adds an adapter that takes precedence over those already registered. */
    public void register(VehicleBoardingAdapter adapter) {
        adapters.add(0, adapter);
    }

    /** The adapter for this vehicle, whether or not it is switched on. */
    public Optional<VehicleBoardingAdapter> adapterFor(Entity vehicle) {
        for (VehicleBoardingAdapter adapter : adapters) {
            if (adapter.supports(vehicle)) {
                return Optional.of(adapter);
            }
        }
        return Optional.empty();
    }

    public boolean isTouristVehicle(Entity vehicle) {
        return adapterFor(vehicle).isPresent();
    }
}
