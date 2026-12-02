package com.quackers29.businesscraft.network.packets.ui;

import java.util.UUID;
import java.util.Map;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.ClientPacketDispatcher;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;

/**
 * Packet containing town map data sent from server to client.
 * Contains basic information about all towns for map display.
 */
public class TownMapDataResponsePacket implements BCPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(TownMapDataResponsePacket.class);
    private static final int MAX_STRING_LENGTH = 32767;
    
    private final Map<UUID, TownMapInfo> townData = new HashMap<>();

    public TownMapDataResponsePacket() {
    }

    public void addTown(UUID id, String name, BlockPos position, int population, int touristCount) {
        townData.put(id, new TownMapInfo(id, name, position, population, touristCount));
    }

    public Map<UUID, TownMapInfo> getTownData() {
        return townData;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeInt(townData.size());
        
        for (TownMapInfo town : townData.values()) {
            buf.writeUUID(town.id);
            buf.writeUtf(town.name, MAX_STRING_LENGTH);
            buf.writeBlockPos(town.position);
            buf.writeInt(town.population);
            buf.writeInt(town.touristCount);
        }
    }
    
    public static TownMapDataResponsePacket decode(FriendlyByteBuf buf) {
        TownMapDataResponsePacket packet = new TownMapDataResponsePacket();
        
        int townCount = ServerPacketGuards.readBoundedSize(buf);
        for (int i = 0; i < townCount; i++) {
            UUID id = buf.readUUID();
            String name = buf.readUtf(MAX_STRING_LENGTH);
            BlockPos position = buf.readBlockPos();
            int population = buf.readInt();
            int touristCount = buf.readInt();
            
            packet.addTown(id, name, position, population, touristCount);
        }
        
        return packet;
    }
    
    public void handle(PacketContext context) {
        context.enqueueWork(() -> ClientPacketDispatcher.dispatch(this));
    }
    
    public static class TownMapInfo {
        public final UUID id;
        public final String name;
        public final BlockPos position;
        public final int population;
        public final int touristCount;
        
        public TownMapInfo(UUID id, String name, BlockPos position, int population, int touristCount) {
            this.id = id;
            this.name = name;
            this.position = position;
            this.population = population;
            this.touristCount = touristCount;
        }
    }
}
