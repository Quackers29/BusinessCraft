package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.config.ContractConfig;
import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.menu.ContractBoardMenu;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.PacketContext;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/** A player takes the courier job of a won auction. */
public class AcceptCourierContractPacket implements BCPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(AcceptCourierContractPacket.class);

    private final UUID contractId;

    public AcceptCourierContractPacket(UUID contractId) {
        this.contractId = contractId;
    }

    public AcceptCourierContractPacket(FriendlyByteBuf buf) {
        this.contractId = buf.readUUID();
    }

    public static void encode(AcceptCourierContractPacket msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.contractId);
    }

    public static AcceptCourierContractPacket decode(FriendlyByteBuf buf) {
        return new AcceptCourierContractPacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = context.sender();
            if (player == null || !ContractConfig.get().enabled) {
                return;
            }
            if (!(player.containerMenu instanceof ContractBoardMenu menu) || !menu.stillValid(player)) {
                LOGGER.debug("Rejected AcceptCourierContractPacket from {}: no contract board open in reach",
                        player.getName().getString());
                return;
            }
            ServerLevel level = (ServerLevel) player.level();
            ContractBoard.get(level).acceptCourierJob(contractId, player.getUUID(), level);
        });
    }

    public UUID getContractId() { return contractId; }
}
