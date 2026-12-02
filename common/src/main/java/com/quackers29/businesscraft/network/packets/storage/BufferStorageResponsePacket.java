package com.quackers29.businesscraft.network.packets.storage;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.Item;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.ClientPacketDispatcher;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.debug.DebugConfig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Client-bound packet that sends the current state of buffer storage to the client.
 */
public class BufferStorageResponsePacket implements BCPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(BufferStorageResponsePacket.class);
    private final Map<Item, Long> bufferItems;

    public BufferStorageResponsePacket(Map<Item, Long> bufferItems) {
        this.bufferItems = new HashMap<>(bufferItems);
    }

    public BufferStorageResponsePacket(FriendlyByteBuf buf) {
        int size = ServerPacketGuards.readBoundedSize(buf);
        this.bufferItems = new HashMap<>(size);
        for (int i = 0; i < size; i++) {
            String itemName = buf.readUtf();
            long count = buf.readLong();

            // Get the item from the registry
            try {
                Object itemObj = PlatformAccess.getRegistry().getItem(new ResourceLocation(itemName));
                if (itemObj instanceof Item item) {
                    bufferItems.put(item, count);
                } else {
                    LOGGER.warn("Failed to find item {} in registry", itemName);
                }
            } catch (Exception e) {
                LOGGER.error("Error decoding item: {}", itemName, e);
            }
        }
    }

    public void toBytes(FriendlyByteBuf buf) {
        List<Map.Entry<String, Long>> entries = new ArrayList<>(bufferItems.size());
        for (Map.Entry<Item, Long> entry : bufferItems.entrySet()) {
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
    public static void encode(BufferStorageResponsePacket msg, FriendlyByteBuf buf) {
        msg.toBytes(buf);
    }
    
    /**
     * Static decode method needed by ModMessages registration
     */
    public static BufferStorageResponsePacket decode(FriendlyByteBuf buf) {
        return new BufferStorageResponsePacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> ClientPacketDispatcher.dispatch(this));
    }
    
    /**
     * Returns the buffer items
     */
    public Map<Item, Long> getBufferItems() {
        return bufferItems;
    }
}
