package com.quackers29.businesscraft.service;

import com.quackers29.businesscraft.compat.create.CreateTrainAdapter;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.entity.vehicle.MinecartCommandBlock;
import net.minecraft.world.entity.vehicle.MinecartFurnace;
import net.minecraft.world.entity.vehicle.MinecartHopper;
import net.minecraft.world.entity.vehicle.MinecartSpawner;
import net.minecraft.world.entity.vehicle.MinecartTNT;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Regression: tourists rode cargo carts, and Create boarding ran server commands. */
class TouristVehicleManagerTest {

    @Test
    void onlyThePlainMinecartCarriesTourists() {
        assertTrue(TouristVehicleManager.isTouristMinecartType(Minecart.class));
        for (Class<?> type : List.of(MinecartChest.class, MinecartHopper.class, MinecartTNT.class,
                MinecartFurnace.class, MinecartSpawner.class, MinecartCommandBlock.class)) {
            assertFalse(TouristVehicleManager.isTouristMinecartType(type), type.getSimpleName());
        }
    }

    @Test
    void vehicleBoarding_hasNoCommandExecutionOrCreateClassReferences() throws IOException {
        for (Class<?> type : List.of(TouristVehicleManager.class, CreateTrainAdapter.class)) {
            String constants = classFile(type);
            for (String forbidden : List.of("net/minecraft/commands", "com/mojang/brigadier",
                    "createCommandSourceStack", "com/simibubi")) {
                assertFalse(constants.contains(forbidden), type.getSimpleName() + " references " + forbidden);
            }
        }
    }

    private static String classFile(Class<?> type) throws IOException {
        try (InputStream in = type.getResourceAsStream(type.getSimpleName() + ".class")) {
            assertNotNull(in);
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        }
    }
}
