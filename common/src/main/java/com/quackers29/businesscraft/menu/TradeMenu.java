package com.quackers29.businesscraft.menu;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.FriendlyByteBuf;
import com.quackers29.businesscraft.network.packets.storage.BuyResourcePacket;
import com.quackers29.businesscraft.network.packets.storage.TradeResourcePacket;
import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.function.Consumer;

public class TradeMenu extends AbstractContainerMenu implements TownViewMenu {
    // Constants for the number of slots
    private static final int INVENTORY_SIZE = 2; // 1 input slot, 1 output slot
    public static final int SLOT_INPUT = 0;
    private static final int SLOT_OUTPUT = 1;
    
    // ItemHandlers for the trading inventory
    private final Object tradeInventory;
    
    // Store the position of the town block
    private BlockPos townBlockPos;

    /** Level the owning player was in when the menu opened. */
    private final Level level;
    
    // Slot positions
    public static final int SLOT_INPUT_X = 26;
    public static final int SLOT_INPUT_Y = 40;
    public static final int SLOT_OUTPUT_X = 134;
    public static final int SLOT_OUTPUT_Y = 40;
    public static final int INVENTORY_X = 8;
    public static final int INVENTORY_Y = 108;
    public static final int HOTBAR_Y = 166;
    
    // Constructor for client-side creation
    public TradeMenu(int containerId, Inventory playerInventory) {
        this(containerId, playerInventory, PlatformAccess.getItemHandlers().createItemStackHandler(INVENTORY_SIZE));
    }
    
    // Constructor for server-side creation
    public TradeMenu(int containerId, Inventory playerInventory, FriendlyByteBuf extraData) {
        this(containerId, playerInventory, PlatformAccess.getItemHandlers().createItemStackHandler(INVENTORY_SIZE));
        // Read the BlockPos from the extra data if available
        if (extraData != null && extraData.readableBytes() > 0) {
            this.townBlockPos = extraData.readBlockPos();
        }
    }
    
    // Constructor with BlockPos for factory creation
    public TradeMenu(int containerId, Inventory playerInventory, BlockPos townBlockPos) {
        this(containerId, playerInventory, PlatformAccess.getItemHandlers().createItemStackHandler(INVENTORY_SIZE));
        this.townBlockPos = townBlockPos;
    }
    
    // Main constructor
    public TradeMenu(int containerId, Inventory playerInventory, Object tradeInventory) {
        super((net.minecraft.world.inventory.MenuType<TradeMenu>) PlatformAccess.getMenuTypes().getTradeMenuType(), containerId);

        // Use the provided trade inventory or create a new one
        if (tradeInventory != null) {
            this.tradeInventory = tradeInventory;
        } else {
            this.tradeInventory = PlatformAccess.getItemHandlers().createItemStackHandler(INVENTORY_SIZE);
        }

        this.level = playerInventory.player.level();

        // Add slots for the trade inventory
        this.addSlot((Slot) PlatformAccess.getItemHandlers().createSlot(this.tradeInventory, SLOT_INPUT, SLOT_INPUT_X, SLOT_INPUT_Y));
        this.addSlot((Slot) PlatformAccess.getItemHandlers().createWithdrawalOnlySlot(this.tradeInventory, SLOT_OUTPUT, SLOT_OUTPUT_X, SLOT_OUTPUT_Y));
        
        // Add slots for player inventory (3 rows of 9)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 
                        INVENTORY_X + col * 18, INVENTORY_Y + row * 18));
            }
        }
        
        // Add slots for player hotbar (1 row of 9)
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, INVENTORY_X + col * 18, HOTBAR_Y));
        }
    }
    
    // Check if the player can interact with the menu
    @Override
    public boolean stillValid(Player player) {
        return MenuGuards.blockMenuValid(level, player, townBlockPos, TownInterfaceEntity.class);
    }

    /** Anything left in the trade slots goes back to the player. */
    @Override
    public void removed(Player player) {
        super.removed(player);
        if (player.level().isClientSide()) {
            return;
        }
        boolean gone = !player.isAlive()
                || (player instanceof ServerPlayer serverPlayer && serverPlayer.hasDisconnected());
        drainSlots(this.slots.subList(0, INVENTORY_SIZE), stack -> {
            if (gone) {
                player.drop(stack, false);
            } else {
                player.getInventory().placeItemBackInInventory(stack);
            }
        });
    }

    /** Empties each slot, handing every non-empty stack to {@code sink}. */
    static void drainSlots(List<Slot> slots, Consumer<ItemStack> sink) {
        for (Slot slot : slots) {
            ItemStack stack = slot.getItem();
            if (!stack.isEmpty()) {
                ItemStack copy = stack.copy();
                slot.set(ItemStack.EMPTY);
                sink.accept(copy);
            }
        }
    }
    
    // Handle shift-clicking items between slots
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        
        if (slot != null && slot.hasItem()) {
            ItemStack slotStack = slot.getItem();
            itemstack = slotStack.copy();
            
            // If shift-clicking from the trade inventory slots (0-1)
            if (index < INVENTORY_SIZE) {
                // Try to move to player inventory (2-38)
                if (!this.moveItemStackTo(slotStack, INVENTORY_SIZE, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } 
            // If shift-clicking from player inventory
            else {
                // Try to move to the input slot only (0)
                if (!this.moveItemStackTo(slotStack, SLOT_INPUT, SLOT_INPUT + 1, false)) {
                    return ItemStack.EMPTY;
                }
            }
            
            if (slotStack.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            
            slot.onTake(player, slotStack);
        }
        
        return itemstack;
    }
    
    /**
     * Client side: asks the server to sell the input stack. The server moves the
     * items and the payment; slot sync updates this menu.
     */
    public boolean processTrade() {
        ItemStack stack = getInputSlot().getItem();
        if (stack.isEmpty()) {
            return false;
        }
        PlatformAccess.getNetworkMessages().sendToServer(
                new TradeResourcePacket(townBlockPos, stack.copy(), SLOT_INPUT));
        return true;
    }

    /** Client side: asks the server to sell this player {@code count} of an item from town stock. */
    public void requestPurchase(String itemId, int count) {
        PlatformAccess.getNetworkMessages().sendToServer(new BuyResourcePacket(townBlockPos, itemId, count));
    }

    public Slot getInputSlot() {
        return this.slots.get(SLOT_INPUT);
    }

    public Slot getOutputSlot() {
        return this.slots.get(SLOT_OUTPUT);
    }

    /**
     * Get the position of the town block
     * @return The BlockPos of the town block
     */
    public BlockPos getTownBlockPos() {
        return this.townBlockPos;
    }

    @Override
    public BlockPos getViewedTownPos() {
        return getTownBlockPos();
    }
}
