package com.quackers29.businesscraft.integration.jade;

import com.quackers29.businesscraft.util.BCIds;
import net.minecraft.resources.ResourceLocation;

public final class BusinessCraftJadeIds {

    public static final String NAMESPACE = "businesscraft";

    public static final ResourceLocation PLATFORM_INTERFACE =
            BCIds.of(NAMESPACE, "platform_interface");
    public static final ResourceLocation TOWN_INTERFACE =
            BCIds.of(NAMESPACE, "town_interface");
    public static final ResourceLocation TOURIST =
            BCIds.of(NAMESPACE, "tourist");

    private BusinessCraftJadeIds() {
    }
}
