package com.quackers29.businesscraft.testutil;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Server, level and player doubles that are allocated without running any vanilla constructor.
 * Only what is overridden or set here works; anything else a test touches fails loudly, which is
 * how a guard that reaches into the world too early is caught.
 */
public final class BareWorld {
    private static final Unsafe UNSAFE;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private BareWorld() {
    }

    @SuppressWarnings("unchecked")
    public static <T> T allocate(Class<T> type) {
        try {
            return (T) UNSAFE.allocateInstance(type);
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void setField(Class<?> owner, Object target, String name, Object value) {
        try {
            Field field = owner.getDeclaredField(name);
            UNSAFE.putObject(target, UNSAFE.objectFieldOffset(field), value);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(owner.getSimpleName() + "." + name, e);
        }
    }

    public static void setBoolean(Class<?> owner, Object target, String name, boolean value) {
        try {
            Field field = owner.getDeclaredField(name);
            UNSAFE.putBoolean(target, UNSAFE.objectFieldOffset(field), value);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(owner.getSimpleName() + "." + name, e);
        }
    }

    /** Marks a bare level as the client's copy of the world. */
    public static void setClientSide(BareLevel level) {
        try {
            Field field = Level.class.getDeclaredField("isClientSide");
            UNSAFE.putBoolean(level, UNSAFE.objectFieldOffset(field), true);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A server with no dimensions: {@code overworld()} is null and {@code getAllLevels()} is empty. */
    public static MinecraftServer server() {
        DedicatedServer server = allocate(DedicatedServer.class);
        setField(MinecraftServer.class, server, "levels", new LinkedHashMap<ResourceKey<Level>, ServerLevel>());
        return server;
    }

    public static Level level() {
        return level(null);
    }

    public static BareLevel level(DimensionDataStorage storage) {
        BareLevel level = allocate(BareLevel.class);
        level.server = server();
        setField(Level.class, level, "dimension", Level.OVERWORLD);
        level.storage = storage;
        level.chunkQueries = new ArrayList<>();
        level.loaded = new LinkedHashMap<>();
        level.savedMarks = new ArrayList<>();
        level.blockUpdates = new ArrayList<>();
        level.entities = new ArrayList<>();
        level.players = new ArrayList<>();
        return level;
    }

    public static BarePlayer player(ServerLevel level) {
        BarePlayer player = allocate(BarePlayer.class);
        player.testLevel = level;
        player.messages = new ArrayList<>();
        setField(net.minecraft.world.entity.player.Player.class, player, "gameProfile",
                new GameProfile(UUID.fromString("44444444-4444-4444-4444-444444444444"), "tester"));
        setField(Entity.class, player, "position", Vec3.ZERO);
        setField(Entity.class, player, "uuid", player.getGameProfile().getId());
        return player;
    }

    /** Chunks are loaded only where a block entity (possibly null) has been placed in {@link #loaded}. */
    public static class BareLevel extends ServerLevel {
        public MinecraftServer server;
        public DimensionDataStorage storage;
        public List<BlockPos> chunkQueries;
        public LinkedHashMap<BlockPos, BlockEntity> loaded;
        public long gameTime;
        /** Positions whose block entity was marked for saving. */
        public List<BlockPos> savedMarks;
        /** Positions a client block update was sent for. */
        public List<BlockPos> blockUpdates;
        /** Entities that area searches may find. */
        public List<Entity> entities;
        public List<ServerPlayer> players;

        private BareLevel() {
            super(null, null, null, null, null, null, null, false, 0L, null, false, null);
        }

        @Override
        public boolean hasChunkAt(BlockPos pos) {
            chunkQueries.add(pos);
            return loaded.containsKey(pos);
        }

        @Override
        public boolean isLoaded(BlockPos pos) {
            return loaded.containsKey(pos);
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            if (!loaded.containsKey(pos)) {
                throw new AssertionError("block entity lookup in an unloaded chunk at " + pos);
            }
            return loaded.get(pos);
        }

        @Override
        public void blockEntityChanged(BlockPos pos) {
            savedMarks.add(pos);
        }

        @Override
        public void sendBlockUpdated(BlockPos pos, BlockState oldState, BlockState newState, int flags) {
            blockUpdates.add(pos);
        }

        @Override
        public <T extends Entity> List<T> getEntities(EntityTypeTest<Entity, T> type, AABB area,
                Predicate<? super T> filter) {
            List<T> found = new ArrayList<>();
            for (Entity entity : entities) {
                T cast = type.tryCast(entity);
                if (cast != null && !cast.isRemoved() && area.contains(cast.position()) && filter.test(cast)) {
                    found.add(cast);
                }
            }
            return found;
        }

        /** Nobody is there to see particles or hear sounds. */
        @Override
        public <T extends ParticleOptions> int sendParticles(T particle, double x, double y, double z, int count,
                double dx, double dy, double dz, double speed) {
            return 0;
        }

        @Override
        public void playSound(Player player, double x, double y, double z, SoundEvent sound, SoundSource source,
                float volume, float pitch) {
        }

        @Override
        public List<ServerPlayer> players() {
            return players;
        }

        @Override
        public Iterable<Entity> getAllEntities() {
            return entities;
        }

        @Override
        public long getGameTime() {
            return gameTime;
        }

        @Override
        public MinecraftServer getServer() {
            return server;
        }

        @Override
        public DimensionDataStorage getDataStorage() {
            return storage;
        }
    }

    public static class BarePlayer extends ServerPlayer {
        private ServerLevel testLevel;
        public List<String> messages;
        public int permissionLevel;

        private BarePlayer() {
            super(null, null, null);
        }

        @Override
        public Level level() {
            return testLevel;
        }

        @Override
        public Component getName() {
            return Component.literal("tester");
        }

        @Override
        public void sendSystemMessage(Component message) {
            messages.add(message.getString());
        }

        @Override
        public boolean hasPermissions(int level) {
            return permissionLevel >= level;
        }

        @Override
        public MinecraftServer getServer() {
            return ((BareLevel) testLevel).getServer();
        }
    }
}
