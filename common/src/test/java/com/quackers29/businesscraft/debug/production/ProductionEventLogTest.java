package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.testutil.RegistryFields;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.api.RegistryHelper;
import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.production.ProductionRecipe;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductionEventLogTest {
    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @AfterEach
    void closeLog() {
        ProductionEventLog.close();
        TownManager.clearInstances();
    }

    @Test
    void quotesCommasQuotesAndNewlines() {
        String raw = "a,b";
        assertEquals("\"a,b\"", Csv.quote(raw));
        assertEquals("\"say \"\"hi\"\"\"", Csv.quote("say \"hi\""));
        assertEquals(List.of("say \"hi\"", "a,b", "line\nbreak"),
                Csv.parse(Csv.row("say \"hi\"", "a,b", "line\nbreak")));
    }

    @Test
    void toggleOffDoesNotCallTheSupplierOrWrite() throws Exception {
        Path dir = Files.createTempDirectory("bc-log-off");
        boolean previous = ProductionConfig.get().eventLog;
        ProductionConfig.get().eventLog = false;
        try {
            ProductionEventLog.onServerStarted(dir);
            AtomicBoolean called = new AtomicBoolean();
            ProductionEventBus.post(() -> {
                called.set(true);
                return null;
            });
            assertFalse(called.get());
            assertEquals(0, Files.list(dir).count());
        } finally {
            ProductionConfig.get().eventLog = previous;
        }
    }

    @Test
    void summaryTotalsMatchTheEventRows() throws Exception {
        Path dir = Files.createTempDirectory("bc-log-summary");
        ProductionEventLog log = ProductionEventLog.open(dir);
        ProductionEventBus.post(() -> event(ProductionEvent.RECIPE_COMPLETED, "farming",
                "inputs=food:2;outputs=wood:5,food:1"));
        ProductionEventBus.post(() -> event(ProductionEvent.RECIPE_COMPLETED, "farming",
                "inputs=food:1;outputs=wood:5"));
        ProductionEventBus.post(() -> event(ProductionEvent.RECIPE_STALLED, "farming", "reason=output_full:wood"));
        ProductionEventBus.post(() -> event(ProductionEvent.RECIPE_STALLED, "farming", "reason=output_full:wood"));
        ProductionEventBus.post(() -> event(ProductionEvent.RESEARCH_STARTED, "border_expansion",
                "cost=wood:2;level=1"));
        ProductionEventBus.post(() -> event(ProductionEvent.CONTRACT_LISTED, "c1",
                "quantity=4;resource=wood"));
        Path events = log.eventsPath();
        Path summary = log.summaryCsvPath();
        ProductionEventLog.close();

        List<List<String>> rows = rows(events);
        assertEquals(6, rows.size());
        Map<String, Double> produced = totals(rows, ProductionEvent.RECIPE_COMPLETED, "outputs");
        Map<String, Double> consumed = totals(rows, ProductionEvent.RECIPE_COMPLETED, "inputs");
        assertEquals(10.0, produced.get("wood"));
        assertEquals(1.0, produced.get("food"));
        assertEquals(3.0, consumed.get("food"));

        List<List<String>> summaryRows = rows(summary);
        assertEquals("10", total(summaryRows, "produced", "wood"));
        assertEquals("1", total(summaryRows, "produced", "food"));
        assertEquals("3", total(summaryRows, "consumed", "food"));
        assertEquals("2", total(summaryRows, "stall", "output_full:wood"));
        assertEquals("1", total(summaryRows, "research_bought", "border_expansion"));
        assertEquals("2", total(summaryRows, "research_cost", "wood"));
        assertEquals("1", total(summaryRows, "contract", "listed"));
        assertTrue(Files.exists(dir.resolve(summary.getFileName().toString().replace(".csv", ".md"))));
    }

    @Test
    void completionAndStallFireOncePerChange() throws Exception {
        RegistryHelper previous = PlatformAccess.registry;
        boolean production = ProductionConfig.get().enabled;
        PlatformAccess.registry = new SimItems();
        ProductionConfig.get().enabled = true;
        Map<String, ProductionRecipe> recipes = recipes();
        ProductionRecipe cycle = new ProductionRecipe("test_cycle", "Cycle", 20f / 1200f,
                List.of(), List.of(new ResourceAmount("pop", "1")), List.of());
        ProductionRecipe stall = new ProductionRecipe("test_stall", "Stall", 20f / 1200f,
                List.of(), List.of(new ResourceAmount("tourist", "1")), List.of());
        recipes.put(cycle.getId(), cycle);
        recipes.put(stall.getId(), stall);
        List<ProductionEvent> seen = new ArrayList<>();
        ProductionEventListener listener = seen::add;
        ProductionEventBus.add(listener);
        try {
            Town town = new Town(UUID.randomUUID(), BlockPos.ZERO, "Test");
            TownManager.createHeadless().addExistingTown(town);
            town.getUpgrades().addFlatModifier("test_cycle", 1f);
            town.getUpgrades().addFlatModifier("test_stall", 1f);
            for (int i = 0; i < 100; i++) {
                ProductionEventContext.setGameTick(i + 1L);
                town.tick();
            }
            long completed = seen.stream().filter(e -> ProductionEvent.RECIPE_COMPLETED.equals(e.eventType())
                    && "test_cycle".equals(e.subjectId())).count();
            long stalls = seen.stream().filter(e -> ProductionEvent.RECIPE_STALLED.equals(e.eventType())
                    && "test_stall".equals(e.subjectId())).count();
            assertEquals(5, completed);
            assertEquals(1, stalls);
            assertTrue(seen.stream().noneMatch(e -> e.eventType().contains("progress")));
        } finally {
            ProductionEventBus.remove(listener);
            recipes.remove("test_cycle");
            recipes.remove("test_stall");
            ProductionConfig.get().enabled = production;
            PlatformAccess.registry = previous;
        }
    }

    /** Work unit changes fold into one row per town per in-game hour, with the hour's first from and last to. */
    @Test
    void workUnitChangesFoldIntoOneRowPerHour() throws Exception {
        Path dir = Files.createTempDirectory("bc-log-wu");
        ProductionEventLog log = ProductionEventLog.open(dir);
        for (int i = 0; i < 5; i++) {
            long tick = 100L + i * 100L;
            int from = i;
            ProductionEventBus.post(() -> new ProductionEvent(tick, "Oakvale", "town-1",
                    ProductionEvent.WORK_UNITS_CHANGED, "wu", (double) from + 1,
                    "from=" + from + ";to=" + (from + 1), "wu=" + (from + 1)));
        }
        ProductionEventBus.post(() -> new ProductionEvent(1500L, "Oakvale", "town-1",
                ProductionEvent.WORK_UNITS_CHANGED, "wu", 9.0, "from=5;to=9", "wu=9"));
        Path events = log.eventsPath();
        ProductionEventLog.close();

        List<List<String>> wu = rows(events).stream()
                .filter(row -> ProductionEvent.WORK_UNITS_CHANGED.equals(row.get(4))).toList();
        assertEquals(2, wu.size());
        assertEquals("changes=5;from=0;to=5", wu.get(0).get(7));
        assertEquals("500", wu.get(0).get(1));
        assertEquals("changes=1;from=5;to=9", wu.get(1).get(7));
        assertEquals(4, log.mergedWorkUnitChanges());
    }

    /** An output_full stall that clears within one cycle is noise; a long one, or another reason, is kept. */
    @Test
    void shortOutputFullStallsAreDropped() throws Exception {
        Map<String, ProductionRecipe> recipes = recipes();
        // One minute: 1200 ticks at pace 1.
        ProductionRecipe recipe = new ProductionRecipe("test_full", "Full", 1f, List.of(), List.of(), List.of());
        recipes.put(recipe.getId(), recipe);
        double pace = ProductionConfig.get().speedMultiplier;
        ProductionConfig.get().speedMultiplier = 1.0;
        try {
            Path dir = Files.createTempDirectory("bc-log-stall");
            ProductionEventLog log = ProductionEventLog.open(dir);
            post(100, ProductionEvent.RECIPE_STALLED, "reason=output_full:wu");
            post(120, ProductionEvent.RECIPE_RESUMED, "reason=");
            post(200, ProductionEvent.RECIPE_STALLED, "reason=output_full:wu");
            post(5000, ProductionEvent.RECIPE_RESUMED, "reason=");
            post(6000, ProductionEvent.RECIPE_STALLED, "reason=conditions");
            post(6010, ProductionEvent.RECIPE_RESUMED, "reason=");
            Path events = log.eventsPath();
            Path summary = log.summaryCsvPath();
            ProductionEventLog.close();

            List<String> ticks = rows(events).stream().map(row -> row.get(1) + ":" + row.get(4)).toList();
            assertEquals(List.of("200:" + ProductionEvent.RECIPE_STALLED, "5000:" + ProductionEvent.RECIPE_RESUMED,
                    "6000:" + ProductionEvent.RECIPE_STALLED, "6010:" + ProductionEvent.RECIPE_RESUMED), ticks);
            assertEquals(1, log.droppedShortStalls());
            assertEquals("1", total(rows(summary), "stall", "output_full:wu"));
        } finally {
            ProductionConfig.get().speedMultiplier = pace;
            recipes.remove("test_full");
        }
    }

    private static void post(long tick, String type, String details) {
        ProductionEventBus.post(() -> new ProductionEvent(tick, "Oakvale", "town-1", type, "test_full", null,
                details, ""));
    }

    private static ProductionEvent event(String type, String subject, String details) {
        return new ProductionEvent(1L, "Oakvale", "town-1", type, subject, 1.0, details, "");
    }

    private static List<List<String>> rows(Path file) throws Exception {
        List<String> lines = Files.readAllLines(file);
        List<List<String>> parsed = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            if (!lines.get(i).isBlank()) {
                parsed.add(Csv.parse(lines.get(i)));
            }
        }
        return parsed;
    }

    private static Map<String, Double> totals(List<List<String>> rows, String type, String detailKey) {
        Map<String, Double> totals = new java.util.LinkedHashMap<>();
        for (List<String> row : rows) {
            if (!type.equals(row.get(4))) {
                continue;
            }
            String packed = detail(row.get(7), detailKey);
            for (String part : packed.split(",")) {
                int colon = part.indexOf(':');
                if (colon > 0) {
                    totals.merge(part.substring(0, colon), Double.parseDouble(part.substring(colon + 1)), Double::sum);
                }
            }
        }
        return totals;
    }

    private static String detail(String details, String key) {
        for (String part : details.split(";")) {
            int eq = part.indexOf('=');
            if (eq > 0 && part.substring(0, eq).equals(key)) {
                return part.substring(eq + 1);
            }
        }
        return "";
    }

    private static String total(List<List<String>> rows, String metric, String key) {
        for (List<String> row : rows) {
            if (metric.equals(row.get(2)) && key.equals(row.get(3))) {
                return row.get(4);
            }
        }
        return null;
    }

    private static Map<String, ProductionRecipe> recipes() {
        return RegistryFields.mutableMap(ProductionRegistry.class, "RECIPES");
    }

    private static final class SimItems implements RegistryHelper {
        @Override
        public <T extends Block> java.util.function.Supplier<T> registerBlock(String name, java.util.function.Supplier<T> block) {
            return () -> null;
        }

        @Override
        public <T extends Item> java.util.function.Supplier<T> registerBlockItem(String name,
                java.util.function.Supplier<? extends Block> block) {
            return () -> null;
        }

        @Override
        public <T extends EntityType<?>> java.util.function.Supplier<T> registerEntityType(String name,
                java.util.function.Supplier<T> entityType) {
            return () -> null;
        }

        @Override
        public <T extends BlockEntityType<?>> java.util.function.Supplier<T> registerBlockEntityType(String name,
                java.util.function.Supplier<T> blockEntityType) {
            return () -> null;
        }

        @Override
        public <T extends MenuType<?>> java.util.function.Supplier<T> registerMenuType(String name,
                java.util.function.Supplier<T> menuType) {
            return () -> null;
        }

        @Override
        public <T extends AbstractContainerMenu> java.util.function.Supplier<MenuType<T>> registerExtendedMenuType(
                String name, RegistryHelper.MenuFactory<T> factory) {
            return () -> null;
        }

        @Override
        public Item getItem(ResourceLocation location) {
            return location == null ? null : BuiltInRegistries.ITEM.get(location);
        }

        @Override
        public ResourceLocation getItemKey(Item item) {
            return item == null ? null : BuiltInRegistries.ITEM.getKey(item);
        }

        @Override
        public Iterable<Item> getItems() {
            return BuiltInRegistries.ITEM;
        }
    }
}
