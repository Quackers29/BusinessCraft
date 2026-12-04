package com.quackers29.businesscraft.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import com.quackers29.businesscraft.town.TownManager;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/** {@code /bc cleartowns}: removes every town in every dimension. Admin only. */
public class ClearTownsCommand {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("bc")
            .then(Commands.literal("cleartowns")
                .requires(source -> source.hasPermission(ServerPacketGuards.adminPermissionLevel()))
                .executes(ClearTownsCommand::execute)));
    }

    private static int execute(CommandContext<CommandSourceStack> context) {
        int total = 0;
        for (ServerLevel level : context.getSource().getServer().getAllLevels()) {
            total += TownManager.get(level).clearAllTowns();
        }
        int count = total;
        context.getSource().sendSuccess(
                () -> Component.literal("Cleared " + count + " towns from all dimensions."), true);
        return 1;
    }
}
