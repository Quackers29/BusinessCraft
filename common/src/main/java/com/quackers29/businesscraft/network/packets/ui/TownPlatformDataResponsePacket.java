package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.mc.McCoords;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.ClientPacketDispatcher;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import com.quackers29.businesscraft.platform.DestinationMode;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.town.Town;

import java.util.UUID;
import java.util.Set;
import java.util.Map;
import java.util.HashMap;

/**
 * Packet sent from server to client containing detailed platform data for a
 * specific town.
 * This includes platform positions, paths, and enabled destinations.
 */
public class TownPlatformDataResponsePacket implements BCPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(TownPlatformDataResponsePacket.class);
    private static final int MAX_STRING_LENGTH = 32767;

    private final UUID townId;
    private final Map<UUID, PlatformInfo> platforms = new java.util.LinkedHashMap<>();
    private TownInfo townInfo;

    public TownPlatformDataResponsePacket(UUID townId) {
        this.townId = townId;
    }

    /** Everything the client shows about a town's platforms, read from the town so no chunk is needed. */
    public static TownPlatformDataResponsePacket of(Town town) {
        TownPlatformDataResponsePacket packet = new TownPlatformDataResponsePacket(town.getId());
        packet.setTownInfo(town.getName(), (int) town.getPopulation(), (int) town.getTouristCount(),
                town.getBoundaryRadius());
        for (Platform platform : town.getPlatformManager().getPlatforms()) {
            packet.addPlatform(platform.getId(), platform.getName(), platform.isEnabled(), McCoords.pos(platform.getStartPos()),
                    McCoords.pos(platform.getEndPos()), platform.getEnabledDestinations(), platform.getSearchRadius(),
                    platform.getSpread(), McCoords.pos(platform.getInterfacePos()), platform.getDestinationMode());
        }
        return packet;
    }

    public void addPlatform(UUID platformId, String name, boolean enabled,
            BlockPos startPos, BlockPos endPos, Set<UUID> enabledDestinations,
            int searchRadius, int spread, BlockPos interfacePos, DestinationMode destinationMode) {
        platforms.put(platformId, new PlatformInfo(platformId, name, enabled, startPos, endPos, enabledDestinations,
                searchRadius, spread, interfacePos, destinationMode));
    }

    public void setTownInfo(String name, int population, int touristCount, int boundaryRadius) {
        this.townInfo = new TownInfo(name, population, touristCount, boundaryRadius);
    }

    public UUID getTownId() {
        return townId;
    }

    public Map<UUID, PlatformInfo> getPlatforms() {
        return platforms;
    }

    public TownInfo getTownInfo() {
        return townInfo;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(townId);

        buf.writeBoolean(townInfo != null);
        if (townInfo != null) {
            buf.writeUtf(townInfo.name, MAX_STRING_LENGTH);
            buf.writeInt(townInfo.population);
            buf.writeInt(townInfo.touristCount);
            buf.writeInt(townInfo.boundaryRadius);
        }

        buf.writeInt(platforms.size());

        for (PlatformInfo platform : platforms.values()) {
            buf.writeUUID(platform.id);
            buf.writeUtf(platform.name, MAX_STRING_LENGTH);
            buf.writeBoolean(platform.enabled);

            buf.writeBoolean(platform.startPos != null);
            if (platform.startPos != null) {
                buf.writeBlockPos(platform.startPos);
            }

            buf.writeBoolean(platform.endPos != null);
            if (platform.endPos != null) {
                buf.writeBlockPos(platform.endPos);
            }

            buf.writeInt(platform.enabledDestinations.size());
            for (UUID destId : platform.enabledDestinations) {
                buf.writeUUID(destId);
            }

            buf.writeUtf(platform.destinationMode.toConfigValue());
            buf.writeInt(platform.searchRadius);
            buf.writeInt(platform.spread);
            buf.writeBoolean(platform.interfacePos != null);
            if (platform.interfacePos != null) {
                buf.writeBlockPos(platform.interfacePos);
            }
        }
    }

    public static TownPlatformDataResponsePacket decode(FriendlyByteBuf buf) {
        UUID townId = buf.readUUID();
        TownPlatformDataResponsePacket packet = new TownPlatformDataResponsePacket(townId);

        boolean hasTownInfo = buf.readBoolean();
        if (hasTownInfo) {
            String townName = buf.readUtf(MAX_STRING_LENGTH);
            int population = buf.readInt();
            int touristCount = buf.readInt();
            int boundaryRadius = buf.readInt();
            packet.setTownInfo(townName, population, touristCount, boundaryRadius);
        }

        int platformCount = ServerPacketGuards.readBoundedSize(buf);
        for (int i = 0; i < platformCount; i++) {
            UUID platformId = buf.readUUID();
            String name = buf.readUtf(MAX_STRING_LENGTH);
            boolean enabled = buf.readBoolean();

            boolean hasStartPos = buf.readBoolean();
            BlockPos startPos = hasStartPos ? buf.readBlockPos() : null;

            boolean hasEndPos = buf.readBoolean();
            BlockPos endPos = hasEndPos ? buf.readBlockPos() : null;

            int destCount = ServerPacketGuards.readBoundedSize(buf);
            Set<UUID> enabledDestinations = new java.util.HashSet<>(destCount);
            for (int j = 0; j < destCount; j++) {
                enabledDestinations.add(buf.readUUID());
            }

            DestinationMode destinationMode = DestinationMode.fromConfig(buf.readUtf(), DestinationMode.AUTO);
            int searchRadius = buf.readInt();
            int spread = buf.readInt();
            boolean hasInterface = buf.readBoolean();
            BlockPos interfacePos = hasInterface ? buf.readBlockPos() : null;

            packet.addPlatform(platformId, name, enabled, startPos, endPos, enabledDestinations,
                    searchRadius, spread, interfacePos, destinationMode);
        }

        return packet;
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> ClientPacketDispatcher.dispatch(this));
    }

    public static class PlatformInfo {
        public final UUID id;
        public final String name;
        public final boolean enabled;
        public final BlockPos startPos;
        public final BlockPos endPos;
        public final Set<UUID> enabledDestinations;
        public final int searchRadius;
        public final int spread;
        public final BlockPos interfacePos;
        public final DestinationMode destinationMode;

        public PlatformInfo(UUID id, String name, boolean enabled, BlockPos startPos, BlockPos endPos,
                Set<UUID> enabledDestinations, int searchRadius, int spread, BlockPos interfacePos,
                DestinationMode destinationMode) {
            this.id = id;
            this.name = name;
            this.enabled = enabled;
            this.startPos = startPos;
            this.endPos = endPos;
            this.enabledDestinations = new java.util.HashSet<>(enabledDestinations);
            this.searchRadius = searchRadius;
            this.spread = spread;
            this.interfacePos = interfacePos;
            this.destinationMode = destinationMode;
        }

        /** The client's copy of the platform. */
        public Platform toPlatform() {
            Platform platform = new Platform(id);
            platform.setName(name);
            platform.setEnabled(enabled);
            platform.setStartPos(McCoords.coord(startPos));
            platform.setEndPos(McCoords.coord(endPos));
            platform.setSearchRadius(searchRadius);
            platform.setSpread(spread);
            platform.setInterfacePos(McCoords.coord(interfacePos));
            for (UUID destinationId : enabledDestinations) {
                platform.enableDestination(destinationId);
            }
            platform.setDestinationMode(destinationMode);
            return platform;
        }
    }

    public static class TownInfo {
        public final String name;
        public final int population;
        public final int touristCount;
        public final int boundaryRadius;

        public TownInfo(String name, int population, int touristCount, int boundaryRadius) {
            this.name = name;
            this.population = population;
            this.touristCount = touristCount;
            this.boundaryRadius = boundaryRadius;
        }
    }
}
