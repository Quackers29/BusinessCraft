package com.quackers29.businesscraft.forge.init;

import com.google.gson.JsonObject;
import com.quackers29.businesscraft.config.TownInterfaceRecipeCondition;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.common.crafting.conditions.IConditionSerializer;

/** Forge registration of the BusinessCraft recipe conditions. */
public final class ForgeRecipeConditions {
    private static final ResourceLocation CRAFTABLE_TOWN_INTERFACE =
            new ResourceLocation(TownInterfaceRecipeCondition.NAMESPACE, TownInterfaceRecipeCondition.PATH);

    private ForgeRecipeConditions() {
    }

    public static void register() {
        CraftingHelper.register(new Serializer());
    }

    private static final class Condition implements ICondition {
        @Override
        public ResourceLocation getID() {
            return CRAFTABLE_TOWN_INTERFACE;
        }

        @Override
        public boolean test(IContext context) {
            return TownInterfaceRecipeCondition.test();
        }
    }

    private static final class Serializer implements IConditionSerializer<Condition> {
        @Override
        public void write(JsonObject json, Condition value) {
        }

        @Override
        public Condition read(JsonObject json) {
            return new Condition();
        }

        @Override
        public ResourceLocation getID() {
            return CRAFTABLE_TOWN_INTERFACE;
        }
    }
}
