package com.quackers29.businesscraft.command;

import com.quackers29.businesscraft.debug.production.ProductionDebugCommand;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.quackers29.businesscraft.config.DomainConfigs;
import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.debug.production.ProductionEventLog;
import com.quackers29.businesscraft.testutil.BareWorld;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.TownManager;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandExecutionTest {
    @TempDir
    Path dir;

    private final List<String> output = new ArrayList<>();

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @AfterEach
    void clear() {
        ContractBoard.clearInstances();
        TownManager.clearInstances();
    }

    private final CommandSource console = new CommandSource() {
        @Override
        public void sendSystemMessage(Component message) {
            output.add(message.getString());
        }

        @Override
        public boolean acceptsSuccess() {
            return true;
        }

        @Override
        public boolean acceptsFailure() {
            return true;
        }

        @Override
        public boolean shouldInformAdmins() {
            return false;
        }
    };

    private int run(String command, ServerLevel level, MinecraftServer server) throws CommandSyntaxException {
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        ClearTownsCommand.register(dispatcher);
        ClearContractsCommand.register(dispatcher);
        DumpTownDataCommand.register(dispatcher);
        ProductionDebugCommand.register(dispatcher);
        ValidateConfigCommand.register(dispatcher);
        ReloadConfigCommand.register(dispatcher);
        return dispatcher.execute(command, new CommandSourceStack(console, Vec3.ZERO, Vec2.ZERO, level, 4,
                "test", Component.literal("test"), server, null));
    }

    @Test
    void productionSnapshotExplainsThatTheEventLogIsOff() throws Exception {
        assertFalse(ProductionEventLog.isOpen());
        assertEquals(0, run("bc debug production Some Town", null, null));
        assertEquals(1, output.size());
        assertTrue(output.get(0).startsWith("Production event log is off"), output.get(0));
    }

    @Test
    void dumpWithoutAServerFailsCleanly() throws Exception {
        assertEquals(0, run("bc debug dump", null, null));
        assertEquals(List.of("No server available for dump."), output);
    }

    @Test
    void clearTownsReportsTheTotalAcrossDimensions() throws Exception {
        assertEquals(1, run("bc cleartowns", null, BareWorld.server()));
        assertEquals(List.of("Cleared 0 towns from all dimensions."), output);
    }

    @Test
    void clearContractsReportsWhatItRemoved() throws Exception {
        BareWorld.BareLevel level = BareWorld.level(new DimensionDataStorage(dir.toFile(), DataFixers.getDataFixer()));

        assertEquals(1, run("bc debug clear_contracts", level, null));

        assertEquals(List.of("Cleared 0 contracts and refunded their escrow."), output);
    }

    @Test
    void validatePrintsTheReportInForceWithErrorsFirst() throws Exception {
        try {
            ValidationReport report = ValidationReport.reset();
            assertEquals(1, run("bc validate", null, null));
            assertEquals(List.of("BusinessCraft config: no problems found."), output);

            output.clear();
            report.warning("items.csv", 3, "odd");
            report.error("upgrades.csv", "farm", "broken");
            assertEquals(0, run("bc validate", null, null));
            assertEquals(List.of("BusinessCraft config: 1 error(s), 1 warning(s).",
                    "[error] upgrades.csv [farm]: broken",
                    "[warning] items.csv line 3: odd"), output);
        } finally {
            ValidationReport.reset();
        }
    }

    @Test
    void reloadReadsTheFilesAgainAndReportsTheirProblems() throws Exception {
        try (ProductionTestEnv env = ProductionTestEnv.install(dir)) {
            assertEquals(1, run("bc reload", null, null), String.join("\n", output));
            assertTrue(output.get(0).startsWith("Reloaded BusinessCraft config"), output.get(0));

            output.clear();
            env.writeCsv("upgrades.csv", "an old header\n");
            Files.writeString(dir.resolve("businesscraft.toml"), "[production]\ndailyTickInterval = -1\n");
            assertEquals(0, run("bc reload", null, null));
            String printed = String.join("\n", output);
            assertTrue(printed.contains("[error] upgrades.csv: header does not match"), printed);
            assertTrue(printed.contains("[warning] businesscraft.toml: production.dailyTickInterval"), printed);

            output.clear();
            Files.writeString(dir.resolve("businesscraft.toml"), "not toml [[[");
            assertEquals(0, run("bc reload", null, null));
            printed = String.join("\n", output);
            assertTrue(printed.contains("businesscraft.toml was not loaded."), printed);
            assertTrue(printed.contains("[error] businesscraft.toml: could not be loaded"), printed);
            assertTrue(printed.contains("[error] upgrades.csv"), "the CSV files are still read: " + printed);
        } finally {
            DomainConfigs.reset();
        }
    }
}
