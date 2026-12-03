package com.quackers29.businesscraft.menu;

import com.quackers29.businesscraft.api.PlatformAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.core.BlockPos;

public class ContractBoardMenu extends AbstractContainerMenu implements TownViewMenu {
    private BlockPos townBlockPos;
    /** Level the owning player was in when the menu opened. */
    private final net.minecraft.world.level.Level level;

    // Client-side constructor
    public ContractBoardMenu(int containerId, Inventory playerInventory, FriendlyByteBuf extraData) {
        this(containerId, playerInventory);
        if (extraData != null && extraData.readableBytes() > 0) {
            this.townBlockPos = extraData.readBlockPos();
        }
    }

    // Server-side constructor. The screen requests its own contract list.
    public ContractBoardMenu(int containerId, Inventory playerInventory, BlockPos townBlockPos) {
        this(containerId, playerInventory);
        this.townBlockPos = townBlockPos;
    }

    // Common constructor
    public ContractBoardMenu(int containerId, Inventory playerInventory) {
        super((net.minecraft.world.inventory.MenuType<ContractBoardMenu>) PlatformAccess.getMenuTypes()
                .getContractBoardMenuType(), containerId);
        this.level = playerInventory.player.level();
    }

    private void layoutPlayerInventory(Inventory playerInventory, int leftCol, int topRow) {
        // Player inventory
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new net.minecraft.world.inventory.Slot(playerInventory, col + row * 9 + 9,
                        leftCol + col * 18, topRow + row * 18));
            }
        }

        // Hotbar
        for (int col = 0; col < 9; col++) {
            this.addSlot(new net.minecraft.world.inventory.Slot(playerInventory, col, leftCol + col * 18, topRow + 58));
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return MenuGuards.blockMenuValid(level, player, townBlockPos,
                com.quackers29.businesscraft.block.entity.TownInterfaceEntity.class);
    }

    @Override
    public net.minecraft.world.item.ItemStack quickMoveStack(Player player, int index) {
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    public BlockPos getTownBlockPos() {
        return townBlockPos;
    }

    @Override
    public BlockPos getViewedTownPos() {
        return getTownBlockPos();
    }
}
