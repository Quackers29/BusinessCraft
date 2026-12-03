package com.quackers29.businesscraft.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * Admin command ({@code network.adminPermissionLevel}): {@code /bc reload} reads
 * {@code businesscraft.toml} and the CSV files again, recalculates the loaded towns and prints the
 * resulting validation report.
 */
public final class ReloadConfigCommand {
    private ReloadConfigCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("bc")
                .then(Commands.literal("reload")
                        .requires(source -> source.hasPermission(ServerPacketGuards.adminPermissionLevel()))
                        .executes(ReloadConfigCommand::execute)));
    }

    /** @return 1 when the reload produced no errors, otherwise 0 */
    private static int execute(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        ConfigLoader.LoadResult result = ConfigLoader.loadConfig();
        int towns = result.townsRefreshed();
        String settings = result.tomlLoaded() ? "" : " businesscraft.toml was not loaded.";
        source.sendSuccess(() -> Component.literal("Reloaded BusinessCraft config and recalculated "
                + towns + " town" + (towns == 1 ? "" : "s") + "." + settings), true);
        ValidationReport report = ValidationReport.current();
        ConfigReportMessages.send(source, report);
        return report.errors().isEmpty() ? 1 : 0;
    }
}
