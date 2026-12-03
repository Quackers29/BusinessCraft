package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.util.ItemStackTags;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
// import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Manages the synchronization between town buffer storage and ItemStackHandler
 * for hopper automation.
 * Extracted from TownInterfaceEntity to improve code organization and
 * maintainability.
 */
public class TownBufferManager {
    private static final Logger LOGGER = LoggerFactory.getLogger(TownBufferManager.class);

    // Buffer configuration
    private static final int BUFFER_SLOTS = 18; // 2x9 grid

    // References
    private Level level;
    private UUID townId;

    // Buffer synchronization tracking
    private Map<Item, Long> lastKnownTownBuffer = new HashMap<>();
    private boolean bufferNeedsSync = true;
    private boolean suppressBufferCallbacks = false; // Prevents infinite sync loops

    private final Supplier<Town> townSource;
    private final Runnable markChanged;

    /** Tells the players watching this town's buffer that its slots changed. */
    private final Consumer<Town> notifyViewers;

    // Payment Buffer ItemHandler - 18 slots (2x9) for hopper extraction
    private final Object bufferHandler;

    public TownBufferManager(TownInterfaceEntity blockEntity, Level level) {
        this.level = level;
        this.townSource = this::townFromLevel;
        this.markChanged = blockEntity::setChanged;
        this.notifyViewers = town -> {
            if (this.level instanceof ServerLevel serverLevel) {
                ClientSyncHelper.notifyBufferSlotStorageChange(serverLevel, blockEntity.getBlockPos(),
                        town.getPaymentBoard().getBufferStorageSlots());
            }
        };
        this.bufferHandler = createBufferHandler();
    }

    /** Manager for a town that is not attached to a world (tests). */
    TownBufferManager(Supplier<Town> townSource, Runnable markChanged) {
        this(townSource, markChanged, town -> { });
    }

    TownBufferManager(Supplier<Town> townSource, Runnable markChanged, Consumer<Town> notifyViewers) {
        this.townSource = townSource;
        this.markChanged = markChanged;
        this.notifyViewers = notifyViewers;
        this.bufferHandler = createBufferHandler();
    }

    private Town townFromLevel() {
        if (townId != null && level instanceof ServerLevel sLevel) {
            return TownManager.get(sLevel).getTown(townId);
        }
        return null;
    }

    /**
     * Create the buffer handler with custom behavior for town buffer
     * synchronization
     */
    private Object createBufferHandler() {
        return PlatformAccess.getItemHandlers().createCustomItemStackHandler(BUFFER_SLOTS, () -> {
            // Only sync if not suppressed (prevents infinite loops during our own syncing)
            if (!suppressBufferCallbacks) {
                // Sync buffer changes back to town data and notify clients
                syncBufferToTownData();
            }
            markChanged.run();
        });
    }

    public void setTownId(UUID townId) {
        this.townId = townId;
        this.bufferNeedsSync = true; // Force sync when town changes
    }

    public void setLevel(Level level) {
        this.level = level;
    }

    public Object getBufferHandler() {
        return bufferHandler;
    }

    /**
     * Called when the block entity loads to perform initial synchronization
     */
    public void onLoad() {
        if (!level.isClientSide()) {
            bufferNeedsSync = true; // Force initial sync
            syncTownDataToBufferIfNeeded(); // Sync town buffer data to ItemStackHandler
        }
    }

    /**
     * Called every few seconds to maintain synchronization
     */
    public void tick() {
        syncTownDataToBufferIfNeeded();
    }

    /**
     * Must be called after every change to town buffer storage that did not come through the
     * handler, otherwise the next hopper operation writes the stale handler back over it.
     */
    public void onTownBufferChanged() {
        bufferNeedsSync = true;
        syncTownDataToBufferIfNeeded();
    }

    /**
     * Mirrors town payment buffer data into the ItemStackHandler for hopper access.
     * Handler changes are written back to the town as they happen, so the town is always
     * authoritative and can be copied over the handler whenever it differs.
     */
    private void syncTownDataToBufferIfNeeded() {
        Town town = townSource.get();
        if (town == null) {
            return;
        }
        Map<Item, Long> currentTownBuffer = town.getPaymentBoard().getBufferStorage();
        if (bufferNeedsSync || !currentTownBuffer.equals(lastKnownTownBuffer)) {
            syncTownDataToBuffer(town.getPaymentBoard().getBufferStorageSlots());
            lastKnownTownBuffer = new HashMap<>(currentTownBuffer);
            bufferNeedsSync = false;
        }
    }

    /**
     * Copies the town's buffer slots into the ItemStackHandler, preserving exact slot positions.
     */
    private void syncTownDataToBuffer(SlotBasedStorage slotStorage) {
        // Suppress callbacks while we're syncing to prevent infinite loops
        suppressBufferCallbacks = true;

        try {
            int handlerSlots = PlatformAccess.getItemHandlers().getSlots(bufferHandler);
            for (int i = 0; i < handlerSlots; i++) {
                // getSlot returns a copy, and EMPTY past the end of the storage
                PlatformAccess.getItemHandlers().setStackInSlot(bufferHandler, i, slotStorage.getSlot(i));
            }
        } finally {
            // Always re-enable callbacks
            suppressBufferCallbacks = false;
        }
    }

    /**
     * Copies handler slots into the town's buffer storage and marks the town dirty when
     * anything changed, so hopper extraction survives a restart (no claimed-item dupes).
     *
     * @param handlerStacks one entry per handler slot; {@code null} entries are skipped
     * @return true when at least one slot changed
     */
    public static boolean applyHandlerStacks(Town town, SlotBasedStorage slotStorage,
            java.util.List<ItemStack> handlerStacks) {
        boolean bufferChanged = false;
        for (int i = 0; i < handlerStacks.size() && i < slotStorage.getSlotCount(); i++) {
            ItemStack handlerStack = handlerStacks.get(i);
            if (handlerStack == null) {
                continue;
            }
            ItemStack storageStack = slotStorage.getSlot(i);

            // Check if slot contents changed
            if (!ItemStackTags.isSameItemSameData(handlerStack, storageStack) ||
                    handlerStack.getCount() != storageStack.getCount()) {
                slotStorage.setSlot(i, handlerStack);
                bufferChanged = true;
            }
        }
        if (bufferChanged) {
            town.markDirty();
        }
        return bufferChanged;
    }

    /**
     * Synchronizes ItemStackHandler changes back to town payment buffer data
     * Now preserves exact slot positions using SlotBasedStorage
     */
    private void syncBufferToTownData() {
        Town town = townSource.get();
        if (town == null) {
            return;
        }
        // Get the SlotBasedStorage and update it directly from ItemStackHandler
        SlotBasedStorage slotStorage = town.getPaymentBoard().getBufferStorageSlots();

        // Copy each slot from ItemStackHandler to SlotBasedStorage
        java.util.List<ItemStack> handlerStacks = new java.util.ArrayList<>();
        for (int i = 0; i < PlatformAccess.getItemHandlers().getSlots(bufferHandler); i++) {
            Object stackObj = PlatformAccess.getItemHandlers().getStackInSlot(bufferHandler, i);
            handlerStacks.add(stackObj instanceof ItemStack handlerStack ? handlerStack : null);
        }
        if (applyHandlerStacks(town, slotStorage, handlerStacks)) {
            lastKnownTownBuffer = new HashMap<>(town.getPaymentBoard().getBufferStorage());
            notifyViewers.accept(town);
        }
    }
}
