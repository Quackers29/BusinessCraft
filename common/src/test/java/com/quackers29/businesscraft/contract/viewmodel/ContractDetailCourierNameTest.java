package com.quackers29.businesscraft.contract.viewmodel;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ContractDetailCourierNameTest {

    @Test
    void resolveCourierNameUsesLookupAndFallsBackToShortUuid() {
        UUID id = UUID.fromString("12345678-1234-5678-9abc-def012345678");

        assertEquals("Quackers29", ContractDetailViewModelBuilder.resolveCourierName(id, u -> "Quackers29"));
        assertEquals("Courier (ID: 12345678)", ContractDetailViewModelBuilder.resolveCourierName(id, u -> null));
        assertEquals("Courier (ID: 12345678)", ContractDetailViewModelBuilder.resolveCourierName(id, u -> "   "));
        assertEquals("Courier (ID: 12345678)", ContractDetailViewModelBuilder.resolveCourierName(id, null));
        assertEquals("Unknown Courier", ContractDetailViewModelBuilder.resolveCourierName(null, u -> "Ignored"));
    }
}
