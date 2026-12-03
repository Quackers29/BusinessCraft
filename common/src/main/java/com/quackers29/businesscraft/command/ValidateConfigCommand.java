package com.quackers29.businesscraft.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/**
 * Admin command ({@code network.adminPermissionLevel}): {@code /bc validate} prints the problems
 * found in the config now in force. It changes nothing.
 */
public final class ValidateConfigCommand {
    private ValidateConfigCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("bc")
                .then(Commands.literal("validate")
                        .requires(source -> source.hasPermission(ServerPacketGuards.adminPermissionLevel()))
                        .executes(ValidateConfigCommand::execute)));
    }

    /** @return 1 when the report has no errors, otherwise 0 */
    private static int execute(CommandContext<CommandSourceStack> context) {
        ValidationReport report = ValidationReport.current();
        ConfigReportMessages.send(context.getSource(), report);
        return report.errors().isEmpty() ? 1 : 0;
    }
}
