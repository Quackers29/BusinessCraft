package com.quackers29.businesscraft.client.renderer;

import com.quackers29.businesscraft.util.BCIds;
import com.quackers29.businesscraft.entity.tourist.TouristAppearance;
import net.minecraft.resources.ResourceLocation;

import java.util.function.IntPredicate;

/** 64×64 textures. Index 0 headwear and accessory have no texture (those parts are not drawn). */
public final class TouristTextures {
    private TouristTextures() {
    }

    public static ResourceLocation skin(int index) {
        return texture("skin_" + index);
    }

    public static ResourceLocation outfit(int index) {
        return texture("outfit_" + index);
    }

    public static ResourceLocation headwear(int index) {
        return texture("headwear_" + index);
    }

    public static ResourceLocation accessory(int index) {
        return texture("accessory_" + index);
    }

    /**
     * The outfit index to draw. Resource packs may add outfits, so the bound is whether a texture
     * exists; anything outside the packed range or without one wears outfit 0.
     */
    public static int outfitOrDefault(int index, IntPredicate hasTexture) {
        return index >= 0 && index <= TouristAppearance.MAX_COMPONENT && hasTexture.test(index) ? index : 0;
    }

    private static ResourceLocation texture(String name) {
        return BCIds.of("businesscraft", "textures/entity/tourist/" + name + ".png");
    }
}
