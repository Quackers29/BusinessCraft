package com.quackers29.businesscraft.command;

import com.quackers29.businesscraft.config.NetworkConfig;
import com.quackers29.businesscraft.debug.production.ProductionDebugCommand;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import com.quackers29.businesscraft.testutil.McBootstrap;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandPermissionTest {
    private final int saved = NetworkConfig.get().adminPermissionLevel;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @AfterEach
    void restore() {
        NetworkConfig.get().adminPermissionLevel = saved;
    }

    private static CommandSourceStack source(int permissionLevel) {
        return new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, permissionLevel,
                "test", Component.literal("test"), null, null);
    }

    @Test
    void allAdminCommandsFollowTheConfiguredPermissionLevel() {
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        ClearTownsCommand.register(dispatcher);
        ClearContractsCommand.register(dispatcher);
        DumpTownDataCommand.register(dispatcher);
        ProductionDebugCommand.register(dispatcher);
        ValidateConfigCommand.register(dispatcher);
        ReloadConfigCommand.register(dispatcher);

        List<List<String>> commands = List.of(
                List.of("bc", "cleartowns"),
                List.of("bc", "debug", "clear_contracts"),
                List.of("bc", "debug", "dump"),
                List.of("bc", "debug", "production"),
                List.of("bc", "validate"),
                List.of("bc", "reload"));

        for (int level : new int[] { 1, 4 }) {
            // Changed after registration: the level is read when the command is used.
            NetworkConfig.get().adminPermissionLevel = level;
            for (List<String> path : commands) {
                CommandNode<CommandSourceStack> node = dispatcher.findNode(path);
                assertTrue(node.canUse(source(level)), path + " at " + level);
                assertFalse(node.canUse(source(level - 1)), path + " below " + level);
            }
        }
    }
}
