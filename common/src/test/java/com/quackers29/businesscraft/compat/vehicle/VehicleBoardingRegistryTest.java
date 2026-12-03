package com.quackers29.businesscraft.compat.vehicle;

import com.quackers29.businesscraft.testutil.BareTourist;
import com.quackers29.businesscraft.testutil.BareVehicles;
import com.quackers29.businesscraft.testutil.BareWorld;
import com.quackers29.businesscraft.testutil.McBootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.ChestBoat;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.entity.vehicle.MinecartCommandBlock;
import net.minecraft.world.entity.vehicle.MinecartFurnace;
import net.minecraft.world.entity.vehicle.MinecartHopper;
import net.minecraft.world.entity.vehicle.MinecartSpawner;
import net.minecraft.world.entity.vehicle.MinecartTNT;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** MA.18: which entities are tourist vehicles and how each one seats passengers. */
class VehicleBoardingRegistryTest {

    public static final class Contraption {
        final Map<UUID, Integer> mapping = new HashMap<>();

        public List<String> getSeats() {
            return List.of("a", "b", "c");
        }

        public Map<UUID, Integer> getSeatMapping() {
            return mapping;
        }

        public List<String> seats() {
            return List.of("a");
        }

        public Map<UUID, Integer> riders() {
            return mapping;
        }
    }

    /** An entity that does nothing, as a base for contraption stand-ins. */
    public abstract static class StandInEntity extends Entity {
        StandInEntity() {
            super(null, null);
        }

        @Override
        protected void defineSynchedData() {
        }

        @Override
        protected void readAdditionalSaveData(CompoundTag tag) {
        }

        @Override
        protected void addAdditionalSaveData(CompoundTag tag) {
        }
    }

    /** The method names Create uses on Forge 1.20.1. */
    public static class ForgeContraptionEntity extends StandInEntity {
        Contraption contraption;
        List<Integer> filled;

        public Contraption getContraption() {
            return contraption;
        }

        public void addSittingPassenger(Entity passenger, int seat) {
            filled.add(seat);
        }
    }

    /** A subclass, as Create's carriages and bearings are of its base contraption entity. */
    public static final class CarriageEntity extends ForgeContraptionEntity {
    }

    /** A stand-in for a loader whose Create build names the methods differently. */
    public static final class FabricContraptionEntity extends StandInEntity {
        Contraption contraption;
        List<Integer> filled;

        public Contraption contraption() {
            return contraption;
        }

        public void sit(Entity passenger, int seat) {
            filled.add(seat);
        }
    }

    private static final CreateSeatSignature OTHER = new CreateSeatSignature("contraption", "seats", "riders", "sit");

