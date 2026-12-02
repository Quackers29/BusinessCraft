package com.quackers29.businesscraft.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import com.quackers29.businesscraft.contract.ContractBoard;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

public class ClearContractsCommand {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("bc")
                .then(Commands.literal("debug")
                        .then(Commands.literal("clear_contracts")
                                .requires(source -> source.hasPermission(ServerPacketGuards.adminPermissionLevel()))
                                .executes(ClearContractsCommand::execute))));
    }

    private static int execute(CommandContext<CommandSourceStack> context) {
        int cleared = ContractBoard.clearAll(context.getSource().getLevel());
        context.getSource().sendSuccess(
                () -> Component.literal("Cleared " + cleared + " contracts and refunded their escrow."), true);
        return 1;
    }
}
