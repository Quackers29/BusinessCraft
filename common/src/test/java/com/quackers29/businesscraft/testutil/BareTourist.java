package com.quackers29.businesscraft.testutil;

import com.quackers29.businesscraft.entity.TouristEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * A tourist allocated without vanilla constructors: it has a place, a journey, can stand, board
 * (recorded, no riding physics) and be removed.
 */
public class BareTourist extends TouristEntity {
    private UUID id;

    private BareTourist() {
        super(null, null);
    }

    public static BareTourist standing(Level level, BlockPos at, UUID originTownId) {
        BareTourist tourist = BareWorld.allocate(BareTourist.class);
        tourist.id = UUID.randomUUID();
        BareWorld.setField(Entity.class, tourist, "level", level);
        BareWorld.setField(Entity.class, tourist, "position", Vec3.atBottomCenterOf(at));
        BareWorld.setField(Entity.class, tourist, "passengers", com.google.common.collect.ImmutableList.of());
        BareWorld.setBoolean(Entity.class, tourist, "onGround", true);
        BareWorld.setField(TouristEntity.class, tourist, "originTownId", originTownId);
        BareWorld.setField(TouristEntity.class, tourist, "originTownName", "Origin");
        return tourist;
    }

    public void journey(UUID destinationTownId) {
        BareWorld.setField(TouristEntity.class, this, "destinationTownId", destinationTownId);
    }

    public void spawnedOn(UUID platformId) {
        BareWorld.setField(TouristEntity.class, this, "spawnPlatformId", platformId);
    }

    public void travelled(double blocks) {
        try {
            java.lang.reflect.Field field = TouristEntity.class.getDeclaredField("totalDistanceTraveled");
            field.setAccessible(true);
            field.setDouble(this, blocks);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public UUID getUUID() {
        return id;
    }

    @Override
    public boolean startRiding(Entity vehicle) {
        BareWorld.setField(Entity.class, this, "vehicle", vehicle);
        BareVehicles.addPassenger(vehicle, this);
        return true;
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        BareWorld.setField(Entity.class, this, "removalReason", reason);
    }
}