    private static Level level;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
        level = BareWorld.level(null);
    }

    private static <T extends Entity> T vehicle(Class<T> type) {
        return BareVehicles.vehicle(type, level, Vec3.ZERO);
    }

    private static List<BareTourist> waiting(int count) {
        List<BareTourist> tourists = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            tourists.add(BareTourist.standing(level, BlockPos.ZERO, UUID.randomUUID()));
        }
        return tourists;
    }

    private static ForgeContraptionEntity contraption(Class<? extends ForgeContraptionEntity> type) {
        ForgeContraptionEntity entity = vehicle(type);
        entity.contraption = new Contraption();
        entity.filled = new ArrayList<>();
        return entity;
    }

    private static int board(VehicleBoardingRegistry registry, Entity vehicle, int tourists) {
        return registry.adapterFor(vehicle).orElseThrow().board(vehicle, waiting(tourists));
    }

    @Test
    void onlyThePlainMinecartCarriesTourists_andOnlyOne() {
        VehicleBoardingRegistry registry = VehicleBoardingRegistry.createDefault();
        Minecart cart = vehicle(Minecart.class);

        assertInstanceOf(MinecartAdapter.class, registry.adapterFor(cart).orElseThrow());
        assertEquals(1, board(registry, cart, 3));
        assertEquals(0, board(registry, cart, 3));
        for (Class<? extends Entity> type : List.of(MinecartChest.class, MinecartHopper.class, MinecartTNT.class,
                MinecartFurnace.class, MinecartSpawner.class, MinecartCommandBlock.class)) {
            assertFalse(registry.isTouristVehicle(vehicle(type)), type.getSimpleName());
        }
    }

    @Test
    void anEmptyBoatTakesOneTourist_leavingASeatForARower() {
        VehicleBoardingRegistry registry = VehicleBoardingRegistry.createDefault();
        Boat boat = vehicle(Boat.class);

        assertInstanceOf(BoatAdapter.class, registry.adapterFor(boat).orElseThrow());
        assertEquals(1, board(registry, boat, 3));
        assertEquals(0, board(registry, boat, 3));
        assertEquals(1, boat.getPassengers().size());
        assertFalse(registry.isTouristVehicle(vehicle(ChestBoat.class)));
    }

    @Test
    void aTouristJoinsAPlayerInABoat_butNotAFullOne() {
        VehicleBoardingRegistry registry = VehicleBoardingRegistry.createDefault();
        Boat boat = vehicle(Boat.class);
        BareVehicles.addPassenger(boat, BareWorld.player(null));
        assertEquals(1, board(registry, boat, 2));

        Boat full = vehicle(Boat.class);
        BareVehicles.addPassenger(full, BareWorld.player(null));
        BareVehicles.addPassenger(full, BareWorld.player(null));
        assertEquals(0, board(registry, full, 1));
    }

    @Test
    void forgeCreateContraption_seatsOnlyFreeSeats_includingSubclasses() {
        VehicleBoardingRegistry registry = VehicleBoardingRegistry.createDefault();
        for (Class<? extends ForgeContraptionEntity> type : List.of(ForgeContraptionEntity.class, CarriageEntity.class)) {
            ForgeContraptionEntity entity = contraption(type);
            entity.contraption.mapping.put(UUID.randomUUID(), 1);

            assertInstanceOf(CreateContraptionAdapter.class, registry.adapterFor(entity).orElseThrow());
            assertEquals(2, board(registry, entity, 3));
            assertEquals(List.of(0, 2), entity.filled.stream().sorted().toList());
        }
    }

    @Test
    void createContraption_seatsNoMoreThanAreWaiting_andNothingWhileUnassembled() {
        VehicleBoardingRegistry registry = VehicleBoardingRegistry.createDefault();
        ForgeContraptionEntity entity = contraption(ForgeContraptionEntity.class);
        assertEquals(1, board(registry, entity, 1));

        entity.contraption = null;
        assertEquals(0, board(registry, entity, 1));
    }

    @Test
    void anotherCreateSignatureCanBeRegistered() {
        VehicleBoardingRegistry registry = VehicleBoardingRegistry.createDefault();
        FabricContraptionEntity entity = vehicle(FabricContraptionEntity.class);
        entity.contraption = new Contraption();
        entity.filled = new ArrayList<>();
        assertFalse(registry.isTouristVehicle(entity));

        registry.register(new CreateContraptionAdapter(CreateSeatSignature.CREATE_1_20_1, OTHER));

        assertEquals(1, board(registry, entity, 3));
        assertEquals(List.of(0), entity.filled);
        assertEquals(3, board(registry, contraption(ForgeContraptionEntity.class), 3));
    }

    @Test
    void aContraptionWithADifferentSeatApi_seatsNobody() {
        CreateContraptionAdapter adapter = new CreateContraptionAdapter(
                new CreateSeatSignature("getContraption", "noSuchMethod", "getSeatMapping", "addSittingPassenger"));
        ForgeContraptionEntity entity = contraption(ForgeContraptionEntity.class);

        assertEquals(0, adapter.board(entity, waiting(1)));
        assertTrue(entity.filled.isEmpty());
    }

    @Test
    void otherEntitiesAreNotVehicles() {
        VehicleBoardingRegistry registry = VehicleBoardingRegistry.createDefault();
        assertFalse(registry.isTouristVehicle(waiting(1).get(0)));
        assertFalse(registry.isTouristVehicle(BareWorld.allocate(ServerPlayer.class)));
    }

    /** Regression: Create boarding ran server commands. */
    @Test
    void vehicleBoarding_hasNoCommandExecutionOrCreateClassReferences() throws IOException {
        for (Class<?> type : List.of(VehicleBoardingRegistry.class, CreateContraptionAdapter.class,
                CreateSeatSignature.class, MinecartAdapter.class, BoatAdapter.class)) {
            String constants;
            try (InputStream in = type.getResourceAsStream(type.getSimpleName() + ".class")) {
                assertNotNull(in);
                constants = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
            }
            for (String forbidden : List.of("net/minecraft/commands", "com/mojang/brigadier",
                    "createCommandSourceStack", "com/simibubi")) {
                assertFalse(constants.contains(forbidden), type.getSimpleName() + " references " + forbidden);
            }
        }
    }
}
