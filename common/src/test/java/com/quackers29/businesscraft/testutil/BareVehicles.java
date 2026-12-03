package com.quackers29.businesscraft.testutil;

import com.google.common.collect.ImmutableList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Vehicles allocated without vanilla constructors: a class, an id, a place and passengers. */
public final class BareVehicles {
    private BareVehicles() {
    }

    public static <T extends Entity> T vehicle(Class<T> type, Level level, Vec3 position) {
        T vehicle = BareWorld.allocate(type);
        BareWorld.setField(Entity.class, vehicle, "uuid", UUID.randomUUID());
        BareWorld.setField(Entity.class, vehicle, "level", level);
        BareWorld.setField(Entity.class, vehicle, "passengers", ImmutableList.of());
        move(vehicle, position);
        return vehicle;
    }

    public static void move(Entity vehicle, Vec3 position) {
        BareWorld.setField(Entity.class, vehicle, "position", position);
    }

    public static void addPassenger(Entity vehicle, Entity passenger) {
        BareWorld.setField(Entity.class, vehicle, "passengers", ImmutableList.<Entity>builder()
                .addAll(vehicle.getPassengers()).add(passenger).build());
    }
}
