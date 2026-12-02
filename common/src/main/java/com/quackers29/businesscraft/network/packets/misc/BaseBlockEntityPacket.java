package com.quackers29.businesscraft.network.packets.misc;

import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.LoadedTownAccess;
import com.quackers29.businesscraft.network.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.BiConsumer;

/**
 * Base class for packets targeting a {@link TownInterfaceEntity} at a {@link BlockPos}.
 */
public abstract class BaseBlockEntityPacket implements BCPacket {
    protected final BlockPos pos;

    public BaseBlockEntityPacket(BlockPos pos) {
        this.pos = pos;
    }

    public BaseBlockEntityPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
    }

    /**
     * Resolves the {@link TownInterfaceEntity} only if its chunk is loaded and the sender
     * is within configured interaction reach.
     */
    protected void handlePacketInReach(PacketContext context, BiConsumer<ServerPlayer, TownInterfaceEntity> handler) {
        ServerPlayer player = context.sender();
        if (player != null) {
            TownInterfaceEntity townInterface = LoadedTownAccess.getIfLoadedInReach(player, pos);
            if (townInterface != null) {
                handler.accept(player, townInterface);
            }
        }
    }

    public BlockPos getPos() {
        return pos;
    }
}
