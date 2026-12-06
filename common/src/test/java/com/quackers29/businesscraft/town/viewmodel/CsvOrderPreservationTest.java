package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.production.ProductionRecipe;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.production.UpgradeNode;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** CSV row order survives the registries, the view-models and their wire format (M2.5). */
class CsvOrderPreservationTest extends ViewModelBuilderFixture {

    /** Chosen so that neither alphabetical nor hash order matches the row order. */
    private static final List<String> IDS = List.of("zeta", "mill", "alpha", "quarry", "beta", "yard",
            "kiln", "delta", "omega", "forge_hall", "smelter", "dock", "anvil", "vault", "loom", "cellar",
            "orchard", "well");

    @Test
    void recipesKeepRowOrderThroughTheViewModel() throws Exception {
        StringBuilder csv = new StringBuilder("prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\n");
        IDS.forEach(id -> csv.append(id).append(',').append(id).append(",1,,,food:1\n"));
        env.writeCsv("productions.csv", csv.toString());
        ProductionRegistry.load();

        com.quackers29.businesscraft.production.NeedsRegistry.use(java.util.List.of());
        assertEquals(IDS, ProductionRegistry.getAll().stream().map(ProductionRecipe::getId).toList());

        ProductionStatusViewModel built = ProductionStatusViewModelBuilder.buildProductionViewModel(town);
        assertEquals(IDS, new ArrayList<>(built.getProductionInfo().keySet()));

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        built.toBytes(buf);
        assertEquals(IDS, new ArrayList<>(new ProductionStatusViewModel(buf).getProductionInfo().keySet()));
    }

    @Test
    void upgradesKeepRowOrderThroughTheViewModel() throws Exception {
        StringBuilder csv = new StringBuilder(
                "node_id,category,display_name,repeat,prereq_nodes,benefit_description,research_minutes,required_items,effects\n");
        IDS.forEach(id -> csv.append(id).append(",general,").append(id).append(",,,d,1,,stat:pop_cap:1\n"));
        env.writeCsv("upgrades.csv", csv.toString());
        UpgradeRegistry.load();

        assertEquals(IDS, UpgradeRegistry.getAll().stream().map(UpgradeNode::getId).toList());

        UpgradeStatusViewModel built = UpgradeStatusViewModelBuilder.buildUpgradeViewModel(town);
        assertEquals(IDS, new ArrayList<>(built.getUpgradeInfo().keySet()));

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        built.toBytes(buf);
        assertEquals(IDS, new ArrayList<>(new UpgradeStatusViewModel(buf).getUpgradeInfo().keySet()));
    }
}
