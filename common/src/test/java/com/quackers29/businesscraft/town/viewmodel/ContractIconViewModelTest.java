package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.economy.Currency;
import com.quackers29.businesscraft.contract.SellContract;
import com.quackers29.businesscraft.contract.viewmodel.ContractSummaryViewModelBuilder;
import com.quackers29.businesscraft.contract.viewmodel.ContractSummaryViewModelBuilder.Tab;
import com.quackers29.businesscraft.town.service.TownStockService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** MA.13: the server picks the item that pictures a contract's resource. */
class ContractIconViewModelTest extends ViewModelBuilderFixture {

    private static String iconFor(String resourceId) {
        SellContract contract = new SellContract(UUID.randomUUID(), "Seller", 60_000L, resourceId, 1, 1f);
        return ContractSummaryViewModelBuilder
                .build(List.of(contract), Tab.AUCTION, 0, 20, null, contract.getCreationTime())
                .contracts().get(0).getIconItemId();
    }

    @Test
    void iconFollowsTheLedgerId() {
        assertEquals("minecraft:emerald", iconFor(Currency.ledgerId()));
        assertEquals("minecraft:nether_star", iconFor("minecraft:nether_star"));
        assertEquals("", iconFor("no_such_resource"));
    }
}
