package com.quackers29.businesscraft.service;

import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.compat.vehicle.VehicleBoardingRegistry;
import com.quackers29.businesscraft.testutil.BareTourist;
import com.quackers29.businesscraft.testutil.BareVehicles;
import com.quackers29.businesscraft.testutil.BareWorld;
import com.quackers29.businesscraft.testutil.McBootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class TouristVehicleManagerTest {
    private static final BlockPos START = new BlockPos(0, 64, 0);
    private static final BlockPos END = new BlockPos(8, 64, 0);
    private static final Vec3 ON_PATH = new Vec3(4.5, 64, 0.5);

    private final UUID town = UUID.randomUUID();
    private BareWorld.BareLevel level;
    private TouristVehicleManager manager;
    private BareTourist tourist;
    private boolean savedBoats;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        savedBoats = TouristConfig.get().boatsEnabled;
        level = BareWorld.level(null);
        manager = new TouristVehicleManager(VehicleBoardingRegistry.createDefault());
        tourist = BareTourist.standing(level, START, town);
        level.entities.add(tourist);
    }

    @AfterEach
    void tearDown() {
        TouristConfig.get().boatsEnabled = savedBoats;
    }

    private int boardAt(long time) {
        level.gameTime = time;
        return manager.mountTouristsToVehicles(level, START, END, 4, town);
    }

    private <T extends net.minecraft.world.entity.Entity> T add(Class<T> type) {
        T vehicle = BareVehicles.vehicle(type, level, ON_PATH);
        level.entities.add(vehicle);
        return vehicle;
    }

    @Test
    void aVehicleBoardsOnceItHasStoodStillSinceAnEarlierTick() {
        Minecart cart = add(Minecart.class);

        assertEquals(0, boardAt(20));
        assertEquals(1, boardAt(40));
        assertSame(cart, tourist.getVehicle());
    }

    /** Regression: a second overlapping platform saw no movement within the tick and boarded a moving cart. */
    @Test
    void overlappingPlatformsDoNotMakeAMovingCartLookStopped() {
        Minecart cart = add(Minecart.class);
        assertEquals(0, boardAt(20));
        assertEquals(0, boardAt(20), "first sighting, asked twice");

        BareVehicles.move(cart, ON_PATH.add(1, 0, 0));
        assertEquals(0, boardAt(40));
        assertEquals(0, boardAt(40), "still moving");

        assertEquals(1, boardAt(60));
    }

    @Test
    void anotherTownsTouristsAreLeftAlone() {
        add(Minecart.class);
        level.entities.set(0, BareTourist.standing(level, START, UUID.randomUUID()));

        boardAt(20);
        assertEquals(0, boardAt(40));
    }

    @Test
    void aSwitchedOffVehicleIsIgnored() {
        add(Boat.class);
        TouristConfig.get().boatsEnabled = false;
        boardAt(20);
        assertEquals(0, boardAt(40));

        TouristConfig.get().boatsEnabled = true;
        boardAt(60);
        assertEquals(1, boardAt(80));
    }
}
