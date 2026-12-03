package com.quackers29.businesscraft.util;

import net.minecraft.resources.ResourceLocation;

/**
 * The only place common code constructs a {@link ResourceLocation}. 1.21.1 removes the public
 * constructors, so the port changes these method bodies instead of every call site.
 */
public final class BCIds {
    private BCIds() {
    }

    /** Id from separate parts. Throws {@code ResourceLocationException} on illegal characters. */
    public static ResourceLocation of(String namespace, String path) {
        return new ResourceLocation(namespace, path);
    }

    /**
     * Id from {@code "namespace:path"} (namespace defaults to {@code minecraft}).
     * Throws {@code ResourceLocationException} on illegal characters.
     */
    public static ResourceLocation parse(String id) {
        return new ResourceLocation(id);
    }

    /** Like {@link #parse}, but returns {@code null} on illegal characters. */
    public static ResourceLocation tryParse(String id) {
        return ResourceLocation.tryParse(id);
    }
}
