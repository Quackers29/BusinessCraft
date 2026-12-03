package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.menu.TradeMenu;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.LoadedTownAccess;
import com.quackers29.businesscraft.network.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Asks the server to open the trade menu, so trade slots exist server-side. */
public class OpenTradeMenuPacket implements BCPacket {
    private final BlockPos pos;

    public OpenTradeMenuPacket(BlockPos pos) {
        this.pos = pos;
    }

    public OpenTradeMenuPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
    }

    public static void encode(OpenTradeMenuPacket msg, FriendlyByteBuf buf) {
        msg.write(buf);
    }

    public static OpenTradeMenuPacket decode(FriendlyByteBuf buf) {
        return new OpenTradeMenuPacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = context.sender();
            if (player == null || LoadedTownAccess.getIfLoadedInReach(player, pos) == null) {
                return;
            }
            if (!EconomyConfig.get().tradingEnabled) {
                player.sendSystemMessage(Component.literal("Trading is disabled in config"));
                return;
            }
            PlatformAccess.getNetwork().openScreen(player, new MenuProvider() {
                @Override
                public Component getDisplayName() {
                    return Component.literal("Trade Resources");
                }

                @Override
                public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player p) {
                    return new TradeMenu(windowId, inventory, pos);
                }
            }, pos);
        });
    }

    public BlockPos getPos() {
        return pos;
    }
}
