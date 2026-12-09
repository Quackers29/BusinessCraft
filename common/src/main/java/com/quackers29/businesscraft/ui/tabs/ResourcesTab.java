package com.quackers29.businesscraft.ui.tabs;

import com.quackers29.businesscraft.data.cache.TownDataCacheManager;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.town.viewmodel.TownResourceViewModel;
import com.quackers29.businesscraft.ui.grid.UIGridBuilder;
import com.quackers29.businesscraft.ui.screens.town.TownInterfaceScreen;
import com.quackers29.businesscraft.ui.theme.UiTheme;
import com.quackers29.businesscraft.ui.util.UiRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.Item;

import java.util.Map;

// NOTE: ResourceRegistry import removed - UI now uses TownResourceViewModel (server-authoritative)

/**
 * Resources tab: every town resource with its amount, work units first, in a
 * scrollable grid. The grid is built once and updated in place every frame, so
 * the scroll position survives new data, a rename and closing Storage.
 */
public class ResourcesTab implements TownTab {
    private final TownInterfaceScreen parentScreen;
    private UIGridBuilder grid;

    public ResourcesTab(TownInterfaceScreen parentScreen) {
        this.parentScreen = parentScreen;
    }

    @Override
    public String id() {
        return "resources";
    }

    @Override
    public String label() {
        return "Resources";
    }

    @Override
    public void render(GuiGraphics graphics, Area area, int mouseX, int mouseY) {
        Area block = TownTabLayout.content(area);
        TownTabLayout.dim(graphics, block);
        Map<Item, Long> items = resources();
        if (items == null || items.isEmpty()) {
            Font font = Minecraft.getInstance().font;
            String message = "No resources yet";
            graphics.drawString(font, message, block.x() + Math.max(8, (block.width() - font.width(message)) / 2),
                    block.y() + 12, UiTheme.MUTED, false);
            return;
        }
        Map<Item, Integer> amounts = UiRules.toIntQuantities(items);
        if (grid == null) {
            grid = UIGridBuilder.create(block.x(), block.y(), block.width(), block.height(), 2)
                    .withBackgroundColor(UiTheme.PANEL)
                    .withBorderColor(UiTheme.BORDER)
                    .withMargins(15, 10)
                    .withSpacing(15, 10)
                    .withRowHeight(14)
                    .drawBorder(true);
            grid.withItemQuantityPairs(amounts, tooltips(), names(), UiTheme.AQUA);
        } else {
            grid.moveTo(block.x(), block.y());
            grid.updateItemQuantityPairs(amounts, tooltips(), names(), UiTheme.AQUA);
        }
        grid.render(graphics, mouseX, mouseY);
    }

    /** Work units first, then stock, then wanted resources the town has none of. */
    private Map<Item, Long> resources() {

        // Use LinkedHashMap to preserve order (WU first)
        java.util.LinkedHashMap<Item, Long> resources = new java.util.LinkedHashMap<>();

        // Get the resource view-model from cache (server-authoritative)
        TownDataCacheManager cache = parentScreen.getCacheManager();
        TownResourceViewModel resourceViewModel = cache != null ? cache.getResourceViewModel() : null;

        // 1. Check if work units should be displayed (from view-model)
        if (resourceViewModel != null) {
            Map<Item, TownResourceViewModel.ResourceDisplayInfo> displayData = McIds.byItem(resourceViewModel.getResourceDisplayData());
            
            // Work units should be first if present (Items.AIR key)
            if (displayData.containsKey(net.minecraft.world.item.Items.AIR)) {
                TownResourceViewModel.ResourceDisplayInfo wuInfo = displayData.get(net.minecraft.world.item.Items.AIR);
                resources.put(net.minecraft.world.item.Items.AIR, wuInfo.getAmount());
            }
        }

        // 2. Add standard resources from cached data
        Map<Item, Long> cachedResources = parentScreen.getCachedResources();
        resources.putAll(cachedResources);

        // 3. Merge in wanted resources (deficits)
        com.quackers29.businesscraft.block.entity.TownInterfaceEntity te = parentScreen.getMenu()
                .getTownInterfaceEntity();
        if (te != null) {
            Map<Item, Long> wanted = McIds.byItem(te.getClientSyncHelper().getClientWantedResources());
            wanted.forEach((item, amount) -> {
                // Ensure wanted items are visible in the list even if stock is 0
                if (!resources.containsKey(item)) {
                    resources.put(item, 0L);
                }
                // Do not overwrite existing stock with deficit
            });
        }

        return resources;
    }

    private Map<Item, String> names() {

        Map<Item, String> names = new java.util.HashMap<>();
        names.put(net.minecraft.world.item.Items.AIR, "Work Units");
        TownDataCacheManager cache = parentScreen.getCacheManager();
        if (cache != null) {
            TownResourceViewModel resourceViewModel = cache.getResourceViewModel();
            if (resourceViewModel != null) {
                Map<Item, TownResourceViewModel.ResourceDisplayInfo> displayData =
                        McIds.byItem(resourceViewModel.getResourceDisplayData());
                displayData.forEach((item, info) -> {
                    String name = info.getDisplayName();
                    if (name != null && !name.isBlank()) {
                        names.put(item, name);
                    }
                });
            }
        }
        return names;
    }

