package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.util.ItemStackTags;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.api.SlotBasedStorageAccess;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Exposes a town's claim buffer to hoppers, pipes and the Payment Board menu. The handler is a live
 * view of the town's {@link SlotBasedStorage}, so there is no second copy to keep in step.
 */
public class TownBufferManager {
    private static final int BUFFER_SLOTS = 18; // 2x9 grid

    private Level level;
    private UUID townId;



    private final Supplier<Town> townSource;
    private final Runnable markChanged;

    /** Tells the players watching this town's buffer that its slots changed. */
    private final Consumer<Town> notifyViewers;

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
        this.bufferHandler = PlatformAccess.getItemHandlers().createBufferHandler(new TownBufferView());
    }

    /** Manager for a town that is not attached to a world (tests). */
    public TownBufferManager(Supplier<Town> townSource, Runnable markChanged, Consumer<Town> notifyViewers) {
        this.townSource = townSource;
        this.markChanged = markChanged;
        this.notifyViewers = notifyViewers;
        this.bufferHandler = PlatformAccess.getItemHandlers().createBufferHandler(new TownBufferView());
    }

    private Town townFromLevel() {
        if (townId != null && level instanceof ServerLevel sLevel) {
            return TownManager.get(sLevel).getTown(townId);
        }
        return null;
    }

    public void setTownId(UUID townId) {
        this.townId = townId;
    }

    public void setLevel(Level level) {
        this.level = level;
    }

    public Object getBufferHandler() {
        return bufferHandler;
    }

    /** Reads as empty and ignores writes while there is no town (client side, or not yet founded). */
    private final class TownBufferView implements SlotBasedStorageAccess {
        @Override
        public int getSlotCount() {
            return BUFFER_SLOTS;
        }

        @Override
        public ItemStack getStack(int slot) {
            Town town = townSource.get();
            return town == null ? ItemStack.EMPTY : town.getPaymentBoard().getBufferStorageSlots().peekSlot(slot);
        }



        @Override
        public void setStack(int slot, ItemStack stack) {
            Town town = townSource.get();
            if (town == null) {
                return;
            }
            SlotBasedStorage storage = town.getPaymentBoard().getBufferStorageSlots();
            ItemStack current = storage.peekSlot(slot);
            // Writing the stored stack back means the caller already modified it in place
            boolean changed = (stack == current && stack != ItemStack.EMPTY) || !ItemStack.matches(stack, current);
            storage.setSlot(slot, stack);
            if (changed) {
                contentsChanged();
            }
        }

        /** Marks the town dirty so extraction survives a restart (no claimed-item dupes). */
        @Override
        public void contentsChanged() {
            Town town = townSource.get();
            if (town == null) {
                return;
            }
            town.markDirty();
            markChanged.run();
            notifyViewers.accept(town);
        }
    }
}
