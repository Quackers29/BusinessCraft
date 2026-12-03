package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.api.ITownDataProvider;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.menu.PaymentBoardMenu;
import com.quackers29.businesscraft.network.packets.storage.BufferSlotStorageResponsePacket;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.service.TownStockService;
import com.quackers29.businesscraft.util.BCIds;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.function.Function;

/**
 * Carries the town's resource, escrow and wanted amounts in the Town Interface update tag and holds
 * the client's copy of them. Everything else reaches the client in view-model packets.
 */
public class ClientSyncHelper {
    private static final Logger LOGGER = LoggerFactory.getLogger(ClientSyncHelper.class);

    // Client-side caches (using Long for large-scale economies)
    private final Map<Item, Long> clientResources = new HashMap<>();
    private final Map<Item, Long> clientEscrowedResources = new HashMap<>();
    private final Map<Item, Long> clientWantedResources = new HashMap<>();

    /**
     * Adds resource data to the provided tag for client-side rendering
     * This centralizes our resource serialization logic in one place
     */
    public void syncResourcesForClient(CompoundTag tag, ITownDataProvider provider) {
        if (provider == null)
            return;

        DebugConfig.debug(LOGGER, DebugConfig.PLATFORM_SYSTEM,
                "ClientSyncHelper.syncResourcesForClient - provider resources size: {}",
                provider.getAllResources().size());

        // Create a resources tag
        CompoundTag resourcesTag = new CompoundTag();

        // Add all resources to the tag
        TownStockService.itemView(provider.getAllResources()).forEach((item, count) -> {
            Object keyObj = PlatformAccess.getRegistry().getItemKey(item);
            if (keyObj != null) {
                resourcesTag.putLong(keyObj.toString(), count);
            } else {
                LOGGER.warn("Skipping invalid item {} in resources sync (null registry key)", item);
            }
        });

        // Add resources tag to the update tag
        tag.put("clientResources", resourcesTag);
    }

    /**
     * Loads resources from the provided tag into the client-side cache
     * This centralizes our resource deserialization logic in one place
     */
    public void loadResourcesFromTag(CompoundTag tag) {
        if (tag.contains("clientResources")) {
            CompoundTag resourcesTag = tag.getCompound("clientResources");
            DebugConfig.debug(LOGGER, DebugConfig.SYNC_HELPERS,
                    "ClientSyncHelper: Loading resources from NBT. Keys: {}", resourcesTag.getAllKeys().size());

            clientResources.clear();

            for (String key : resourcesTag.getAllKeys()) {
                try {
                    ResourceLocation resourceLocation = BCIds.parse(key);
                    Object itemObj = PlatformAccess.getRegistry().getItem(resourceLocation);

                    if (itemObj instanceof net.minecraft.world.item.Item item) {
                        if (item != null && item != Items.AIR) {
                            long count = resourcesTag.getLong(key);
                            clientResources.put(item, count);
                            DebugConfig.debug(LOGGER, DebugConfig.SYNC_HELPERS,
                                    "  - Loaded resource: {} = {}", key, count);
                        } else {
                            LOGGER.warn("  - Item resolved to null or AIR for key: {}", key);
                        }
                    } else {
                        LOGGER.warn("  - Item registry object is not an Item for key: {}", key);
                    }
                } catch (Exception e) {
                    LOGGER.error("Error loading client resource: {}", key, e);
                }
            }
            DebugConfig.debug(LOGGER, DebugConfig.SYNC_HELPERS,
                    "ClientSyncHelper: Finished loading. Total resources: {}", clientResources.size());
        } else {
            DebugConfig.debug(LOGGER, DebugConfig.SYNC_HELPERS,
                    "ClientSyncHelper: No 'clientResources' tag found in update");
        }
    }

    public void syncEscrowedResourcesForClient(CompoundTag tag, Town town) {
        if (town == null)
            return;

        Map<Item, Long> escrow = TownStockService.itemView(town.getEscrowedResources());
        CompoundTag escrowTag = new CompoundTag();

        if (!escrow.isEmpty()) {
            escrow.forEach((item, count) -> {
                Object keyObj = PlatformAccess.getRegistry().getItemKey(item);
                if (keyObj != null) {
                    escrowTag.putLong(keyObj.toString(), count);
                }
            });
        }
        tag.put("clientEscrowedResources", escrowTag);
    }