    private Map<Item, String> tooltips() {

        Map<Item, Long> resources = parentScreen.getCachedResources();
        Map<Item, String> tooltips = new java.util.HashMap<>();
        TownDataCacheManager cache = parentScreen.getCacheManager();

        if (cache != null) {
            java.util.Set<String> unlocked = cache.getCachedUnlockedNodes();
            Map<Item, Long> wanted = java.util.Collections.emptyMap();

            com.quackers29.businesscraft.block.entity.TownInterfaceEntity te = parentScreen.getMenu()
                    .getTownInterfaceEntity();
            if (te != null) {
                wanted = McIds.byItem(te.getClientSyncHelper().getClientWantedResources());
            }

            // Add tooltip for Work Units (AIR) from view-model
            TownResourceViewModel resourceViewModel = cache.getResourceViewModel();
            if (resourceViewModel != null) {
                Map<Item, TownResourceViewModel.ResourceDisplayInfo> displayData = McIds.byItem(resourceViewModel.getResourceDisplayData());
                if (displayData.containsKey(net.minecraft.world.item.Items.AIR)) {
                    TownResourceViewModel.ResourceDisplayInfo wuInfo = displayData.get(net.minecraft.world.item.Items.AIR);
                    StringBuilder sb = new StringBuilder();
                    sb.append("§e").append(wuInfo.getDisplayName()).append("§r\n");
                    sb.append("Available: ").append(wuInfo.getCurrentAmount()).append("\n");
                    sb.append("Capacity: ").append(wuInfo.getCapacity()).append("\n");
                    sb.append("Production: ").append(wuInfo.getProductionRate()).append("\n");
                    sb.append("Consumption: ").append(wuInfo.getConsumptionRate()).append("\n");
                    sb.append("Status: ").append(wuInfo.getStatusIndicator()).append("\n");
                    sb.append("§7Used for production tasks.");

                    tooltips.put(net.minecraft.world.item.Items.AIR, sb.toString());
                }
            }

            for (Item item : resources.keySet()) {
                StringBuilder sb = new StringBuilder();

                // Wanted status
                if (wanted.containsKey(item)) {
                    int deficit = wanted.get(item).intValue();
                    sb.append(String.format("§cWANTED: Deficit %d", deficit)); // Negative value
                    sb.append("\n");
                }

                // Quantity (Line 1)
                long quantity = resources.getOrDefault(item, 0L);
                sb.append(String.format("Quantity: %d", quantity));

                // Add Escrow info
                if (te != null) {
                    Map<Item, Long> escrow = McIds.byItem(te.getClientSyncHelper().getClientEscrowedResources());
                    if (escrow.containsKey(item) && escrow.get(item) > 0) {
                        sb.append(String.format(" (+%d Escrow)", escrow.get(item)));
                    }
                }
                sb.append("\n");

                // GPI & Wealth (Line 2)
                float gpi = com.quackers29.businesscraft.client.ClientGlobalMarket.get().getPrice(item);
                float totalWealth = gpi * quantity;
                sb.append(String.format("§6GPI: %.2f (~%.0f)", gpi, totalWealth));
                sb.append("\n");

                // PHASE 3.2: Use ResourceDisplayInfo from view-model for stats (server-authoritative)
                // Replaces deprecated getResourceStats() method
                TownResourceViewModel.ResourceDisplayInfo info = cache != null
                        && cache.getResourceViewModel() != null
                                ? cache.getResourceViewModel().getResourceDisplay(McIds.id(item))
                                : null;

                // Base stats from view-model (pre-calculated by server)
                if (info != null) {
                    sb.append("Production: ").append(info.getProductionRate()).append("\n");
                    sb.append("Consumption: ").append(info.getConsumptionRate()).append("\n");
                    sb.append("Capacity: ").append(info.getCapacity());

                    // Check for In-Transit
                    if (info.getInTransit() != null && !info.getInTransit().isEmpty()) {
                        sb.append("\n").append(info.getInTransit());
                    }
                }

                if (info != null && info.getActiveEffects() != null && !info.getActiveEffects().isEmpty()) {
                    sb.append("\n\nActive Effects:");
                    for (String effect : info.getActiveEffects()) {
                        sb.append("\n ").append(effect);
                    }
                }

                /*
                 * DEPRECATED: Client-side calculation removed to enforce Phase 1.2 View-Model
                 * architecture
                 * Logic moved to TownResourceViewModelBuilder (server-side)
                 */
                tooltips.put(item, sb.toString());
            }
        }
        return tooltips;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return grid != null && grid.mouseClicked((int) mouseX, (int) mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        return grid != null && grid.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return grid != null && grid.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return grid != null && grid.mouseReleased(mouseX, mouseY, button);
    }
}
