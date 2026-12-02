package com.quackers29.businesscraft.network.packets.storage;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.ClientPacketDispatcher;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.debug.DebugConfig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Client-bound packet that sends the current state of communal storage to the client.
 */
public class CommunalStorageResponsePacket implements BCPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(CommunalStorageResponsePacket.class);
    private final Map<Item, Long> storageItems;

    public CommunalStorageResponsePacket(Map<Item, Long> storageItems) {
        this.storageItems = new HashMap<>(storageItems);
    }

    public CommunalStorageResponsePacket(FriendlyByteBuf buf) {
        int size = ServerPacketGuards.readBoundedSize(buf);
        this.storageItems = new HashMap<>(size);
        for (int i = 0; i < size; i++) {
            String itemId = buf.readUtf();
            long count = buf.readLong();
            try {
                ResourceLocation resourceLocation = new ResourceLocation(itemId);
                Object itemObj = PlatformAccess.getRegistry().getItem(resourceLocation);
                if (itemObj instanceof Item item) {
                    storageItems.put(item, count);
                }
            } catch (Exception e) {
                LOGGER.error("Error decoding item: {}", itemId, e);
            }
        }
    }

    public void toBytes(FriendlyByteBuf buf) {
        List<Map.Entry<String, Long>> entries = new ArrayList<>(storageItems.size());
        for (Map.Entry<Item, Long> entry : storageItems.entrySet()) {
            Object itemIdObj = PlatformAccess.getRegistry().getItemKey(entry.getKey());
            if (itemIdObj instanceof ResourceLocation itemId) {
                entries.add(Map.entry(itemId.toString(), entry.getValue()));
            }
        }
        buf.writeInt(entries.size());
        for (Map.Entry<String, Long> entry : entries) {
            buf.writeUtf(entry.getKey());
            buf.writeLong(entry.getValue());
        }
    }
    
    /**
     * Static encode method needed by ModMessages registration
     */
    public static void encode(CommunalStorageResponsePacket msg, FriendlyByteBuf buf) {
        msg.toBytes(buf);
    }
    
    /**
     * Static decode method needed by ModMessages registration
     */
    public static CommunalStorageResponsePacket decode(FriendlyByteBuf buf) {
        return new CommunalStorageResponsePacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> ClientPacketDispatcher.dispatch(this));
    }
    
    /**
     * Returns the storage items
     */
    public Map<Item, Long> getStorageItems() {
        return storageItems;
    }
} 