    public void loadEscrowedResourcesFromTag(CompoundTag tag) {
        if (tag.contains("clientEscrowedResources")) {
            CompoundTag escrowTag = tag.getCompound("clientEscrowedResources");
            clientEscrowedResources.clear();

            for (String key : escrowTag.getAllKeys()) {
                try {
                    ResourceLocation resourceLocation = BCIds.parse(key);
                    Object itemObj = PlatformAccess.getRegistry().getItem(resourceLocation);
                    if (itemObj instanceof net.minecraft.world.item.Item item) {
                        long count = escrowTag.getLong(key);
                        clientEscrowedResources.put(item, count);
                    }
                } catch (Exception e) {
                    LOGGER.error("Error loading client escrowed resource: {}", key, e);
                }
            }
        }
    }

    public Map<Item, Long> getClientWantedResources() {
        return Collections.unmodifiableMap(clientWantedResources);
    }

    public void syncWantedResourcesForClient(CompoundTag tag, Town town) {
        if (town == null)
            return;

        Map<Item, Long> wants = TownStockService.itemView(town.getWantedResources());
        // Always send the tag, even if empty, to ensure client clears old data
        CompoundTag wantsTag = new CompoundTag();

        if (!wants.isEmpty()) {
            wants.forEach((item, count) -> {
                Object keyObj = PlatformAccess.getRegistry().getItemKey(item);
                if (keyObj != null) {
                    wantsTag.putLong(keyObj.toString(), count);
                }
            });
        }
        tag.put("clientWantedResources", wantsTag);
    }

    public void loadWantedResourcesFromTag(CompoundTag tag) {
        if (tag.contains("clientWantedResources")) {
            CompoundTag wantsTag = tag.getCompound("clientWantedResources");
            clientWantedResources.clear();

            for (String key : wantsTag.getAllKeys()) {
                try {
                    ResourceLocation resourceLocation = BCIds.parse(key);
                    Object itemObj = PlatformAccess.getRegistry().getItem(resourceLocation);
                    if (itemObj instanceof net.minecraft.world.item.Item item) {
                        long count = wantsTag.getLong(key);
                        clientWantedResources.put(item, count);
                    }
                } catch (Exception e) {
                    LOGGER.error("Error loading client wanted resource: {}", key, e);
                }
            }
        }
    }

    public Map<Item, Long> getClientResources() {
        return clientResources;
    }

    public Map<Item, Long> getClientEscrowedResources() {
        return Collections.unmodifiableMap(clientEscrowedResources);
    }

    /** Clears all client-side caches. */
    public void clearAll() {
        clientResources.clear();
        clientEscrowedResources.clear();
        clientWantedResources.clear();
    }

    /**
     * Pushes a town's buffer slots to the players who have that town's Payment Board open. The packet
     * names no town, so it must never reach anyone looking at another board.
     */
    public static void notifyBufferSlotStorageChange(ServerLevel level, BlockPos townPos,
            SlotBasedStorage slotStorage) {
        if (level == null || townPos == null || slotStorage == null) {
            return;
        }
        List<ServerPlayer> viewers = boardViewers(level.players(),
                player -> player.containerMenu instanceof PaymentBoardMenu menu ? menu.getTownBlockPos() : null,
                townPos);
        if (viewers.isEmpty()) {
            return;
        }
        BufferSlotStorageResponsePacket packet = new BufferSlotStorageResponsePacket(slotStorage);
        for (ServerPlayer player : viewers) {
            PlatformAccess.getNetworkMessages().sendToPlayer(packet, player);
        }
        DebugConfig.debug(LOGGER, DebugConfig.SYNC_HELPERS,
                "Sent buffer storage update for town at {} to {} players", townPos, viewers.size());
    }

    /**
     * @param viewedBoard the town position of the Payment Board a player has open, or null
     * @return the players whose open Payment Board belongs to the town at {@code townPos}
     */
    static <P> List<P> boardViewers(List<P> players, Function<P, BlockPos> viewedBoard, BlockPos townPos) {
        List<P> viewers = new ArrayList<>();
        for (P player : players) {
            if (townPos.equals(viewedBoard.apply(player))) {
                viewers.add(player);
            }
        }
        return viewers;
    }
}
